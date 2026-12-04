Smart Geo-Tagged Landmarks (CSE 489 Lab Exam)
=================================================

1. PROJECT OVERVIEW
-------------------
Smart Geo-Tagged Landmarks is an offline-first Android application written in
Kotlin for the CSE 489 Lab Exam. The app lets users explore geo-tagged landmarks
across Bangladesh on an interactive OpenStreetMap view, inspect and filter
landmarks sorted by live server score, record GPS-verified visits asynchronously
via background workers, track visit status history in real time, create new
landmarks with compressed photo uploads, and soft-delete or restore landmarks.

Build Setup Note (Clean Checkout):
- Add your personal key to `local.properties` at the project root:
    API_KEY=your_student_api_key_here
- `local.properties` is excluded by `.gitignore` and never committed to Git.
  Gradle exposes it as `BuildConfig.API_KEY` during build.


2. FEATURES IMPLEMENTED
-----------------------
All core and bonus/resilience requirements are implemented:

1) Map Tab (`MapFragment`, `MapViewModel`, `ColorUtils`, `MapTileSources`):
   - Renders OpenStreetMap (`osmdroid`) centered on Bangladesh (`23.685, 90.356`,
     zoom `7.0`) using app-private cache storage (no external storage permission).
   - Colors each marker dynamically along a Red -> Yellow -> Green gradient based
     on the live dataset's min..max score range (handling negative, positive,
     and equal scores without division by zero).
   - Displays a score-scale legend card and a tap-to-inspect bottom detail card
     showing photo (Coil), title, score, visit count, average distance, and
     a Visit button.
   - Configures a policy-compliant non-generic `User-Agent` and probes HTTPS tile
     sources (`MAPNIK`, `OSMFrance`, `OSMDE`, `ArcGISWorldStreet`, `OpenTopo`)
     against two distinct coordinates to automatically avoid blocked placeholder
     tiles.

2) Landmarks Tab (`LandmarksFragment`, `LandmarksViewModel`, `LandmarkAdapter`):
   - RecyclerView (`ListAdapter` + `DiffUtil`) displaying landmark thumbnail
     (Coil with placeholder/error fallback), title, score, and visit count.
   - Reactive sort toggle (`Score: High -> Low` / `Score: Low -> High`) and
     dynamic minimum-score `Slider` spanning the full dataset range (including
     negative scores), defaulted to unfiltered so all cached landmarks appear.
   - Pull-to-refresh (`SwipeRefreshLayout`), empty states, GPS Visit, and
     confirmation-guarded soft-Delete actions.

3) GPS & Async Visit Flow (`LocationHelper`, `VisitFlowCoordinator`,
   `VisitActionViewModel`, `VisitRepository`):
   - Runtime location permission flow (`ACCESS_FINE_LOCATION` /
     `ACCESS_COARSE_LOCATION`) with rationale/App Settings dialog on denial and
     Location Settings dialog when GPS is turned off.
   - Uses `FusedLocationProviderClient` (`getCurrentLocation` with timeout and
     `lastLocation` fallback).
   - Inserts every visit into Room first (`QUEUED`), then triggers WorkManager
     for guaranteed online or offline execution.

4) Activity Tab (`ActivityFragment`, `ActivityViewModel`, `VisitHistoryAdapter`):
   - Live Room-backed list of all visit attempts ordered newest-first.
   - Displays landmark title, formatted timestamp, and live status badge:
     - `QUEUED` -> "Queued (offline)"
     - `SUBMITTED` -> "Pending…" with progress indicator
     - `DONE` -> measured distance in meters (e.g., `123.45 m`)
     - `FAILED` -> error reason with one-tap Retry to re-queue in Room/WorkManager
   - Bottom navigation badge displays active queued/pending visit count.

