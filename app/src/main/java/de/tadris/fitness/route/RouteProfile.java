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

import de.tadris.fitness.data.WorkoutType;

/** Rough moving speeds used for route time estimates. */
public enum RouteProfile {
    RUNNING(2.8),
    CYCLING(5.5),
    HIKING(1.4),
    OTHER(2.0);

    public final double metersPerSecond;

    RouteProfile(double metersPerSecond) {
        this.metersPerSecond = metersPerSecond;
    }

    public static RouteProfile fromWorkoutType(WorkoutType type) {
        if (type == WorkoutType.RUNNING) {
            return RUNNING;
        }
        if (type == WorkoutType.CYCLING) {
            return CYCLING;
        }
        if (type == WorkoutType.HIKING) {
            return HIKING;
        }
        return OTHER;
    }
}
