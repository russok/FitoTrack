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

package de.tadris.fitness.activity;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.mapsforge.core.graphics.Canvas;
import org.mapsforge.core.graphics.Paint;
import org.mapsforge.core.model.BoundingBox;
import org.mapsforge.core.model.LatLong;
import org.mapsforge.core.model.MapPosition;
import org.mapsforge.core.model.Point;
import org.mapsforge.core.util.LatLongUtils;
import org.mapsforge.map.android.graphics.AndroidGraphicFactory;
import org.mapsforge.map.android.view.MapView;
import org.mapsforge.map.layer.Layer;
import org.mapsforge.map.layer.download.TileDownloadLayer;
import org.mapsforge.map.layer.overlay.FixedPixelCircle;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import de.tadris.fitness.Instance;
import de.tadris.fitness.R;
import de.tadris.fitness.data.AppDatabase;
import de.tadris.fitness.data.PlannedRoute;
import de.tadris.fitness.data.Workout;
import de.tadris.fitness.data.WorkoutSample;
import de.tadris.fitness.data.WorkoutType;
import de.tadris.fitness.map.MapManager;
import de.tadris.fitness.map.RouteLayer;
import de.tadris.fitness.route.RoutePlanner;
import de.tadris.fitness.route.RouteProfile;
import de.tadris.fitness.route.RouteResult;
import de.tadris.fitness.util.FileUtils;
import de.tadris.fitness.util.gpx.GpxRouteExporter;
import de.tadris.fitness.util.unit.UnitUtils;

/**
 * Offline route planner: tap the map to add waypoints, then compute a route using the
 * personal offline track graph (default) or a direct connection. Routes can be saved
 * locally in Room and exported as GPX.
 */
public class RoutePlannerActivity extends FitoTrackActivity {

    private static final String STATE_WAYPOINTS = "waypoints";
    private static final double SNAP_TAP_METERS = 40.0;

    private final Handler handler = new Handler();
    private final RoutePlanner planner = new RoutePlanner();
    private final List<LatLong> waypoints = new ArrayList<>();
    private final List<Layer> markerLayers = new ArrayList<>();

    private MapView map;
    private TileDownloadLayer downloadLayer;
    private RouteLayer routeLayer;
    private TextView statsView;
    private Button modeButton;

