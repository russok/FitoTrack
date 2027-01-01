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

import java.util.List;

/**
 * Pluggable routing engine. Implementations may use offline OSM data (e.g. GraphHopper),
 * the user's own recorded tracks, or a simple fallback.
 */
public interface RoutingEngine {

    String getName();

    /**
     * @param waypoints        ordered user-selected points
     * @param recordedTracks   optional offline GPS tracks from the local database
     * @param speedMetersPerSecond speed used to estimate duration
     * @return a route, or null if this engine cannot compute one for the given waypoints
     */
    RouteResult compute(List<LatLong> waypoints,
                        List<List<LatLong>> recordedTracks,
                        double speedMetersPerSecond);
}