5) Add/View Tab (`AddViewFragment`, `AddViewViewModel`, `ImageUtils`,
   `ManageLandmarkAdapter`, `PendingCreateAdapter`):
   - Create Landmark form with title, GPS autofill button + editable lat/lon,
     Photo Picker (`PickVisualMedia`), EXIF-aware rotation + downscaling/JPEG
     compression strictly under 2 MB (`filesDir/pending_uploads/`).
   - Uploads via `multipart/form-data` when online; automatically queues in
     `PendingCreateEntity` + `PendingCreateUploadWorker` when offline.
   - Active Landmarks section (soft-Delete) and Deleted Landmarks section
     (Restore) synced with Room and the server.

6) Offline Banner & Error Handling (`ConnectivityObserver`, `UiDialogs`, `safeApiCall`):
   - Live top offline banner driven by `ConnectivityManager.NetworkCallback`.
   - Silent offline auto-refresh on launch; explicit Snackbars/AlertDialogs for
     user-initiated failures and single non-stacking HTTP 403 invalid-key dialog.


3. API USAGE
------------
Base URL: `https://labs.anontech.info/cse489/exm3/api.php`
All endpoint/parameter constants are centralized in `data/remote/ApiConstants.kt`.
An OkHttp interceptor in `RetrofitProvider.kt` attaches `?key=<BuildConfig.API_KEY>`
to every request; `UrlUtils.kt` resolves relative `image` paths (`uploads/...`)
against `https://labs.anontech.info/cse489/exm3/` over HTTPS (`usesCleartextTraffic="false"`).

6 Endpoints Implemented in `ApiService.kt`:
1. `GET ?action=get_landmarks`
   Returns a bare JSON array of active landmarks (`id`, `title`, `lat`, `lon`,
   `image`, `is_active`, `visit_count`, `avg_distance`, `score`). Parsed
   defensively via `JsonElement` helpers in `RemoteDtos.kt` to tolerate
   numeric strings or nulls.
2. `POST ?action=visit_landmark` (JSON body: `landmark_id`, `user_lat`, `user_lon`)
   Asynchronous job creation returning `{"job_id": "...", "status": "pending"}`.
3. `GET ?action=get_job_status&job_id=...`
   Polled asynchronously for three states: `pending`, `done` (`distance` in
   meters), and `failed` (`error` message), plus HTTP 404 (`job_not_found`).
4. `POST ?action=create_landmark` (`multipart/form-data`)
   Parts: `title` (`text/plain`), `lat`, `lon`, and `image` (JPEG < 2 MB).
   Handles string `id` response `{"id": "..."}`.
5. `POST ?action=delete_landmark` (`application/x-www-form-urlencoded`, field `id`)
   Soft-deletes a landmark on the server.
6. `POST ?action=restore_landmark` (`application/x-www-form-urlencoded`, field `id`)
   Restores a previously soft-deleted landmark on the server.


4. OFFLINE STRATEGY
-------------------
- Room as Single Source of Truth (`AppDatabase`):
  UI screens observe Room `Flow` queries only (`landmarks`, `visits`,
  `pending_creates`). Network refreshes write into Room inside transactions so
  offline launches display the full cached dataset immediately.
- Reconciliation (`LandmarkDao.reconcileWithServer`):
  Never hard-deletes rows during refresh. Upserts active server landmarks, marks
  locally absent rows hidden (`isActiveOnServer = false`) without overwriting
  `isDeletedLocally = true`, keeping soft-deleted items visible in Restore.
- Visit Queue State Machine (`VisitEntity` / `VisitStatus`):
    `QUEUED` --(`VisitSubmitWorker`, `POST visit_landmark`)--> `SUBMITTED` (stores `jobId`)
    `SUBMITTED` --(`JobPollWorker`, `GET get_job_status`)--> `DONE` (stores `distanceMeters` + refreshes landmarks)
                                                          \-> `FAILED` (stores `errorMessage`, retryable)
- Background Execution (`WorkScheduler`):
  Uses `NetworkType.CONNECTED` constraints, exponential backoff (10s) on
  transient `IOException`/5xx errors, unique work names (`visit_submit`,
  `job_poll`, `pending_create_upload`) with idempotent `jobId == null` checks to
  prevent duplicate submissions, and 5s self-re-enqueued polling (capped at 30
  attempts) instead of blocking loops.
