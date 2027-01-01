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

/** Fallback engine: connects waypoints directly (does not follow roads). */
public class StraightLineRoutingEngine implements RoutingEngine {

    private static final double STEP_METERS = 25.0;

    @Override
    public String getName() {
        return "Direct (offline)";
    }

    @Override
    public RouteResult compute(List<LatLong> waypoints,
                               List<List<LatLong>> recordedTracks,
                               double speedMetersPerSecond) {
        if (waypoints == null || waypoints.size() < 2) {
            return null;
        }
        List<LatLong> points = new ArrayList<>();
        for (int i = 1; i < waypoints.size(); i++) {
            List<LatLong> leg = GeoUtils.interpolate(waypoints.get(i - 1), waypoints.get(i), STEP_METERS);
            if (points.isEmpty()) {
                points.addAll(leg);
            } else if (leg.size() > 1) {
                points.addAll(leg.subList(1, leg.size()));
            }
        }
        return RouteResult.of(points, speedMetersPerSecond, getName());
    }
}
