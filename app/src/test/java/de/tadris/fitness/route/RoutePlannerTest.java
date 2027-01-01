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

import org.junit.Test;
import org.mapsforge.core.model.LatLong;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class RoutePlannerTest {

    @Test
    public void distanceMetersOneDegreeLatitude() {
        double distance = GeoUtils.distanceMeters(new LatLong(0, 0), new LatLong(1, 0));
        assertEquals(111195.0, distance, 200.0);
    }

    @Test
    public void codecRoundTrip() {
        List<LatLong> points = Arrays.asList(new LatLong(23.022505, 72.571362), new LatLong(23.025, 72.58));
        List<LatLong> decoded = RoutePointCodec.decode(RoutePointCodec.encode(points));
        assertEquals(points.size(), decoded.size());
        assertEquals(points.get(0).latitude, decoded.get(0).latitude, 0.000001);
        assertEquals(points.get(1).longitude, decoded.get(1).longitude, 0.000001);
    }

    @Test
    public void straightLineEngineInterpolates() {
        RouteResult result = new RoutePlanner().compute(
                Arrays.asList(new LatLong(0, 0), new LatLong(0, 0.01)), false, 2.8);
        assertNotNull(result);
        assertTrue(result.points.size() > 2);
        assertEquals(GeoUtils.distanceMeters(new LatLong(0, 0), new LatLong(0, 0.01)),
                result.distanceMeters, 5.0);
        assertTrue(result.estimatedDurationSeconds > 0);
    }

    @Test
    public void trackGraphFollowsRecordedRouteInsteadOfDirectLine() {
        List<LatLong> recordedTrack = Arrays.asList(
                new LatLong(0, 0),
                new LatLong(0, 0.005),
                new LatLong(0, 0.01),
                new LatLong(0.005, 0.01),
                new LatLong(0.01, 0.01));

        RoutePlanner planner = new RoutePlanner();
        planner.setRecordedTracks(Collections.singletonList(recordedTrack));
        assertTrue(planner.isTrackGraphAvailable());

        RouteResult result = planner.compute(
                Arrays.asList(new LatLong(0, 0), new LatLong(0.01, 0.01)), true, 2.8);
        assertNotNull(result);
        // L-shaped recorded path is longer than the diagonal direct connection.
        assertTrue(result.distanceMeters > 2000);
        assertTrue(result.distanceMeters < 2500);
        // The path must pass near the recorded corner at (0, 0.01).
        boolean passesCorner = false;
        for (LatLong point : result.points) {
            if (GeoUtils.distanceMeters(point, new LatLong(0, 0.01)) < 30) {
                passesCorner = true;
                break;
            }
        }
        assertTrue(passesCorner);
    }

    @Test
    public void trackGraphConnectsOverlappingTracks() {
        List<LatLong> first = Arrays.asList(new LatLong(0, 0), new LatLong(0, 0.005), new LatLong(0, 0.01));
        List<LatLong> second = Arrays.asList(new LatLong(0, 0.01), new LatLong(0.005, 0.01), new LatLong(0.01, 0.01));

        RoutePlanner planner = new RoutePlanner();
        planner.setRecordedTracks(Arrays.asList(first, second));
        RouteResult result = planner.compute(
                Arrays.asList(new LatLong(0, 0), new LatLong(0.01, 0.01)), true, 2.8);
        assertNotNull(result);
        assertTrue(result.distanceMeters > 2000);
    }
}
