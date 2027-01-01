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

/** Result of a routing computation. */
public class RouteResult {

    public final List<LatLong> points;
    public final double distanceMeters;
    public final long estimatedDurationSeconds;
    public final String engineName;

    public RouteResult(List<LatLong> points, double distanceMeters,
                       long estimatedDurationSeconds, String engineName) {
        this.points = Collections.unmodifiableList(points);
        this.distanceMeters = distanceMeters;
        this.estimatedDurationSeconds = estimatedDurationSeconds;
        this.engineName = engineName;
    }

    public static RouteResult of(List<LatLong> points, double speedMetersPerSecond, String engineName) {
        double distance = GeoUtils.pathLengthMeters(points);
        long seconds = speedMetersPerSecond > 0
                ? Math.round(distance / speedMetersPerSecond)
                : 0;
        return new RouteResult(points, distance, seconds, engineName);
    }
}
