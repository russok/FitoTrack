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

package de.tadris.fitness.util.gpx;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlElementWrapper;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlRootElement;

import org.mapsforge.core.model.LatLong;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import de.tadris.fitness.data.PlannedRoute;

/** Exports planned routes as GPX 1.1 &lt;rte&gt; files for navigation apps. */
public final class GpxRouteExporter {

    private static final String TIME_FORMAT = "yyyy-MM-dd'T'HH:mm:ss.SSSXXX";

    private GpxRouteExporter() {
    }

    public static void exportRoute(PlannedRoute route, File file) throws IOException {
        List<LatLong> points = route.getDecodedPoints();
        if (points.size() < 2) {
            throw new IOException("Route has too few points");
        }

        String name = route.name == null || route.name.trim().isEmpty() ? "Planned Route" : route.name;
        GpxRouteDocument gpx = new GpxRouteDocument();
        gpx.version = "1.1";
        gpx.creator = "FitoTrack";
        gpx.metadata = new Metadata(name, "Offline planned route",
                new SimpleDateFormat(TIME_FORMAT, Locale.US).format(new Date(route.created)));

        RouteXml routeXml = new RouteXml();
        routeXml.name = name;
        for (LatLong point : points) {
            RoutePointXml pointXml = new RoutePointXml();
            pointXml.lat = String.format(Locale.US, "%.7f", point.latitude);
            pointXml.lon = String.format(Locale.US, "%.7f", point.longitude);
            routeXml.points.add(pointXml);
        }
        gpx.routes.add(routeXml);

        new XmlMapper().writeValue(file, gpx);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JacksonXmlRootElement(localName = "gpx")
    static class GpxRouteDocument {
        @JacksonXmlProperty(isAttribute = true)
        public String version;
        @JacksonXmlProperty(isAttribute = true)
        public String creator;
        public Metadata metadata;
        @JacksonXmlElementWrapper(useWrapping = false)
        @JacksonXmlProperty(localName = "rte")
        public List<RouteXml> routes = new ArrayList<>();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class RouteXml {
        public String name;
        @JacksonXmlElementWrapper(useWrapping = false)
        @JacksonXmlProperty(localName = "rtept")
        public List<RoutePointXml> points = new ArrayList<>();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class RoutePointXml {
        @JacksonXmlProperty(isAttribute = true)
        public String lat;
        @JacksonXmlProperty(isAttribute = true)
        public String lon;
    }
}
