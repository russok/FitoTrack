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
import java.util.List;

/** Pure geometry helpers used by the offline routing engines. */
public final class GeoUtils {

    private static final double EARTH_RADIUS_METERS = 6371000.0;
    private static final double TO_RADIANS = Math.PI / 180.0;

    private GeoUtils() {
    }

    /** Great-circle distance between two coordinates in meters. */
    public static double distanceMeters(LatLong a, LatLong b) {
        if (a == null || b == null) {
            return 0;
        }
        double lat1 = a.latitude * TO_RADIANS;
        double lat2 = b.latitude * TO_RADIANS;
        double dLat = (b.latitude - a.latitude) * TO_RADIANS;
        double dLon = (b.longitude - a.longitude) * TO_RADIANS;

        double sinLat = Math.sin(dLat / 2);
        double sinLon = Math.sin(dLon / 2);
        double h = sinLat * sinLat + Math.cos(lat1) * Math.cos(lat2) * sinLon * sinLon;
        return 2 * EARTH_RADIUS_METERS * Math.asin(Math.min(1.0, Math.sqrt(h)));
    }

    /** Sum of segment lengths of a polyline in meters. */
    public static double pathLengthMeters(List<LatLong> points) {
        double total = 0;
        for (int i = 1; i < points.size(); i++) {
            total += distanceMeters(points.get(i - 1), points.get(i));
        }
        return total;
    }

    /** Linearly interpolates points along a segment, roughly every {@code stepMeters}. */
    public static List<LatLong> interpolate(LatLong from, LatLong to, double stepMeters) {
        List<LatLong> result = new ArrayList<>();
        double distance = distanceMeters(from, to);
        int steps = (int) Math.ceil(distance / Math.max(1.0, stepMeters));
        if (steps <= 1) {
            result.add(from);
            result.add(to);
            return result;
        }
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            result.add(new LatLong(
                    from.latitude + (to.latitude - from.latitude) * t,
                    from.longitude + (to.longitude - from.longitude) * t));
        }
        return result;
    }

    /** Returns the closest point from {@code candidates}, or null if none is within maxDistanceMeters. */
    public static LatLong nearest(List<LatLong> candidates, LatLong target, double maxDistanceMeters) {
        LatLong best = null;
        double bestDistance = maxDistanceMeters;
        for (LatLong candidate : candidates) {
            double d = distanceMeters(candidate, target);
            if (d <= bestDistance) {
                bestDistance = d;
                best = candidate;
            }
        }
        return best;
    }

    /** Keeps the first point and every next point that is at least {@code minSpacingMeters} away. */
    public static List<LatLong> downsample(List<LatLong> points, double minSpacingMeters) {
        List<LatLong> result = new ArrayList<>();
        if (points == null || points.isEmpty()) {
            return result;
        }
        result.add(points.get(0));
        LatLong last = points.get(0);
        for (int i = 1; i < points.size(); i++) {
            LatLong current = points.get(i);
            if (distanceMeters(last, current) >= minSpacingMeters) {
                result.add(current);
                last = current;
            }
        }
        return result;
    }
}
