/*
 * Copyright (c) 2020 Jannis Scheibe <jannis@tadris.de>
 *
 * This file is part of FitoTrack
 *
 * FitoTrack is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     FitoTrack is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package de.tadris.fitness.route;

import org.mapsforge.core.model.LatLong;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Offline routing on a walking/running/cycling graph built from the user's own recorded GPS tracks.
 * Uses Dijkstra's shortest path, snaps waypoints to the nearest graph node and joins separate
 * tracks where they come close together. No network access and no external routing dependency.
 *
 * To support full offline OSM routing later, implement {@link RoutingEngine} with GraphHopper
 * and register it in {@link RoutePlanner}.
 */
public class TrackGraphRoutingEngine implements RoutingEngine {

    private static final double NODE_SPACING_METERS = 12.0;
    private static final double DEDUP_RADIUS_METERS = 8.0;
    private static final double DEDUP_CELL_DEGREES = 0.0002;
    private static final double JUNCTION_RADIUS_METERS = 120.0;
    private static final double GRID_CELL_DEGREES = 0.002;
    private static final double JUNCTION_PENALTY = 1.15;
    private static final double MAX_SNAP_DISTANCE_METERS = 300.0;
    private static final int MAX_NODES = 6000;

    private final List<LatLong> nodes = new ArrayList<>();
    private final List<List<Edge>> adjacency = new ArrayList<>();
    private final Map<String, List<Integer>> dedupGrid = new HashMap<>();
    private boolean built = false;

    public synchronized boolean isAvailable() {
        return built && !nodes.isEmpty();
    }

    public synchronized int getNodeCount() {
        return nodes.size();
    }

    /** Builds the graph once from all locally recorded workout samples. */
    public synchronized void build(List<List<LatLong>> recordedTracks) {
        nodes.clear();
        adjacency.clear();
        dedupGrid.clear();
        built = false;

        if (recordedTracks == null || recordedTracks.isEmpty()) {
            built = true;
            return;
        }

        int totalPoints = 0;
        for (List<LatLong> track : recordedTracks) {
            if (track != null) {
                totalPoints += track.size();
            }
        }
        int stride = Math.max(1, (int) Math.ceil(totalPoints / (double) (MAX_NODES * 2)));

        for (List<LatLong> track : recordedTracks) {
            if (track == null || track.size() < 2) {
                continue;
            }
            List<LatLong> sampled = GeoUtils.downsample(subsample(track, stride), NODE_SPACING_METERS);
            int previousNode = -1;
            for (LatLong point : sampled) {
                int currentNode = addNode(point);
                if (previousNode >= 0 && currentNode != previousNode) {
                    addEdge(previousNode, currentNode,
                            GeoUtils.distanceMeters(nodes.get(previousNode), nodes.get(currentNode)));
                }
                previousNode = currentNode;
            }
            if (nodes.size() >= MAX_NODES) {
                break;
            }
        }

        connectJunctions();
        built = true;
    }

    @Override
    public String getName() {
        return "Offline track graph";
    }

    @Override
    public synchronized RouteResult compute(List<LatLong> waypoints,
                                            List<List<LatLong>> recordedTracks,
                                            double speedMetersPerSecond) {
        if (waypoints == null || waypoints.size() < 2) {
            return null;
        }
        if (!built) {
            build(recordedTracks);
        }
        if (nodes.isEmpty()) {
            return null;
        }

        List<Integer> snapped = new ArrayList<>();
        for (LatLong waypoint : waypoints) {
            int node = nearestNode(waypoint);
            if (node < 0) {
                return null;
            }
            snapped.add(node);
        }

        List<LatLong> result = new ArrayList<>();
        result.add(waypoints.get(0));
        for (int i = 0; i < snapped.size() - 1; i++) {
            List<LatLong> leg = shortestPath(snapped.get(i), snapped.get(i + 1));
            if (leg == null) {
                return null;
            }
            for (LatLong point : leg) {
                if (result.isEmpty() || GeoUtils.distanceMeters(result.get(result.size() - 1), point) > 1.0) {
                    result.add(point);
                }
            }
        }
        LatLong destination = waypoints.get(waypoints.size() - 1);
        if (GeoUtils.distanceMeters(result.get(result.size() - 1), destination) > 5.0) {
            result.add(destination);
        }
        return RouteResult.of(result, speedMetersPerSecond, getName());
    }