    private RouteResult currentRoute;
    private PlannedRoute loadedRoute;
    private boolean preferTrackGraph = true;
    private WorkoutType workoutType = WorkoutType.RUNNING;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_route_planner);

        statsView = findViewById(R.id.routePlannerStats);
        modeButton = findViewById(R.id.routePlannerMode);

        map = new MapView(this);
        downloadLayer = MapManager.setupMap(map);
        routeLayer = new RouteLayer(null, getThemePrimaryColor());
        map.getLayerManager().getLayers().add(routeLayer);
        map.getLayerManager().getLayers().add(new WaypointTapLayer());
        ((FrameLayout) findViewById(R.id.routePlannerMapContainer)).addView(map);

        if (savedInstanceState != null) {
            String saved = savedInstanceState.getString(STATE_WAYPOINTS, "");
            waypoints.addAll(de.tadris.fitness.route.RoutePointCodec.decode(saved));
        }

        findViewById(R.id.routePlannerBuild).setOnClickListener(v -> buildRoute());
        findViewById(R.id.routePlannerUndo).setOnClickListener(v -> undoWaypoint());
        findViewById(R.id.routePlannerClear).setOnClickListener(v -> clearRoute());
        modeButton.setOnClickListener(v -> toggleMode());
        findViewById(R.id.routePlannerSave).setOnClickListener(v -> saveCurrentRoute());
        findViewById(R.id.routePlannerLoad).setOnClickListener(v -> showSavedRoutes());
        findViewById(R.id.routePlannerExport).setOnClickListener(v -> exportCurrentRoute());

        refreshMarkers();
        loadRecordedTracks();
        updateStats();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_WAYPOINTS, de.tadris.fitness.route.RoutePointCodec.encode(waypoints));
    }

    private void loadRecordedTracks() {
        new Thread(() -> {
            try {
                AppDatabase db = Instance.getInstance(this).db;
                Workout[] workouts = db.workoutDao().getWorkouts();
                List<List<LatLong>> tracks = new ArrayList<>();
                for (Workout workout : workouts) {
                    WorkoutSample[] samples = db.workoutDao().getAllSamplesOfWorkout(workout.id);
                    if (samples.length > 1) {
                        List<LatLong> points = new ArrayList<>(samples.length);
                        for (WorkoutSample sample : samples) {
                            points.add(sample.toLatLong());
                        }
                        tracks.add(points);
                    }
                }
                planner.setRecordedTracks(tracks);
                handler.post(() -> {
                    modeButton.setEnabled(planner.isTrackGraphAvailable());
                    updateStats();
                });
            } catch (Exception e) {
                e.printStackTrace();
            }
        }).start();
    }

    private void addWaypoint(LatLong point) {
        if (!waypoints.isEmpty()
                && de.tadris.fitness.route.GeoUtils.distanceMeters(waypoints.get(waypoints.size() - 1), point) < SNAP_TAP_METERS) {
            return;
        }
        waypoints.add(point);
        loadedRoute = null;
        currentRoute = null;
        routeLayer.setPoints(null);
        refreshMarkers();
        updateStats();
    }

    private void undoWaypoint() {
        if (waypoints.isEmpty()) {
            return;
        }
        waypoints.remove(waypoints.size() - 1);
        currentRoute = null;
        loadedRoute = null;
        routeLayer.setPoints(null);
        refreshMarkers();
        if (waypoints.size() >= 2) {
            buildRoute();
        } else {
            updateStats();
        }
    }

    private void clearRoute() {
        waypoints.clear();
        currentRoute = null;
        loadedRoute = null;
        routeLayer.setPoints(null);
        refreshMarkers();
        updateStats();
    }

    private void toggleMode() {
        preferTrackGraph = !preferTrackGraph;
        modeButton.setText(preferTrackGraph
                ? R.string.routePlannerModeGraph : R.string.routePlannerModeDirect);
        buildRoute();
    }

    private void buildRoute() {
        if (waypoints.size() < 2) {
            Toast.makeText(this, R.string.routePlannerNeedTwoPoints, Toast.LENGTH_SHORT).show();
            return;
        }
        new Thread(() -> {
            double speed = RouteProfile.fromWorkoutType(workoutType).metersPerSecond;
            RouteResult result = planner.compute(waypoints, preferTrackGraph, speed);
            if (result == null) {
                handler.post(() -> {
                    if (preferTrackGraph) {
                        Toast.makeText(this, R.string.routePlannerGraphFailed, Toast.LENGTH_LONG).show();
                        preferTrackGraph = false;
                        modeButton.setText(R.string.routePlannerModeDirect);
                        modeButton.setEnabled(false);
                    } else {
                        Toast.makeText(this, R.string.routePlannerBuildFailed, Toast.LENGTH_LONG).show();
                    }
                });
                return;
            }
            handler.post(() -> {
                currentRoute = result;
                routeLayer.setPoints(result.points);
                fitBounds(result.points);
                updateStats();
            });
        }).start();
    }

    private void fitBounds(List<LatLong> points) {
        if (points.size() < 2) {
            return;
        }
        BoundingBox bounds = new BoundingBox(points).extendMeters(60);
        byte zoom = LatLongUtils.zoomForBounds(map.getDimension(), bounds,
                map.getModel().displayModel.getTileSize());
        map.getModel().mapViewPosition.setMapPosition(new MapPosition(bounds.getCenterPoint(), zoom));
    }

    private void refreshMarkers() {
        for (Layer layer : markerLayers) {
            map.getLayerManager().getLayers().remove(layer);
        }
        markerLayers.clear();
        for (int i = 0; i < waypoints.size(); i++) {
            Paint paint = AndroidGraphicFactory.INSTANCE.createPaint();
            paint.setColor(i == 0 ? Color.GREEN : (i == waypoints.size() - 1 && waypoints.size() > 1 ? Color.RED : Color.BLUE));
            FixedPixelCircle marker = new FixedPixelCircle(waypoints.get(i), 18, paint, null);
            markerLayers.add(marker);
            map.getLayerManager().getLayers().add(marker);
        }
        map.getLayerManager().redrawLayers();
    }

    private void updateStats() {
        StringBuilder text = new StringBuilder();
        text.append(getString(R.string.routePlannerWaypoints, waypoints.size()));
        if (currentRoute != null) {
            text.append(" · ")
                    .append(UnitUtils.getDistance((int) currentRoute.distanceMeters))
                    .append(" · ")
                    .append(UnitUtils.getHourMinuteSecondTime(currentRoute.estimatedDurationSeconds * 1000))
                    .append(" · ")
                    .append(currentRoute.engineName);
        } else if (planner.isTrackGraphAvailable()) {
            text.append(" · ")
                    .append(getString(R.string.routePlannerGraphReady, planner.getGraphNodeCount()));
        } else {
            text.append(" · ").append(getString(R.string.routePlannerGraphEmpty));
        }
        statsView.setText(text.toString());
    }

    private void saveCurrentRoute() {
        if (currentRoute == null || currentRoute.points.size() < 2) {
            Toast.makeText(this, R.string.routePlannerBuildFirst, Toast.LENGTH_SHORT).show();
            return;
        }
        EditText nameInput = new EditText(this);
        nameInput.setHint(R.string.routePlannerNameHint);
        nameInput.setText(loadedRoute != null && loadedRoute.name != null ? loadedRoute.name : "");
        new AlertDialog.Builder(this)
                .setTitle(R.string.routePlannerSaveTitle)
                .setView(nameInput)
                .setPositiveButton(R.string.save, (dialog, which) -> {
                    String name = nameInput.getText().toString().trim();
                    if (name.isEmpty()) {
                        name = getString(R.string.routePlannerDefaultName);
                    }
                    PlannedRoute route = new PlannedRoute();
                    route.id = loadedRoute != null ? loadedRoute.id : 0;
                    route.name = name;
                    route.workoutTypeId = workoutType.id;
                    route.created = System.currentTimeMillis();
                    route.distance = (int) currentRoute.distanceMeters;
                    route.estimatedDuration = currentRoute.estimatedDurationSeconds;
                    route.engine = currentRoute.engineName;
                    route.setPointsFrom(currentRoute.points);
                    new Thread(() -> {
                        AppDatabase db = Instance.getInstance(this).db;
                        if (route.id == 0) {
                            route.id = db.plannedRouteDao().insertRoute(route);
                        } else {
                            db.plannedRouteDao().updateRoute(route);
                        }
                        handler.post(() -> {
                            loadedRoute = route;
                            Toast.makeText(this, R.string.routePlannerSaved, Toast.LENGTH_SHORT).show();
                        });
                    }).start();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showSavedRoutes() {
        PlannedRoute[] routes = Instance.getInstance(this).db.plannedRouteDao().getRoutes();
        if (routes.length == 0) {
            Toast.makeText(this, R.string.routePlannerNoSaved, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[routes.length];
        for (int i = 0; i < routes.length; i++) {
            labels[i] = routes[i].name + " · " + UnitUtils.getDistance(routes[i].distance);
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.routePlannerLoad)
                .setItems(labels, (dialog, which) -> {
                    PlannedRoute route = routes[which];
                    List<LatLong> points = route.getDecodedPoints();
                    if (points.size() < 2) {
                        Toast.makeText(this, R.string.routePlannerBuildFailed, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    loadedRoute = route;
                    waypoints.clear();
                    waypoints.add(points.get(0));
                    waypoints.add(points.get(points.size() - 1));
                    currentRoute = new RouteResult(points, route.distance, route.estimatedDuration,
                            route.engine == null ? "Saved" : route.engine);
                    workoutType = WorkoutType.getTypeById(route.workoutTypeId);
                    routeLayer.setPoints(points);
                    refreshMarkers();
                    fitBounds(points);
                    updateStats();
                })
                .setPositiveButton(R.string.delete, (dialog, which) -> {
                    new AlertDialog.Builder(this)
                            .setTitle(R.string.routePlannerDeleteTitle)
                            .setItems(labels, (d, selected) -> {
                                PlannedRoute route = routes[selected];
                                new Thread(() -> Instance.getInstance(this).db.plannedRouteDao().deleteRoute(route)).start();
                                if (loadedRoute != null && loadedRoute.id == route.id) {
                                    loadedRoute = null;
                                }
                            })
                            .setNegativeButton(R.string.cancel, null)
                            .show();
                })
                .show();
    }

    private void exportCurrentRoute() {
        if (currentRoute == null || currentRoute.points.size() < 2) {
            Toast.makeText(this, R.string.routePlannerBuildFirst, Toast.LENGTH_SHORT).show();
            return;
        }
        PlannedRoute route = loadedRoute != null ? loadedRoute : new PlannedRoute();
        route.name = route.name == null ? getString(R.string.routePlannerDefaultName) : route.name;
        route.created = route.created == 0 ? System.currentTimeMillis() : route.created;
        route.setPointsFrom(currentRoute.points);
        File file = new File(getFilesDir(), "shared/planned-route.gpx");
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            Toast.makeText(this, R.string.savingFailed, Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            GpxRouteExporter.exportRoute(route, file);
            Uri uri = FileProvider.getUriForFile(this, "de.tadris.fitness.fileprovider", file);
            FileUtils.saveOrShareFile(this, uri, "gpx");
        } catch (Exception e) {
            e.printStackTrace();
            showErrorDialog(e, R.string.error, R.string.routePlannerExportFailed);
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.list_workout_menu, menu);
        MenuItem planner = menu.findItem(R.id.actionOpenRoutePlanner);
        if (planner != null) {
            planner.setVisible(false);
        }
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.actionOpenSettings) {
            startActivity(new Intent(this, SettingsActivity.class));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (downloadLayer != null) {
            downloadLayer.onPause();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (downloadLayer != null) {
            downloadLayer.onResume();
        }
    }

    @Override
    protected void onDestroy() {
        if (map != null) {
            map.destroyAll();
        }
        AndroidGraphicFactory.clearResourceMemoryCache();
        super.onDestroy();
    }

    /** Invisible layer that receives map taps and turns them into route waypoints. */
    private class WaypointTapLayer extends Layer {
        @Override
        public void draw(BoundingBox boundingBox, byte zoomLevel, Canvas canvas, Point topLeftPoint) {
            // No drawing; tap handling only.
        }

        @Override
        public boolean onTap(LatLong tapLatLong, Point layerXY, Point tapXY) {
            addWaypoint(tapLatLong);
            return true;
        }
    }
}
