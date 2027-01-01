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

import java.util.Collections;
import java.util.List;

/**
 * Entry point for offline route planning. Prefers the personal track graph (follows real
 * streets/trails the user has already recorded) and falls back to a direct connection.
 */
public class RoutePlanner {

    private final TrackGraphRoutingEngine trackGraphEngine = new TrackGraphRoutingEngine();
    private final StraightLineRoutingEngine straightLineEngine = new StraightLineRoutingEngine();
    private List<List<LatLong>> recordedTracks = Collections.emptyList();

    public void setRecordedTracks(List<List<LatLong>> tracks) {
        this.recordedTracks = tracks == null ? Collections.emptyList() : tracks;
        trackGraphEngine.build(this.recordedTracks);
    }

    public boolean isTrackGraphAvailable() {
        return trackGraphEngine.isAvailable();
    }

    public int getGraphNodeCount() {
        return trackGraphEngine.getNodeCount();
    }

    public RouteResult compute(List<LatLong> waypoints, boolean preferTrackGraph, double speedMetersPerSecond) {
        if (waypoints == null || waypoints.size() < 2) {
            return null;
        }
        if (preferTrackGraph && trackGraphEngine.isAvailable()) {
            RouteResult route = trackGraphEngine.compute(waypoints, recordedTracks, speedMetersPerSecond);
            if (route != null) {
                return route;
            }
        }
        return straightLineEngine.compute(waypoints, recordedTracks, speedMetersPerSecond);
    }

    /** Registers an additional engine (e.g. an offline GraphHopper engine) for future use. */
    public RoutingEngine getStraightLineEngine() {
        return straightLineEngine;
    }
}
