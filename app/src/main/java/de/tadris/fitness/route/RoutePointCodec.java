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
import java.util.Locale;

/** Compact, dependency-free encoding of a polyline for Room storage. */
public final class RoutePointCodec {

    private RoutePointCodec() {
    }

    public static String encode(List<LatLong> points) {
        if (points == null || points.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder(points.size() * 20);
        for (LatLong point : points) {
            if (builder.length() > 0) {
                builder.append(';');
            }
            builder.append(String.format(Locale.US, "%.6f,%.6f", point.latitude, point.longitude));
        }
        return builder.toString();
    }

    public static List<LatLong> decode(String encoded) {
        List<LatLong> points = new ArrayList<>();
        if (encoded == null || encoded.trim().isEmpty()) {
            return points;
        }
        for (String pair : encoded.split(";")) {
            String[] parts = pair.split(",");
            if (parts.length == 2) {
                try {
                    double lat = Double.parseDouble(parts[0].trim());
                    double lon = Double.parseDouble(parts[1].trim());
                    if (lat >= -90 && lat <= 90 && lon >= -180 && lon <= 180) {
                        points.add(new LatLong(lat, lon));
                    }
                } catch (NumberFormatException ignored) {
                    // Skip malformed point rather than failing the whole route.
                }
            }
        }
        return points;
    }
}
