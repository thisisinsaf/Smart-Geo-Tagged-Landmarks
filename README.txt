Smart Geo-Tagged Landmarks (CSE 489 Lab Exam)
=================================================
Status: In Progress (Steps 1-2 completed; full details to be finalized in Step 14).

Project Overview
----------------
Android client (Kotlin, MVVM + Repository, Room, WorkManager, Retrofit, osmdroid)
for managing and visualizing Smart Geo-Tagged Landmarks.

Features Implemented (So Far)
-----------------------------
- Step 1: Project setup, Material 3 theme, BuildConfig API key injection via local.properties.
- Step 2: Remote layer (ApiConstants, ApiResult, safeApiCall, defensive DTOs, ApiService, RetrofitProvider, UrlUtils).

API Usage
---------
- Base URL: https://labs.anontech.info/cse489/exm3/api.php
- Endpoints configured: get_landmarks, visit_landmark, get_job_status, create_landmark, delete_landmark, restore_landmark.

Offline Strategy
----------------
- Planned in Steps 3, 4, 10, 13 (Room single source of truth + WorkManager background sync).

Architecture Used
-----------------
- MVVM + Repository pattern, manual ServiceLocator, Kotlin Coroutines.

Challenges Faced
----------------
- To be documented upon completion in Step 14.