    private static List<LatLong> subsample(List<LatLong> points, int stride) {
        if (stride <= 1) {
            return points;
        }
        List<LatLong> result = new ArrayList<>(points.size() / stride + 1);
        for (int i = 0; i < points.size(); i += stride) {
            result.add(points.get(i));
        }
        LatLong last = points.get(points.size() - 1);
        if (result.get(result.size() - 1) != last) {
            result.add(last);
        }
        return result;
    }

    private int addNode(LatLong point) {
        String key = cellKey(point, DEDUP_CELL_DEGREES);
        List<Integer> bucket = dedupGrid.get(key);
        if (bucket == null) {
            bucket = new ArrayList<>();
            dedupGrid.put(key, bucket);
        } else {
            for (int index : bucket) {
                if (GeoUtils.distanceMeters(nodes.get(index), point) < DEDUP_RADIUS_METERS) {
                    return index;
                }
            }
        }
        int index = nodes.size();
        nodes.add(point);
        adjacency.add(new ArrayList<>());
        bucket.add(index);
        return index;
    }

    private void addEdge(int from, int to, double weight) {
        adjacency.get(from).add(new Edge(to, weight));
        adjacency.get(to).add(new Edge(from, weight));
    }

    /** Connects nodes of different tracks that are close enough to form an intersection. */
    private void connectJunctions() {
        Map<String, List<Integer>> grid = new HashMap<>();
        for (int i = 0; i < nodes.size(); i++) {
            String key = cellKey(nodes.get(i), GRID_CELL_DEGREES);
            grid.computeIfAbsent(key, ignored -> new ArrayList<>()).add(i);
        }
        for (int i = 0; i < nodes.size(); i++) {
            LatLong a = nodes.get(i);
            int cx = (int) Math.floor(a.latitude / GRID_CELL_DEGREES);
            int cy = (int) Math.floor(a.longitude / GRID_CELL_DEGREES);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    List<Integer> bucket = grid.get((cx + dx) + ":" + (cy + dy));
                    if (bucket == null) {
                        continue;
                    }
                    for (int j : bucket) {
                        if (j <= i) {
                            continue;
                        }
                        double distance = GeoUtils.distanceMeters(a, nodes.get(j));
                        if (distance >= DEDUP_RADIUS_METERS && distance <= JUNCTION_RADIUS_METERS) {
                            addEdge(i, j, distance * JUNCTION_PENALTY);
                        }
                    }
                }
            }
        }
    }

    private int nearestNode(LatLong target) {
        double best = MAX_SNAP_DISTANCE_METERS;
        int index = -1;
        for (int i = 0; i < nodes.size(); i++) {
            double distance = GeoUtils.distanceMeters(nodes.get(i), target);
            if (distance <= best) {
                best = distance;
                index = i;
            }
        }
        return index;
    }

    private List<LatLong> shortestPath(int start, int target) {
        if (start == target) {
            return Collections.singletonList(nodes.get(start));
        }
        double[] distance = new double[nodes.size()];
        int[] previous = new int[nodes.size()];
        boolean[] settled = new boolean[nodes.size()];
        Arrays.fill(distance, Double.POSITIVE_INFINITY);
        Arrays.fill(previous, -1);
        distance[start] = 0;

        PriorityQueue<QueueEntry> queue = new PriorityQueue<>(Comparator.comparingDouble(e -> e.cost));
        queue.add(new QueueEntry(start, 0));

        while (!queue.isEmpty()) {
            QueueEntry current = queue.poll();
            if (settled[current.node]) {
                continue;
            }
            settled[current.node] = true;
            if (current.node == target) {
                break;
            }
            for (Edge edge : adjacency.get(current.node)) {
                double candidate = current.cost + edge.weight;
                if (!settled[edge.to] && candidate < distance[edge.to]) {
                    distance[edge.to] = candidate;
                    previous[edge.to] = current.node;
                    queue.add(new QueueEntry(edge.to, candidate));
                }
            }
        }

        if (previous[target] == -1) {
            return null;
        }
        List<LatLong> path = new ArrayList<>();
        for (int at = target; at != -1; at = previous[at]) {
            path.add(nodes.get(at));
        }
        Collections.reverse(path);
        return path;
    }

    private static String cellKey(LatLong point, double cellDegrees) {
        return ((int) Math.floor(point.latitude / cellDegrees)) + ":"
                + ((int) Math.floor(point.longitude / cellDegrees));
    }

    private static final class Edge {
        final int to;
        final double weight;

        Edge(int to, double weight) {
            this.to = to;
            this.weight = weight;
        }
    }

    private static final class QueueEntry {
        final int node;
        final double cost;

        QueueEntry(int node, double cost) {
            this.node = node;
            this.cost = cost;
        }
    }
}
