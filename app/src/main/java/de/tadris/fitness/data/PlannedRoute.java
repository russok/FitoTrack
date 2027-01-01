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

package de.tadris.fitness.data;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

import de.tadris.fitness.route.RoutePointCodec;

/**
 * A user-planned route, stored offline in Room.
 * The geometry is stored as a compact "lat,lon;lat,lon;..." string.
 */
@Entity(tableName = "planned_route")
@JsonIgnoreProperties(ignoreUnknown = true)
public class PlannedRoute {

    @PrimaryKey(autoGenerate = true)
    public long id;

    public String name;

    @ColumnInfo(name = "workoutType")
    public String workoutTypeId;

    public long created;

    /** Length in meters. */
    public int distance;

    /** Estimated moving time in seconds. */
    public long estimatedDuration;

    /** Encoded geometry, see {@link RoutePointCodec}. */
    public String points;

    /** Name of the routing engine that produced this route. */
    public String engine;

    public List<org.mapsforge.core.model.LatLong> getDecodedPoints() {
        return RoutePointCodec.decode(points);
    }

    public void setPointsFrom(List<org.mapsforge.core.model.LatLong> routePoints) {
        this.points = RoutePointCodec.encode(routePoints);
    }

    public String getCreatedString() {
        return SimpleDateFormat.getDateTimeInstance().format(new Date(created));
    }
}