- Startup & Reconnect Recovery:
  `LandmarksApp.onCreate()` and `MainViewModel` (`ConnectivityObserver`)
  reset interrupted uploads and re-enqueue unfinished `QUEUED`/`SUBMITTED` work
  after app kill or device reboot.


5. ARCHITECTURE USED
--------------------
MVVM + Repository pattern with a manual ServiceLocator (`LandmarksApp`) and
Kotlin Coroutines / Flow (`StateFlow`, `SharedFlow`, `repeatOnLifecycle`):

Packages under `app/src/main/java/com/example/landmarks/`:
- `data/remote/`     - `ApiConstants`, `ApiResult` (`safeApiCall`), `RemoteDtos`,
                       `ApiService`, `RetrofitProvider`
- `data/local/`      - `LandmarkEntity`, `VisitEntity`, `PendingCreateEntity`,
                       `Converters`, `LandmarkDao`, `VisitDao`, `PendingCreateDao`,
                       `AppDatabase`
- `data/repository/` - `LandmarkRepository`, `VisitRepository`
- `work/`            - `WorkScheduler`, `VisitSubmitWorker`, `JobPollWorker`,
                       `PendingCreateUploadWorker`
- `ui/`              - `MainActivity`, `MainViewModel`, `common/` (`UiDialogs`,
                       `VisitActionViewModel`, `VisitFlowCoordinator`), `map/`,
                       `landmarks/`, `activity/`, `addview/`
- `util/`            - `ConnectivityObserver`, `LocationHelper`, `ImageUtils`,
                       `ColorUtils`, `UrlUtils`, `MapTileSources`

Data Flow:
  UI (Fragments & Adapters)
        ^  (StateFlow / SharedFlow)
        |
  ViewModels (Map, Landmarks, Activity, AddView, Main, VisitAction)
        ^  (Flow queries & suspend results)
        |
  Repositories (LandmarkRepository, VisitRepository)
        ^                       ^
        | (SSOT reads/writes)   | (sync & background jobs)
  Room Database (AppDatabase)   WorkManager Workers & Retrofit ApiService


6. CHALLENGES FACED
-------------------
1) Async Visit Polling Without Duplicate Requests or Blocking Loops:
   Designed a persistent `QUEUED -> SUBMITTED -> DONE/FAILED` Room state machine
   where `VisitSubmitWorker` only submits rows with `jobId == null`, and
   `JobPollWorker` self-reschedules with a 5-second delay under unique work names.
2) Negative Server Scores in Both Map Coloring & List Slider:
   Observed real server scores spanning negative values (e.g., `-1034336.3` to
   `0.0`). Updated `LandmarksViewModel` and `LandmarksFragment` to use dynamic
   dataset `floor(min)..ceil(max)` bounds with an unfiltered initial state and
   safe widening-then-narrowing Material `Slider` updates instead of clamping at `0`.
3) OpenStreetMap `403 Access blocked` Policy & Cached Error Tiles:
   `osmdroid` defaulted `User-Agent` to `com.example.landmarks` (blocked by OSM's
   Tile Usage Policy) and persisted it in `osmdroid_prefs.xml` while caching
   warning PNG tiles returned with HTTP `200 OK`. Resolved by configuring and
   saving a unique non-generic `User-Agent` before `MapView` loads, bumping a
   cache-purge flag to wipe stale `cacheDir`/`filesDir` tile caches, and adding
   two-coordinate tile probing (`MapTileSources`) with automatic HTTPS fallbacks.
4) Multipart Image Upload Under 2 MB From Scoped `content://` URIs:
   Built `ImageUtils` to read EXIF orientation, downsample large bitmaps on
   `Dispatchers.IO`, compress JPEGs iteratively under 2 MB, persist pending files
   inside `filesDir/pending_uploads/` for offline worker retries, and clean up
   draft files on cancellation or completion.
5) Keeping Soft-Deleted Landmarks Restorable Across Refreshes:
   Since `get_landmarks` excludes deleted items, `reconcileWithServer` marks
   absent rows inactive rather than deleting them from Room so locally deleted
   landmarks remain accessible in the Restore section.
