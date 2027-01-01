# Offline Maps & Route Planning

## What is implemented (MVP 1, phase A)

- **Map**: Mapsforge 0.11.0 with OSM tiles (Mapnik / Humanitarian / Thunderforest) via `MapManager`. Tile caching is enabled; no Mapbox SDK or API keys.
- **Interactive route planner**: `RoutePlannerActivity` (open from the "+" FAB or the overflow menu on the workout list).
  - Tap the map to add waypoints (start / intermediates / finish), undo, clear, fit-to-bounds.
  - `TrackGraphRoutingEngine`: builds a graph from **all locally recorded GPS workouts**, deduplicates nearby nodes, links close tracks into junctions, and runs Dijkstra shortest-path completely offline.
  - `StraightLineRoutingEngine`: fallback if no recorded track covers the waypoints.
  - Routes are stored offline in Room (`planned_route` table, DB version 4, migration 3→4) and exported as GPX 1.1 `<rte>` (`GpxRouteExporter`).
  - All routing math is pure Java (`GeoUtils`, `RoutePointCodec`, `RoutePlanner`) with JUnit tests in `app/src/test/java/de/tadris/fitness/route/RoutePlannerTest.java`.

## Why the personal track graph first?

GraphHopper offline routing needs a country/region OSM PBF extract (hundreds of MB) bundled or downloaded to the device. The track-graph engine delivers useful, road/trail-following offline routes immediately with **zero extra dependencies, zero downloads, and zero network calls**, using data the user already owns. Privacy-first and free.

## Plugging in GraphHopper (full offline OSM routing)

`RoutingEngine` is the extension point:

```java
public interface RoutingEngine {
    String getName();
    RouteResult compute(List<LatLong> waypoints,
                        List<List<LatLong>> recordedTracks,
                        double speedMetersPerSecond);
}
```

1. Add `com.graphhopper:graphhopper-core` (and Android-compatible `graphhopper-reader-osm`) to `app/build.gradle`.
2. Ship or download a per-region `.osm.pbf` extract to `getFilesDir()/maps/<region>.osm.pbf`.
3. Implement `GraphHopperRoutingEngine` using `new GraphHopper().forMobile()`, `setGraphHopperLocation(...)`, `setOSMFile(...)`, `importOrLoad()`, `route(...)` with the profile (`foot`, `bike`), and convert `PointList` to `List<LatLong>`.
4. Register it in `RoutePlanner.compute()` ahead of `TrackGraphRoutingEngine` when the PBF file exists.
5. For true offline basemaps, add Mapsforge `.map` vector files with `FileMapTileLayer`/`MapFile` alongside `TileDownloadLayer` in `MapManager` (tiles then fall back to offline vectors when there is no connection).

## Roadmap (remaining items)

- **MVP 1 phase B**: OSM PBF + Mapsforge offline vector map files and GraphHopper engine behind the same `RoutingEngine` interface; turn-by-turn navigation screen.
- **MVP 2**: Weekly AI Summary — FastAPI + LangGraph/LangChain backend (self-hosted, opt-in) consuming aggregated stats from Room, plus on-device ML Kit baseline summary; Room `Workout`/`WorkoutSample` already contain distance, speed, pace, ascent, calories, and timestamps.
- **Health Connect**: requires `targetSdk 34+` (now set); add Health Connect SDK and permission flow to import Garmin / Samsung Watch / Apple Watch (via Health) workouts.
- **Optional encrypted backup**: optional Supabase/Firebase sync with client-side encryption; keep the app offline-first by default.
