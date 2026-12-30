# CivicEye — Modules 1, 2, 3, 4, 5, 6, 7 & 8

Native Android app built with **Kotlin**, **Jetpack Compose (Material 3)**, **MVVM**, **Navigation Compose**, **Hilt**, **Retrofit + OkHttp**, **Android Keystore–encrypted DataStore**, **Room Database**, **WorkManager**, **Firebase Cloud Messaging (FCM)**, **CameraX**, **Android Photo Picker**, **Fused Location Provider**, **osmdroid + osmbonuspack (`RadiusMarkerClusterer`)**, **MPAndroidChart**, and **Coil**.

> **Current Scope:**
> - **Module 1:** Registration, Login, Forgot/Reset Password, Role-Based Access (`citizen`, `officer`, `worker`, `admin`), Profile management, Logout, and Access Denied guard.
> - **Module 2:** Citizen Complaint Registration (Citizen Dashboard, 4-step Report Wizard, CameraX + Photo Picker + image compression, GPS + OpenStreetMap picker, My Complaints with search/filter/pull-to-refresh/pagination, Complaint Details with carousel/map/tracker, Edit Complaint, and Withdraw with reason dialog).
> - **Module 3:** AI-Based Image Detection (app side — calls FastAPI backend via Retrofit, never runs on-device). Per-photo **AI Detection Preview** in Report Step 2 with **Use AI suggestion / Keep my choice**, privacy notice, 15s timeout & Retry, offline handling, cancel-on-remove; **AI Detection Result** section on Complaint Details with Original/Annotated toggle, swipe pager, responsive fractional `BoxOverlay`, color-coded confidence bar, Demo mode & manual review badges, mismatch alert, pending shimmer + 10s polling up to 2 min, failed & nothing-detected fallbacks; and Step 2 tracker enrichment.
> - **Module 4:** GPS Location & Map Monitoring (clustered OpenStreetMap monitoring screen, role-based visibility, debounced viewport loading, Filter & Preview bottom sheets, Nearby complaints in Report wizard Step 3, Officer/Admin Area Overview & Hotspots view, and "Open in Google Maps" navigation helper).
> - **Module 5:** Smart Complaint Management (`officer` department-scoped review queue + small `admin` Categories & Departments view: 7 screens — Queue, Review Detail with AI vs. citizen comparison & `osmdroid` map, Approve & Route dialog, Reject with mandatory reason, Reroute Department, immutable Audit History, and Admin Categories & Departments). Offline read-only Room cache, citizen/officer Module 8 notifications, `civiceye://review/{complaintId}` deep links, 409 conflict refresh, and withdrawn-by-citizen handling.
> - **Module 6:** Government Officer Dashboard (`officer` home replacement + `admin` Department Comparison view — 8 screens: Dashboard with MPAndroidChart trend & bar charts + period selector + KPI cards + Needs Attention list, All Department Complaints with filters/pagination/multi-select bulk assign up to 20, Complaint Details with dialer Call button & immutable history, Assign/Bulk-Assign/Reassign Worker with workload & unavailability warnings, Worker List & Detail, Deadline & Priority dialogs, Department Performance, and Priority/Overdue Map quick chips). Offline read-only Room cache, Module 8 cross-role alerts, `civiceye://dashboard/{complaintId}` deep links, and 409 conflict / worker-issue debug triggers.
> - **Module 7:** Field Worker Management (`worker` role only — 9 glove-friendly screens: Worker Home, Assigned Tasks, Task Details with safety banner/AI summary/rework reason, Task Location with `osmdroid` + Google Maps Navigation, Start Work confirmation dialog, Before/After Repair Evidence upload with persistent storage & sync badges, Complete Repair with 100 m Haversine distance warning, Report an Issue without changing status, and read-only Work History). Offline-ready via Room cache + WorkManager queue with exponential backoff, unsynced-upload logout warning, 409 conflict refresh, and `civiceye://task/{taskId}` deep links.
> - **Module 8:** Complaint Tracking & Notifications (8-stage progress tracker, Track Complaint search by ID with 30s foreground auto-refresh, Notification Centre with Room offline cache/unread filter/swipe-to-delete/mark-all-read, bell unread badge on all Home screens, Reopen Complaint flow within 15 days with optional 0–3 photos, Notification Settings in Profile, FCM push channels with `VISIBILITY_PRIVATE` lock-screen privacy, WorkManager 15-min background sync, and deep-link routing gated behind login).
> - **Not built yet:** Module 9 AI priority prediction, Module 10 duplicate detection, Module 11 repair verification, and Module 12 admin analytics & PDF/Excel reports (marked with `TODO` comments in code).

---

## Setup & How to Run

1. Open the project in Android Studio (JDK 11+, minSdk 24, targetSdk 37).
2. Let Gradle sync and run on an emulator or device (portrait mode).
3. `USE_MOCK_API = true` is enabled by default so every Module 1 & Module 2 flow works without running a backend.

*(Note: `applicationId` is `com.civiceye.app` and all app source code lives in `package com.civiceye.app`. The Gradle `namespace` stays `com.example` to keep generated `R` / `BuildConfig` references and template tests compatible.)*

---

## Permissions Added in Module 2

| Permission | Purpose | Requested |
| :--- | :--- | :--- |
| `INTERNET`, `ACCESS_NETWORK_STATE` | API calls & connectivity detection | Install-time |
| `CAMERA` | Taking issue photos with CameraX | At runtime (with rationale dialog + Settings link if permanently denied) |
| `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` | Reading GPS coordinates via Fused Location Provider | At runtime (with rationale dialog + Settings link if permanently denied) |
| `POST_NOTIFICATIONS` *(Android 13+, Module 8)* | Delivering complaint update & repair completed push alerts | At runtime with short explanation **after the first complaint is submitted** (in-app inbox still works if denied) |

> **Gallery images:** Uses the zero-permission Android Photo Picker (`PickMultipleVisualMedia`) — no broad storage/media permissions requested.
> **Maps:** Uses **osmdroid (OpenStreetMap)** with an app-private cache — **no API key required**.
> **Firebase Cloud Messaging (FCM):** Optional in mock mode! The app builds and runs without `app/google-services.json` (push stays disabled, no crash). To enable real FCM push notifications:
> 1. Create a Firebase project at [console.firebase.google.com](https://console.firebase.google.com/).
> 2. Add an Android app with package name `com.civiceye.app`.
> 3. Download `google-services.json` and place it at `app/google-services.json`.
> 4. Rebuild and sign in — CivicEye automatically registers the FCM token via `POST /api/devices/register`.
> **Module 7 Permissions:** No additional dangerous permissions were required — Module 7 reuses `CAMERA` (before/after photos), `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` (evidence GPS stamp & 100 m completion distance check), `POST_NOTIFICATIONS` (`task_assigned`, `deadline_alert`, `rework_needed`), and the zero-permission Android Photo Picker. Deep links use `civiceye://task/{taskId}`.

---

## Mock Login Credentials (`USE_MOCK_API = true`)

| Role | Email | Mobile | Password |
| :--- | :--- | :--- | :--- |
| **Citizen** | `citizen@civiceye.in` | `9876543210` | `Citizen@123` |
| **Officer** | `officer@civiceye.in` | `9876543211` | `Officer@123` |
| **Worker** | `worker@civiceye.in` | `9876543212` | `Worker@123` |
| **Admin** | `admin@civiceye.in` | `9876543213` | `Admin@123` |

- **Mock Forgot/Reset Password Code:** `123456`

### Seeded Mock Complaints (owned by demo citizen `u-citizen-1`)

| ID | Category | Status | Editable / Withdrawable |
| :--- | :--- | :--- | :--- |
| `CE-2026-1046` | Pothole | `submitted` | Yes |
| `CE-2026-1045` | Garbage | `in_progress` | No |
| `CE-2026-1044` | Broken Streetlight | `under_review` | No |
| `CE-2026-1043` | Road Damage | `repaired` | No |
| `CE-2026-1042` | Drainage Blockage | `closed` | No |
| `CE-2026-1041` | Waterlogging | `withdrawn` | No |

*(A 7th complaint `CE-2026-9999` belongs to `u-other-99` internally and is filtered out to verify strict citizen ownership isolation.)*

---

## Switching to Your Real FastAPI Backend

In `app/build.gradle.kts`, update:

```kotlin
buildConfigField("Boolean", "USE_MOCK_API", "false")
buildConfigField("String", "API_BASE_URL", "\"https://your-domain.com/api/\"")
```

For a local FastAPI server on an **Android Emulator**, use `http://10.0.2.2:8000/api/` (allowed in `res/xml/network_security_config.xml`).

### API Endpoints (prefix `/api`)

**Module 1 — Auth & Profile**
- `POST /auth/register` — citizen-only registration
- `POST /auth/login` — returns `access_token` and `user`
- `GET /auth/me`
- `POST /auth/forgot-password`
- `POST /auth/reset-password`
- `GET /users/profile` & `PUT /users/profile`
- `PUT /users/change-password`

**Module 2 — Citizen Complaints**
- `GET /categories`
- `POST /complaints` — multipart (`category_id`, `description`, `latitude`, `longitude`, `address`, `area`, `district`, 1–5 compressed `images`)
- `GET /complaints/my?status=&search=&page=&page_size=`
- `GET /complaints/{id}`
- `PUT /complaints/{id}` — only while status is `"submitted"`
- `PATCH /complaints/{id}/withdraw` — body `{ "reason": "..." }`, only while status is `"submitted"`

**Module 3 — AI-Based Image Detection (FastAPI Backend)**
- `POST /ai/predict-preview` — multipart single `image` (EXIF-rotated, max 1600px, JPEG quality 80). Returns `PredictionPreview` (`detected_category`, `confidence`, `detections`, `annotated_image_url` or `annotated_image_base64`, `demo_mode`, `needs_manual_review`, `model_version`) without creating a complaint.
- `GET /complaints/{id}/ai-result` — returns `AiResult` (`status`: `pending` / `completed` / `failed`, `detected_category`, `confidence`, `detections`, `annotated_image_url`, `needs_manual_review`, `demo_mode`, `model_version`, `created_at`).
- `GET /ai/health` — returns `status`, `model_loaded`, `demo_mode`, `model_version`.

**Expected Backend Detection Keys & Bounding Boxes**
- Exact `detected_category` keys: `pothole`, `road_damage`, `garbage`, `broken_streetlight`, `drainage_blockage`, `waterlogging`, `unknown`.
- Each item in `detections` must return `bounding_box: { "x": float, "y": float, "width": float, "height": float }` as **fractions `0.0..1.0`** of image width and height so overlays scale accurately to any screen size.
- **Connecting the Real FastAPI Backend:** Set `USE_MOCK_API = false` and `API_BASE_URL` in `app/build.gradle.kts` (`http://10.0.2.2:8000/api/` for a local emulator server). Ensure your FastAPI endpoints return the JSON fields above and set `demo_mode: false` when serving real model predictions.

### Module 3 Mock Dataset (`FakeAiRepository`)
- **Demo mode:** Every mock response sets `demo_mode = true` so the UI always displays the **Demo mode** badge (model version `civic-yolo-demo-v0.1`).
- **Simulated delay:** 1.2–1.8 s on preview calls and ~1.05 s on complaint AI result calls so loading indicators and shimmer states are visible.
- **Preview filename hints:** Naming a photo with `garbage`/`trash`/`waste`, `light`/`lamp`, `drain`, `water`/`flood`, `road`/`crack`, `unknown`/`room`/`selfie`/`face`, or `fail`/`error` triggers the matching mock result. Otherwise, uploads cycle across all 7 categories plus a low-confidence sample (`needs_manual_review = true`).
- **Seeded Complaint AI States:**
  - `CE-2026-1046` — **Completed** (`pothole`, `91%`, 2 bounding boxes — matches citizen choice; also enriches Step 2 in the Status Tracker).
  - `CE-2026-1045` — **Completed mismatch** (`road_damage`, `76%` vs. citizen's *Garbage* — shows mismatch notice & manual review badge).
  - `CE-2026-1044` — **Completed low confidence** (`broken_streetlight`, `42%` — red bar & *Needs manual review* badge).
  - `CE-2026-1043` — **Nothing detected** (`unknown`, empty boxes — *"No problem detected, an officer will review it"*).
  - `CE-2026-1042` — **Failed** (`status = "failed"` — *"AI check failed, an officer will review it"*).
  - `CE-2026-1041` — **Completed** (`waterlogging`, `84%`).
  - `CE-2026-3002`–`3008`, `3010` — Completed samples covering every category.
  - `CE-2026-3001` (and newly created IDs) — **Pending → Completed polling** (returns `pending` on the first 2 polls, then `completed` on the 3rd poll so shimmer + 10s polling can be tested end-to-end).

**Module 4 — GPS Location & Map Monitoring**
- `GET /map/complaints?category_id=&status=&area=&date_from=&date_to=&min_lat=&max_lat=&min_lng=&max_lng=&limit=` — lightweight non-PII `MapComplaint` items capped at 500
- `GET /map/nearby?latitude=&longitude=&radius_m=` — nearby public complaints (default 500 m, no personal details)
- `GET /map/areas` — `AreaStat` list (area, total, pending, resolved)
- `GET /map/hotspots?min_count=` — distance-clustered complaint hotspots (officer & admin only)

### Module 4 Mock Dataset (`FakeMapRepository`)
- **40 complaints** seeded around **Erode, Tamil Nadu** (`11.3410, 77.7172`), with codes `CE-2026-2001` to `CE-2026-2040`.
- **3 clear hotspots:** Erode Bus Stand (10), Perundurai Road (9), and Mettur Road (8), plus 13 dispersed complaints across Surampatti, Thindal, Sathy Road, Sampath Nagar, Veerappanchatram, and Karungalpalayam.
- **Role rules:** Citizen sees own complaints only; Officer sees `"roads"` department; Worker sees assigned placeholder (`u-worker-1`); Admin sees all 40.
- **Privacy:** `MapComplaint` never includes citizen name, phone, or email.
- **Clustering library:** `com.github.MKergall:osmbonuspack:6.9.0` (via JitPack) provides `RadiusMarkerClusterer`.

---

## How to Test Module 2 Screens

Sign in as **Citizen** (`citizen@civiceye.in` / `Citizen@123`):

1. **Citizen Home:** Check **Total (6)**, **Pending (3)**, **Resolved (2)** counts, latest 5 complaints, and tap **Report an issue**.
2. **Report New Issue (4 steps):**
   - *Step 1 (Category):* Try tapping **Continue** without selecting to see validation; choose **Pothole** (or any of the 7 icon cards).
   - *Step 2 (Details & Photos):* Enter `< 10` chars to verify error; attach 1–5 photos via **Camera** (CameraX) or **Gallery** (Photo Picker). Photos are validated (`jpg`, `jpeg`, `png`, `webp`), EXIF-rotated, resized to max 1600px, compressed at JPEG quality 80, and capped at 5 MB.
   - *Step 3 (Location):* Tap **Use my current location** (shows rationale dialog before requesting permission; if GPS is off, offers Location Settings shortcut) or tap/drag the OpenStreetMap pin directly. Address auto-fills via Geocoder with coordinate fallback.
   - *Step 4 (Review & Submit):* Review sections, jump back to edit any step, then tap **Submit Complaint** (button shows progress & disables to prevent double submits).
   - *Success Screen:* Shows generated ID (`CE-2026-1047`) and **Track complaint** button.
3. **My Complaints (Complaints tab):** Search by ID (e.g. `1045`), filter by status chips, pull down to refresh, and tap **Load more complaints** to test pagination (page size 4).
4. **Complaint Details:** Open `CE-2026-1046` (`submitted`) to inspect image carousel, description, OpenStreetMap pin, status timeline, and **Edit / Withdraw** buttons. Open `CE-2026-1045` (`in_progress`) to verify **Edit / Withdraw** are hidden.
5. **Edit Complaint:** On `CE-2026-1046`, tap **Edit** to reopen the pre-filled wizard and save updated details.
6. **Withdraw:** On a `submitted` complaint, tap **Withdraw**, test short-reason validation, enter a valid reason, and confirm — status changes to red **Withdrawn** and Edit/Withdraw disappear.

## How to Test Module 4 Screens

1. **Complaint Map (Map tab — all roles):**
   - Starts centered on your device location if permission is already granted, or **Erode (`11.3410, 77.7172`)** otherwise.
   - Markers are colored by status: **Submitted** (blue), **In Progress** (orange), **Repaired** (green), **Closed** (grey), and cluster when zoomed out.
   - Pan/zoom to trigger debounced (~500 ms) viewport queries; check the loading pill and visible issue count.
   - Tap **Filters** to filter by category, status, area, or date range (Apply / Reset).
   - Tap any marker to open the privacy-safe **Preview bottom sheet** and tap **View details** (read-only for non-citizens).
   - Tap **My location** FAB to test the rationale dialog, GPS-off prompt, or recenter.
2. **Hotspots & Area Overview (Officer & Admin only):**
   - Sign in as **Officer** (`officer@civiceye.in` / `Officer@123`) or **Admin** (`admin@civiceye.in` / `Admin@123`).
   - On the **Map** tab, toggle **Hotspots** to draw hotspot circles and display the clickable hotspot list below the map.
   - Tap **Areas** (or **View Area Overview** on Home) to search sorted areas; tap any area to open the Map filtered to that area.
   - Sign in as **Citizen** or **Worker** to confirm Hotspots/Areas are hidden and navigating directly to Area Overview shows Access Denied.
3. **Nearby Complaints (Report Wizard Step 3):**
   - Move/tap the pin near **Erode Bus Stand** (`11.3418, 77.7175`) to see `"N similar issues reported nearby"` as a non-blocking card.
4. **Open in Google Maps (Complaint Details):**
   - Open any complaint detail screen and tap **Open in Google Maps** (falls back to `geo:` or browser OpenStreetMap if Google Maps isn't installed).

### Setting Mock GPS Location in Android Emulator

1. Open **Extended Controls** (`...` button on the emulator toolbar) → **Location**.
2. Enter Erode coordinates such as **Lat `11.3418`, Lon `77.7175`** (Erode Bus Stand) or **`11.3352`, `77.7034`** (Perundurai Road).
3. Click **Set Location**, then tap **My location** in the app or **Use my current location** in the Report wizard.

**Module 8 — Complaint Tracking & Notifications**
- `GET /complaints/track/{complaint_code}` — limited public view unless viewer owns the complaint
- `GET /notifications?page=&page_size=&unread_only=` — paginated notification list
- `GET /notifications/unread-count`
- `PATCH /notifications/{id}/read`
- `PATCH /notifications/read-all`
- `DELETE /notifications/{id}`
- `POST /devices/register` — registers FCM token (`token`, `platform`) after login or token refresh
- `DELETE /devices/{token}` — unregisters token on logout / 401
- `POST /complaints/{id}/reopen` — multipart (`reason`, 0–3 optional `photos`), only `repaired`/`closed` within 15 days
- `GET /complaints/{id}/reopen-requests`

### Module 8 Mock Dataset (`FakeTrackingRepository`)
- **Notifications:** 10 seeded alerts for `u-citizen-1` (mix of read/unread across `status_changed`, `repair_completed`, `complaint_rejected`, `reopen_update`, `deadline_alert`) plus 2 isolated alerts for `u-officer-1` to verify multi-account isolation.
- **Tracked complaints (`CE-2026-3001` to `CE-2026-3011`):**
  - `CE-2026-3001`..`CE-2026-3008` cover all 8 lifecycle stages (`submitted` through `closed`).
  - `CE-2026-3008` already has a **pending** reopen request (prevents duplicate submissions).
  - `CE-2026-3009` is **reopened**; `CE-2026-3010` is **rejected** with reason; `CE-2026-3011` was closed 22 days ago (15-day reopen window **expired**).
  - `CE-2026-2001` demonstrates public-only tracking view (personal details hidden).
- **Simulating status changes & push alerts:** In debug builds (`USE_MOCK_API = true`), tap **Debug: Simulate Next Status** on **Track Complaint** or **Simulate Next Status (Debug)** on **Complaint Details** to advance the stage and generate a notification. Use **Send test notification (Debug)** in **Profile → Notification Settings** to preview the OS notification channel & lock-screen privacy (`VISIBILITY_PRIVATE`).

## How to Test Module 8 Screens

1. **Bell Badge & Notification Centre:** Sign in as Citizen (`u-citizen-1`). Tap the bell icon with the unread badge in the Home top bar. Test **All / Unread** chips, pull-to-refresh, swipe left to delete, **Read all**, and tapping an alert to mark it read and open its complaint details.
2. **Track Complaint:** From Citizen Home, tap **Track Complaint**. Use the quick test chips (`3001`–`3010`) or enter any ID (e.g., `CE-2026-3006` or public `CE-2026-2001`). Confirm the 8-stage `StatusTracker` highlights completed, current, and upcoming steps and auto-refreshes every 30 s while in the foreground.
3. **Reopen Complaint:** Open `CE-2026-3007` (`repaired`, within 15 days) and tap **Reopen complaint** (reason >= 10 chars, 0–3 optional photos). Open `CE-2026-3008` to see the existing pending request banner instead of a duplicate form, and `CE-2026-3011` to verify the expired 15-day window blocks reopening.
4. **Notification Settings & Multi-Account Isolation:** Open **Profile → Notification Settings** to toggle master/per-type switches and send a test notification. Logout (clears Room cache, unregisters FCM token, clears OS notifications), then sign in as **Officer** (`officer@civiceye.in`) to verify only Officer's 2 notifications appear.
5. **Deep Links:** Tapping a local/FCM notification or opening `civiceye://complaint/CE-2026-3006` routes directly to Complaint Details (if logged out, redirects to Login first and opens the complaint immediately after sign-in).

## How to Test Module 3 Screens

Sign in as **Citizen** (`citizen@civiceye.in` / `Citizen@123`):

1. **Report New Issue — Step 2 (AI Detection Preview):**
   - Pick a category in Step 1 (e.g., *Garbage*) and move to Step 2.
   - Notice the one-line privacy reminder above the photo controls (avoid faces & number plates).
   - Add 1–3 photos via **Camera** or **Gallery**. Each photo shows an **AI Detection Preview** card with a **Demo mode** badge, category label, and color-coded confidence bar (`>= 70%` green, `50–70%` orange, `< 50%` red, `unknown` grey).
   - Verify the app **never auto-changes** your selected category: tap **Use AI suggestion** to accept or **Keep my choice** to keep your own.
   - Verify **Submit** is never blocked while AI checks run or fail.
   - Toggle Airplane Mode before adding a photo to verify `"AI preview needs internet"` and **Retry** once back online.
   - Remove a photo while loading to confirm the in-flight check is cancelled cleanly; already-checked photos do not re-call the API when stepping back/forth.
2. **Complaint Details — AI Detection Result:**
   - **`CE-2026-1046`:** High-confidence **Pothole** (`91%`) with 2 color-coded bounding boxes, **Original / Annotated** toggle, **Demo mode** badge, model version, and Step 2 timestamp enrichment in the Status Tracker.
   - **`CE-2026-1045`:** **Category mismatch** notice (*Road Damage* detected vs. *Garbage* selected) + **Needs manual review** badge.
   - **`CE-2026-1044`:** **Low confidence** (`42%`, red bar) + **Needs manual review** badge.
   - **`CE-2026-1043`:** **Nothing detected** — shows *"No problem detected, an officer will review it"*.
   - **`CE-2026-1042`:** **Failed** — shows *"AI check failed, an officer will review it"*.
   - **`CE-2026-3001` (via Track Complaint) or a newly submitted complaint:** Starts in **Pending** (shimmer + *"AI is checking your photo..."*) and polls every 10 s (up to 2 min), transitioning automatically to **Completed** on the 3rd poll.

**Module 7 — Field Worker Management**
- `GET /worker/tasks?status=&sort=&search=&priority=&page=&page_size=` — assigned tasks sorted by deadline or priority
- `GET /worker/tasks/{id}` — task details, updates, before/after evidence photos, and repair report
- `PATCH /worker/tasks/{id}/start` — moves `work_assigned -> in_progress` with optional remarks and saved start timestamp
- `POST /worker/tasks/{id}/photos` — multipart (`image_type`: `repair_before` / `repair_after`, 1–5 compressed images, `latitude`, `longitude`, `captured_at`, `is_from_gallery`)
- `POST /worker/tasks/{id}/complete` — requires `>= 1` before & `>= 1` after photo, `repair_description` (`>= 10` chars), optional `materials_used`, completion `latitude`/`longitude`, and `distance_from_site_m` (worker can never set `closed`)
- `POST /worker/tasks/{id}/issue` — reports a blocker (`reason`, `remarks`, optional photo); task status remains unchanged
- `GET /worker/summary` — counts for `new`, `in_progress`, `completed_today`, and `overdue`

### Module 7 Mock Dataset (`FakeWorkerRepository`)
- **8 tasks around Erode, Tamil Nadu** for demo worker `u-worker-1` (`worker@civiceye.in` / `Worker@123`):
  - `WT-2026-4001` — **New (Overdue, High)** — Deep pothole near Erode Bus Stand
  - `WT-2026-4002` — **New (Today, Medium)** — Broken streetlight on Perundurai Road
  - `WT-2026-4003` — **In Progress (Today, High)** — Road damage on Mettur Road (pre-seeded with 1 before photo)
  - `WT-2026-4004` — **In Progress (Tomorrow, Low)** — Drainage blockage at Surampatti
  - `WT-2026-4005` — **Rework Needed (Overdue, High)** — Rejected by officer with reason (placeholder from Module 11)
  - `WT-2026-4006` — **Repaired / Waiting for verification** (Completed today) — Sathy Road
  - `WT-2026-4007` — **Closed (Read-only history)** — Sampath Nagar
  - `WT-2026-4008` — **New (Due in 2 days, Low)** — Karungalpalayam
- **Ownership isolation:** `WT-2026-9991` is assigned to `u-worker-2` and is never returned to `u-worker-1`.
- **Worker notifications:** 3 seeded alerts (`task_assigned` -> `WT-2026-4001`, `rework_needed` -> `WT-2026-4005`, `deadline_alert` -> `WT-2026-4002`).

## How to Test Module 7 Screens

Sign in as **Worker** (`worker@civiceye.in` / `Worker@123`):

1. **Worker Home (Home tab):** Verify the 4 summary cards (**New: 3**, **In Progress: 3**, **Done Today: 1**, **Overdue: 2**), Today's/overdue task list sorted by deadline, and notification bell unread badge.
2. **Assigned Tasks (Tasks tab):** Switch between **New**, **In Progress**, and **Completed** tabs; search by ID/area (e.g., `4005` or `Thindal`); filter by priority or sort by deadline/priority; verify overdue labels appear in red and rework banner appears on `WT-2026-4005`.
3. **Task Details:** Open `WT-2026-4001` to view the problem photo carousel (tap to pinch-zoom), dismissible road-work safety reminder, read-only AI summary card, and 56 dp glove-friendly buttons. Open `WT-2026-4005` to see the officer's **Rework needed** reason; open `WT-2026-4007` to verify it is read-only.
4. **Task Location:** From Task Details tap **View Location / Navigate** to inspect the `osmdroid` map with problem & worker GPS pins, live Haversine distance, and **Navigate with Google Maps** (falls back to `geo:` or browser OpenStreetMap).
5. **Start Work (Confirm Dialog):** On `WT-2026-4001`, tap **Start Work**, add optional remarks, and confirm — status transitions `work_assigned -> in_progress` and records the start time.
6. **Upload Repair Evidence:** Open `WT-2026-4003` -> **Add Before/After Photos**. Attach photos using **Camera** (CameraX) or **Gallery** (Photo Picker). Photos are compressed (max 1600 px, JPEG 80, <= 5 MB, EXIF-rotated), saved persistently in `filesDir/worker_uploads/`, and display GPS/time stamp, **Camera vs Gallery** badge, and sync status badge.
7. **Complete Repair:** On `WT-2026-4003` (after adding >= 1 after photo), enter a 10+ char description, optional materials, review the side-by-side `BeforeAfterView`, check the confirmation box, and submit. If your GPS position is **> 100 m** from the task site, confirm the distance warning dialog (records `distance_from_site_m`). Status moves to **Waiting for verification** (`repaired`) — never `closed`.
8. **Report an Issue:** On any active task tap **Report Issue**, pick a reason, enter remarks (and optional photo), and submit — confirm the task status stays unchanged.
9. **Work History (History tab):** View read-only **Repaired** (`WT-2026-4006`) and **Closed** (`WT-2026-4007`) tasks with completion dates and before/after photos.
10. **Offline Mode, WorkManager Queue & Conflict Handling:**
    - Load Tasks while online once so Room caches all 8 tasks.
    - Enable **Airplane Mode**, then **Start Work** on `WT-2026-4002` and add a photo — confirm the task updates optimistically, shows a **Pending sync** badge, and survives closing the app.
    - Open **Profile -> Logout** while offline actions are queued to verify the **unsynced uploads warning** inside the confirmation dialog.
    - Turn network back on — WorkManager drains the queue with exponential backoff (15 s base, capped at 15 min) and clears the badge (or tap **Sync now** on Worker Home).
    - On any active Task Details screen in mock mode, tap **Debug: Simulate 409 Conflict** and then try **Start Work** / **Complete** to verify the task safely refreshes instead of overwriting officer changes.
    - Test `civiceye://task/WT-2026-4001` (or tap a worker notification) to verify deep linking (routes through Login first if logged out).

**Module 5 — Smart Complaint Management (Officer & Admin)**
- `GET /officer/complaints?status=&category_id=&area=&needs_manual_review=&search=&sort=&page=&page_size=` — department-scoped queue for officers, all departments for admins (no citizen phone/email PII)
- `GET /officer/complaints/{id}` — complaint details + immutable audit history
- `PATCH /officer/complaints/{id}/start-review` — moves `submitted` / `ai_detection_completed` / `reopened` -> `under_review`
- `POST /officer/complaints/{id}/approve` — confirms `final_category_id` & `department_id` (moves `under_review` -> `assigned`; never overwrites `citizen_category`)
- `POST /officer/complaints/{id}/reject` — rejects with mandatory `rejection_reason` (`not_infrastructure_issue`, `unclear_photo`, `wrong_location`, `already_resolved`, `spam_or_fake`, `other` with mandatory remarks)
- `POST /officer/complaints/{id}/reroute` — moves complaint between departments while `under_review` or `assigned`
- `GET /officer/complaints/{id}/history` — immutable review history
- `GET /departments` — department list (`Roads & Bridges`, `Electrical & Streetlights`, `Sanitation & Drainage`)
- `GET /admin/categories`, `POST /admin/categories`, `PUT /admin/categories/{id}` — admin category & department mapping management

### Module 5 Mock Dataset (`FakeOfficerRepository`)
- **15 complaints** (`CE-2026-5001`–`CE-2026-5015`) across **3 departments**:
  - **Roads & Bridges (`dept-roads` — 10 complaints visible to `u-officer-1`):** `CE-2026-5001` (`ai_detection_completed`), `5002` (AI mismatch: *Pothole* vs `road_damage`), `5003` (`submitted`, `unknown` low confidence), `5004` (`under_review`), `5005` (`under_review`, low confidence & rerouted), `5006` (`assigned`), `5007` (`repaired`), `5008` (`closed`), `5009` (`withdrawn`), `5010` (`rejected` with reason).
  - **Electrical & Streetlights (`dept-elec` — 3 complaints, hidden from `u-officer-1`):** `CE-2026-5011`–`5013`.
  - **Sanitation & Drainage (`dept-san` — 2 complaints, hidden from `u-officer-1`):** `CE-2026-5014`–`5015`.
- **7 categories** including `Damaged Road Signage` (`complaint_count = 0`, deletable).
- **Notifications:** Demo officer `u-officer-1` receives 2 seeded alerts (`new_complaint` -> `CE-2026-5001`, `rerouted_complaint` -> `CE-2026-5005`). Citizens receive `status_changed` and `complaint_rejected` (with reason) on review actions. Deep links use `civiceye://review/{complaintId}`.

## How to Test Module 5 Screens

Sign in as **Officer** (`officer@civiceye.in` / `Officer@123`):

1. **Officer Home -> Complaint Queue (Queue tab):** Confirm **10** Roads & Bridges complaints appear (Electrical & Sanitation are hidden). Switch tabs (**New / Under Review / Needs Manual Review / Processed**), search by code/area, filter by category/area, and sort by newest/oldest/priority.
2. **Complaint Review (`CE-2026-5001`, `5002`, `5003`):** Opening `CE-2026-5001` auto-calls `start-review` (`under_review`) and notifies the citizen. Inspect the photo carousel (tap to pinch-zoom), embedded `osmdroid` map, **Citizen vs. AI Category Comparison** (`5002` shows mismatch flag; `5003` shows low-confidence/unknown amber flag), and confirm **citizen phone & email are never displayed**.
3. **Approve & Route Dialog:** From `under_review`, tap **Approve & Route**, change **Final Category** to see **Department** auto-update, add optional remarks, and confirm. Check the citizen's original category stays unchanged while status becomes `assigned`.
4. **Reject Complaint:** Tap **Reject**, test that submitting without a reason or selecting **Other** with `< 5` characters shows validation errors, then reject with a valid reason — citizen receives a `complaint_rejected` notification containing the reason and Approve is disabled.
5. **Reroute Department:** On `CE-2026-5004` (`under_review`), tap **Reroute**, choose another department (e.g., *Sanitation & Drainage*), enter a reason, and confirm — history records the reroute and a `rerouted_complaint` notification is generated.
6. **Complaint History:** Tap **View Full History** on any complaint to inspect the read-only chronological audit timeline.
7. **Offline Mode, 409 Conflict & Withdrawn:** Load the queue once online, then enable **Airplane Mode** — the queue/detail remain readable with the offline banner, while Approve/Reject/Reroute are disabled (*"Needs internet"*). Back online, use the debug controls on Review to simulate a **409 conflict** (refreshes cleanly) or **Withdrawn by citizen** (disables all actions). Logout clears the cached officer Room tables.
8. **Deep Link:** Open `civiceye://review/CE-2026-5001` (or tap an officer notification) to navigate straight into the review screen (gated behind Login if logged out).
9. **Admin Categories & Departments:** Sign in as **Admin** (`admin@civiceye.in` / `Admin@123`) -> **Open All-Dept Queue** (sees all **15** complaints) and **Manage Categories & Departments** to add a category (duplicate names blocked), reassign a category's default department, or toggle active/inactive.

**Module 6 — Government Officer Dashboard (Charts & Worker Assignment)**
- **Charts Library:** `com.github.PhilJay:MPAndroidChart:v3.1.0` (via JitPack) rendered in Compose via `AndroidView` with readable text summaries and zero-data empty states.
- **API Endpoints (prefix `/api`):**
  - `GET /officer/dashboard/summary?period=&date_from=&date_to=`
  - `GET /officer/dashboard/trends?period=&date_from=&date_to=`
  - `GET /officer/dashboard/by-area?period=`
  - `GET /officer/dashboard/by-category?period=`
  - `GET /officer/dashboard/performance?period=`
  - `GET /officer/complaints?status=&priority=&overdue_only=&worker_id=&search=&sort=&page=&page_size=`
  - `GET /officer/complaints/{id}`
  - `GET /officer/workers?available_only=&search=`
  - `GET /officer/workers/{worker_id}`
  - `POST /officer/complaints/{id}/assign` — assigns worker with manual priority (`medium`/`high`/`critical`), future deadline, and optional instructions (`assigned -> work_assigned`)
  - `POST /officer/complaints/bulk-assign` — assigns up to 20 `assigned` complaints in one request
  - `PATCH /officer/assignments/{id}/reassign` — reassigns to a different department worker with mandatory reason
  - `PATCH /officer/assignments/{id}/deadline` — updates deadline (mandatory reason when extending)
  - `PATCH /officer/assignments/{id}/priority` — updates manual priority

### Module 6 Mock Dataset (`FakeDashboardRepository`)
- **30 complaints** (`CE-2026-6001`–`CE-2026-6030`) across 3 departments: **Roads & Bridges (`dept-roads`: 22)**, **Electrical & Streetlights (`dept-elec`: 4)**, and **Sanitation & Drainage (`dept-san`: 4)**.
  - **Waiting to assign (`assigned`):** 6 in Roads (`CE-2026-6001`–`6006`) for single & bulk assign testing.
  - **Overdue & Critical:** `CE-2026-6007` (overdue + critical), `CE-2026-6008` (overdue + critical), `CE-2026-6009` (overdue + worker issue note).
  - **Long area label check:** `CE-2026-6003`, `6018`, `6029` use `"Veerappanchatram Main Junction"`.
  - **Non-assignable states:** `CE-2026-6020` (`under_review`), `6021` (`submitted`), `6022` (`rejected`), `6014`–`6016` (`repaired`), `6017`–`6019` (`closed`).
- **6 field workers:** `u-worker-1` (Karthik Raja, 3 active, 1 overdue), `u-worker-2` (Saravanan M, **5 active tasks — triggers workload warning**), `u-worker-3` (Prakash V, 1 active), `u-worker-4` (Dinesh Kumar, **unavailable — triggers warning**), `u-worker-5` (Electrical), and `u-worker-6` (Sanitation). Worker phones are visible only to same-department officers and admins.
- **Notifications & Deep Links:** Worker receives `task_assigned`, `task_reassigned`, and `deadline_changed` (`civiceye://task/{taskId}`); citizen receives `status_changed` (*"Work assigned to field worker"*); officer receives `task_overdue` and `worker_issue` (`civiceye://dashboard/{complaintId}`).

## How to Test Module 6 Screens

1. **Officer Dashboard (Home tab as Officer — `officer@civiceye.in` / `Officer@123`):**
   - Switch period chips (**Today / 7 days / 30 days / Custom**).
   - Verify the 6 KPI cards (**Total**, **Waiting to Assign**, **In Progress**, **Waiting Verification**, **Overdue**, **Critical**) — tapping any card opens the All Complaints screen pre-filtered.
   - Check the **Needs Attention** list, **Trend Line Chart**, **By Category** bar chart, and **Top 5 Areas** bar chart.
2. **Department All Complaints & Bulk Assign:**
   - Search by code/area/worker, sort, and open the **Filters** sheet (Status, Priority, Overdue only, Worker).
   - Tap the multi-select icon, pick 2+ `assigned` complaints (e.g., `CE-2026-6002`, `6003`), and tap **Assign N to Worker** (capped at 20).
3. **Complaint Details, Deadline & Priority Dialogs:**
   - Open `CE-2026-6001` (`assigned`) -> tap **Assign Worker**. Citizen phone & email are hidden.
   - Open `CE-2026-6007` (`work_assigned`, overdue, critical) -> tap the **Call** icon (opens dialer), **Reassign**, **Deadline** (extending requires a reason >= 5 chars), or **Change Priority**.
   - Use **Debug: 409 Conflict** to test safe refresh or **Debug: Worker Issue** to trigger a `worker_issue` alert in the officer inbox.
4. **Assign / Reassign Worker:**
   - Change priority chip (**Medium** = +7 days, **High** = +3 days, **Critical** = +24h) and see the default deadline update automatically.
   - Select **Saravanan M** (5 active tasks) or **Dinesh Kumar** (unavailable) to verify the non-blocking warning banner.
5. **Workers List & Detail:**
   - Filter **Available only**, search by name, tap a worker to view raw completed/active/overdue counts and assigned tasks, and use the dialer **Call** button.
6. **Department Performance (Officer) & Comparison (Admin — `admin@civiceye.in` / `Admin@123`):**
   - Officer sees Roads & Bridges monthly bar chart + worker raw counts (no "good/bad" labels).
   - Admin taps **Department Comparison** on Admin Home to compare all 3 departments across all 30 complaints.
7. **Priority & Overdue Map Chips:**
   - Open the **Map** tab as Officer or Admin to filter with **Waiting to assign**, **Overdue**, and **Critical** quick chips and view priority-colored pins.
8. **Offline Mode & Deep Links:**
   - Load Dashboard once online, enable **Airplane Mode**, and confirm the read-only offline banner appears while assign/reassign/edit buttons disable with *"Needs internet"*. Logout clears cached dashboard tables.
   - Open `civiceye://dashboard/CE-2026-6009` (or tap a `worker_issue` notification) to jump directly to Complaint Details.

**Module 9 — AI Priority Prediction (App Side)**
Priority scoring runs on the FastAPI backend, NOT on the device. Every prediction is a **recommendation only** — human officers confirm or override priority, and critical complaints always require officer confirmation. Citizen personal details and area wealth are never used.
- **Priority Level Keys:** `low` (grey blue, 14d default), `medium` (amber, 7d), `high` (orange, 3d), `critical` (red, 24h) — always displayed with icon + text + color.
- **Factor Keys (8):** `severity`, `road_importance`, `repeated_complaints`, `people_affected`, `hazard_type`, `location_sensitivity`, `age_of_complaint`, `weather_risk` (placeholder).
- **API Endpoints (prefix `/api`):**
  - `GET /complaints/{id}/priority` — officers/admins receive full factors & score; citizens receive ONLY final level (no factors, score, method, or repair-time promise)
  - `POST /officer/complaints/{id}/priority/confirm`
  - `POST /officer/complaints/{id}/priority/override` — mandatory reason (`>= 10` chars), recorded in history
  - `GET /officer/complaints/priority-queue` — sorted by score desc; filters: `level`, `category`, `area`, `status`, `needs_officer_confirmation`, paginated
  - `GET /officer/priority/recommendations` — top 10 with short reason
  - `GET /admin/priority/config` & `PUT /admin/priority/config` — weights total 100, thresholds ordered, admin only
  - `GET /admin/priority/overrides` — read-only audit list + counts per officer & reason
- **Mock Dataset & Demo Mode (`FakePriorityRepository`):**
  - 20 seeded complaints across all 4 levels with all 8 factors (`weather_risk` placeholder), **3 historical overrides** (`CE-2026-6007`, `5002`, `6010`), **pending** prediction (`CE-2026-6006`, completes on 3rd poll), and **failed** prediction (`CE-2026-6021`, manual fallback).
  - Always labelled **`Demo mode`** and **`Rules-based`** so mock output is never mistaken for a trained ML model.
  - **Connecting Real Backend:** Set `USE_MOCK_API = false` and `BASE_URL` in `gradle.properties` / `BuildConfig`; `RemotePriorityRepository` + `PriorityApiService` automatically call all 7 `/api/...` endpoints with Retrofit + Room offline read-only cache.

## How to Test Module 9 Screens

1. **Officer Dashboard & Top 5 Recommendations (`officer@civiceye.in` / `Officer@123`):**
   - Check the **Critical (AI: N)** KPI card, **Open AI Priority Queue** button, and **Recommended to handle first** card (top 5 with level chip, score, and short reason).
2. **Priority Queue (`officer/priority-queue`):**
   - Verify rows are sorted by score descending with level chip, score bar, top reason, category, area, age, and status.
   - Toggle **Needs confirmation** and level chips (**Critical / High / Medium / Low**), open the **Filters** sheet (category, area, status), pull to refresh, and tap **Load more**.
3. **Officer Complaint Review & Officer Complaint Details:**
   - Open `CE-2026-6007` (Critical, overridden) or `CE-2026-6001` (Critical, needs confirmation) to inspect **AI Priority Prediction**, **`Demo mode`** / **`Rules-based`** badges, score bar, expandable **Why this priority?** factor breakdown, and **Priority history**.
   - Tap **Confirm** (enabled even for confirmed critical until reviewed) or **Override** (reason `< 10` chars is blocked; includes a confirmation step).
   - Tap **Demo: Recalculate** on an overridden complaint to confirm your override is kept and only a **Suggested update** banner appears; tap on a non-overridden complaint to trigger a `PRIORITY_RAISED` alert in the inbox.
   - Tap **Demo: Test 409 conflict** then Confirm/Override to verify safe refresh.
   - Open `CE-2026-6006` (pending -> polls every 3 s and completes on 3rd fetch) and `CE-2026-6021` (failed -> *"Priority unavailable, set it manually"*).
4. **Assign Worker Preselection:**
   - Open `CE-2026-6001` -> **Assign Worker** to verify priority preselects from the AI prediction and updates the default editable deadline (`Critical` = +24h, `High` = +3d, `Medium` = +7d, `Low` = +14d).
5. **Citizen View (`citizen@civiceye.in` / `Citizen@123`):**
   - Open **Complaint Details** or **Track Complaint** (`CE-2026-3001`..`3010`) — verify ONLY the final label chip (e.g. **"High priority"**) appears with NO factors, NO score, and NO repair-time promise.
6. **Map Quick Chip:**
   - Open the **Map** tab as Officer/Admin and tap **Critical only** to filter critical pins.
7. **Admin Priority Settings (`admin@civiceye.in` / `Admin@123`):**
   - From Admin Home tap **Priority Settings**. Review the Fairness & Privacy Policy note, adjust factor weights (Save stays disabled until total = **100 / 100**), adjust thresholds, test **Reset**, and review the read-only **Override Audit Log** with counts per officer and reason.
8. **Offline Mode & Logout:**
   - Load the Priority Queue online, enable Airplane Mode, and confirm the cached read-only banner appears and Confirm/Override show *"Needs internet"*. Logout clears cached Room priority tables.

**Module 10 — Duplicate Complaint Detection (App Side)**
Duplicate detection runs on the FastAPI backend, NOT on the phone. Suggestions never claim certainty ("100%"):
- **Confidence Levels:** `low` ("Possible duplicate", grey blue), `medium` ("Likely duplicate", amber), `high` ("Very likely duplicate", orange) — always icon + text + color.
- **Detection Methods:** `gps_rules` ("Rules-based"), `gps_plus_image` ("GPS + Image").
- **Candidate Statuses:** `suggested`, `confirmed`, `rejected`, `auto_linked_pending` ("Action needed").
- **Link History Actions:** `linked`, `unlinked`, `rejected_suggestion`, `support_added`.
- **API Endpoints (prefix `/api`):**
  - `POST /complaints/check-duplicates` — multipart (`category_id`, `latitude`, `longitude`, optional `image`); up to 3 public matches with NO personal details; 10s timeout -> skip gracefully
  - `POST /complaints/{main_id}/support` — note, 0–3 photos, lat/lng; 1 support per citizen per complaint; feeds Module 9 priority recalculation
  - `GET /complaints/{id}/duplicates` — citizen sees ONLY main complaint link & supporter count; officer sees candidates, group, and link history
  - `GET /officer/duplicates` — queue sorted by score desc; filters: `confidence_level`, `category`, `area`, `status`, paginated
  - `POST /officer/duplicates/{candidate_id}/confirm`
  - `POST /officer/duplicates/{candidate_id}/reject` — optional reason
  - `POST /officer/complaints/{id}/unlink` — mandatory reason (`>= 5` chars)
  - `POST /officer/duplicates/{candidate_id}/choose-main`
  - `GET /officer/duplicate-groups/{main_id}`
  - `GET /admin/duplicates/config` & `PUT /admin/duplicates/config` — radius 10–200 m (default 50 m), window 1–90 days (default 30 d), ordered thresholds, image weight 0–60% (default 30%), admin only
- **Mock Dataset (`FakeDuplicateRepository`):**
  - 4 groups (including `CE-2026-6007` with **12 citizens affected**, flattened chain `CE-2026-6025 -> CE-2026-6020 -> CE-2026-6001`, **"Action needed"** withdrawn main `CE-2026-6009`, and drainage cluster `CE-2026-6005`).
  - **6 suggested candidates** (`low`, `medium`, `high`), **1 action-needed item**, and **3 rejected suggestions**, all marked **`Demo mode`**.
  - **Notifications:** `duplicate_suggested`, `report_linked`, `supporters_milestone` (5, 10, 25, 50).
  - **Connecting Real Backend:** Set `USE_MOCK_API = false` and `BASE_URL` in `gradle.properties` / `BuildConfig`; `RemoteDuplicateRepository` + `DuplicateApiService` handle all endpoints with Room offline read-only cache.

## How to Test Module 10 Screens

1. **Pre-Submit Check (`citizen@civiceye.in` / `Citizen@123`):**
   - Start **Report an Issue** near Erode Bus Stand (`11.3410, 77.7172`) with category **Pothole**.
   - On Step 4 (Review), inspect the **"Similar issue already reported"** card (up to 3 public matches, no personal details). Tap **This is the same issue** to open Add Support, or **This is a different issue** to continue submitting.
2. **Add Support & Supported Tag:**
   - Submit an optional note and up to 3 photos. Confirm the success card offers **Track CE-xxxx** and the complaint shows a **Supported** tag in **My Complaints**.
   - Trying to support the same complaint twice is blocked (1 support per citizen per complaint).
3. **Citizen Complaint Details:**
   - Open a linked complaint (`CE-2026-6012`) to verify the citizen-safe **"Linked to CE-2026-6007"** banner + supporter count (no officer candidates or other citizens' details).
4. **Officer Dashboard & Duplicate Review Queue (`officer@civiceye.in` / `Officer@123`):**
   - Check **Duplicates to Review** (with urgent count) and **Total Linked Reports** KPI cards on the Dashboard.
   - Open the queue to filter by status (**Needs Review / Confirmed / Rejected / All**) and confidence (**Possible / Likely / Very likely**).
5. **Side-by-Side Compare:**
   - Tap any pair to open the two-column compare view with embedded **osmdroid** two-pin distance map and photo zoom dialog.
   - Test **Confirm Duplicate**, **Keep A main / Keep B main** (including resolving the **"Action needed"** withdrawn main group), and **Not a Duplicate** (optional reason).
6. **Officer Complaint Details & Assign Worker Guard:**
   - Open `CE-2026-6007` to inspect **Duplicates**, group members, **12 citizens affected**, **Link History**, and **Unlink** (requires reason `>= 5` chars).
   - Open **Assign Worker** for a linked non-main report to confirm assignment is blocked with a button to open the main complaint instead.
7. **Map Grouping:**
   - Open the **Map** tab — linked duplicate complaints collapse into a single pin labelled `(xN)` and the preview sheet lists linked IDs and total citizens affected.
8. **Admin Duplicate Settings (`admin@civiceye.in` / `Admin@123`):**
   - From Admin Home tap **Duplicate Settings**. Adjust search radius (10–200 m), time window (1–90 days), thresholds, and image weight (0–60%); test **Reset** and view confirmed vs rejected counts.

**Module 11 — Repair Verification System (App Side)**
Before/after image comparison runs on the FastAPI backend, NOT on the phone. **AI verdicts are opinions only and NEVER change complaint status.**
- **Status Flow:** `repaired` -> `closed` (officer verified) OR `rework_needed` -> `in_progress` -> `repaired` again. After closing, citizens can confirm or dispute (`not_fixed` creates a Module 8 reopen request -> `reopened`).
- **Verdicts:** `appears_resolved` ("Appears resolved", green), `inconclusive` ("Inconclusive", amber), `problem_still_visible` ("Problem still visible", red) — always icon + text + color, never "100%" or "Fixed".
- **Quality Flags:** `blurry`, `too_dark`, `wrong_angle`, `different_scene`, `no_gps`, `gps_far` — poor quality automatically downgrades displayed verdict to **Inconclusive**.
- **Checklist Keys (5):** `problem_fixed`, `surface_restored`, `area_cleaned`, `same_location`, `photos_clear`.
- **API Endpoints (prefix `/api`):**
  - `GET /officer/verifications` (filters: category, area, worker, AI verdict, overdue, date range, sort, pagination)
  - `GET /officer/verifications/{complaint_id}`
  - `POST /officer/verifications/{complaint_id}/verify` (checklist, remarks, site inspection flag, `officer_checked_photos`)
  - `POST /officer/verifications/{complaint_id}/rework` (multipart: mandatory reason >= 10 chars, optional photo)
  - `POST /officer/verifications/{complaint_id}/ai-rerun`
  - `GET /complaints/{id}/repair` (privacy-safe citizen view: NO worker PII, NO AI verdict/factors)
  - `POST /complaints/{id}/confirm-repair` (`confirmed` / `not_fixed`, optional note & 0–3 photos; offline queued via WorkManager `"Pending sync"`)
  - `GET /admin/verification/config` & `PUT /admin/verification/config` (radius 20–300 m, window 1–60 d, min AI confidence 0.3–0.9; admin only)
- **Mock Dataset (`FakeVerificationRepository`):**
  - **12 complaints waiting for verification** covering: clear repair, problem still visible (with residual bounding box), inconclusive, blurry, too dark, different scene, GPS far (`240 m`), missing GPS, pending AI (completes on 3rd fetch), failed AI, citizen-disputed/reopened, and overdue (`36 h`).
  - **2 reworked tasks**, **3 citizen confirmations**, and **1 citizen dispute**. All mock AI outputs carry `demo_mode = true`.
  - **Notifications:** `verification_waiting`, `repair_disputed`, `rework_needed`, `task_verified`, `repair_confirm_request`, `confirm_reminder`.
  - **Connecting Real Backend:** Set `USE_MOCK_API = false` and `BASE_URL` in `gradle.properties` / `BuildConfig`; `RemoteVerificationRepository` + `VerificationApiService` handle all endpoints with Room offline read-only cache and `ConfirmRepairSyncWorker`.

## How to Test Module 11 Screens

1. **Officer Dashboard & Verification Queue (`officer@civiceye.in` / `Officer@123`):**
   - Check the **Waiting for Verification** and **Reopened after close** KPI cards on the Dashboard.
   - Tap to open `officer/verifications` and filter by **Overdue >24h**, **Appears resolved**, **Inconclusive**, **Problem still visible**, or **Sort: Flagged first**.
2. **Repair Verification Inspection (`officer/verifications/{id}`):**
   - Open `CE-2026-8101` (`appears_resolved`) or `CE-2026-8102` (`problem_still_visible`) and drag the one-finger **Before / After** slider (also toggle **Side-by-side** and tap photos to zoom).
   - Check the embedded **osmdroid** site-vs-completion map (`CE-2026-8107` shows 240 m apart; `CE-2026-8108` shows GPS missing).
   - Open `CE-2026-8109` to watch pending AI finish on the 3rd fetch, or `CE-2026-8110` for failed AI fallback + **Re-run AI check**.
   - Check the 5-item checklist, **Mark for site inspection** switch, and tap **Verify & Close** (`problem_still_visible` / `gps_far` require ticking **"I have checked the photos myself"**).
3. **Send Back for Rework (`officer/verifications/{id}/rework`):**
   - Tap **Send Back**, test validation (`< 10` chars blocked), optionally attach a reference photo, check the **Worker preview** card, and submit.
4. **Citizen Repair View & Confirm / Dispute (`citizen@civiceye.in` / `Citizen@123`):**
   - Open a complaint (`CE-2026-8301` or a freshly verified complaint) -> inspect **Repair Update** (no worker PII, no AI verdict).
   - Tap **Is the problem fixed?** -> choose **Yes, fixed** or **No, still a problem** (requires note >= 10 chars, 0–3 optional photos). Submitting **No** creates a Module 8 reopen request and notifies the officer.
   - Try submitting offline to verify the **"Pending sync"** tag and automatic WorkManager sync when online.
5. **Worker History Outcome Pills (`worker@civiceye.in` / `Worker@123`):**
   - Open **Work History** to verify plain **"Verified"** / **"Rework"** pills appear with NO AI ratings.
6. **Admin Verification Settings (`admin@civiceye.in` / `Admin@123`):**
   - From Admin Home tap **Verification Settings**. Check read-only Verified/Rework & AI agreement stats, test bounds (radius 20–300 m, window 1–60 d, confidence 0.3–0.9), **Reset Defaults**, and **Save Settings**.


**Module 12 — Admin, Analytics & Reports (`admin` role only)**
All analytics and PDF/Excel report generation run on the FastAPI backend, NOT on the phone. Reports exclude citizen emails and phone numbers, and worker tables use plain counts without rankings or good/bad labels.
- **Endpoints (prefix `/api/admin`):**
  - `GET /users`, `GET /users/{id}`, `POST /users`, `PUT /users/{id}`, `PATCH /users/{id}/status`, `POST /users/{id}/reset-password`
  - `GET /departments`, `POST /departments`, `PUT /departments/{id}`, `PATCH /departments/{id}/status`
  - `GET /permissions`, `GET /roles/{role}/permissions`, `PUT /roles/{role}/permissions`
  - `GET /audit-log` (immutable, read-only)
  - `GET /analytics/summary`, `/trend`, `/by-area`, `/by-department`, `/by-category`, `/resolution-time`, `/ai-performance`
  - `POST /reports`, `GET /reports`, `GET /reports/{id}`, `GET /reports/{id}/download`, `DELETE /reports/{id}`
  - `GET /settings`, `PUT /settings`
- **Mock Dataset (`FakeAdminRepository`, labelled `"Demo data"`):**
  - **25 users** (2 admins, 5 officers, 8 workers, 10 citizens; some inactive).
  - **5 departments** (`Parks & Gardens` has 0 open complaints for safe deactivation testing).
  - **12 months** of analytics numbers + AI stats labelled `"Based on officer decisions"`.
  - **40 immutable audit log rows** (every admin mutation appends a new row; temporary passwords are never stored).
  - **5 report requests** covering every status (`queued`, `generating`, `ready` PDF, `ready` XLSX, `failed`).
  - **Sample Download Test:** Bundled `app/src/main/assets/sample_report.pdf` and `sample_report.xlsx` are copied into private `filesDir/reports/` when downloading mock reports, opened via `FileProvider` + external viewer intent (with fallback message + Share option when no viewer app is installed), and wiped on report delete or logout.
- **Notifications (Module 8):** `report_ready`, `report_failed`, `system_alert` (deep linked to `admin/reports` / `civiceye://reports`).
- **Connecting Real Backend:** Set `USE_MOCK_API = false` and `API_BASE_URL` in `app/build.gradle.kts`; `RemoteAdminRepository` + `AdminApiService` call all `/api/admin/*` endpoints with streaming downloads and Room read-only offline caching.

## How to Test Module 12 Screens

Sign in as **Admin** (`admin@civiceye.in` / `Admin@123`):

1. **Admin Dashboard (`home/admin`):** Switch period chips (`Today`, `7 days`, `30 days`, `12 months`), review KPIs, trend chart, department comparison, top 5 areas, `"Demo data"` badge, and shortcuts to all tools (Categories links to Module 5).
2. **User Management (`admin/users`):** Search/filter by role & active status, tap **+** to add an Officer/Worker, deactivate another account (mandatory reason; self and last active admin blocked), and trigger **Reset Password** to inspect the one-time copyable temporary password.
3. **Departments (`admin/departments`):** Add/edit departments, try deactivating **Roads & Bridges** (blocked due to open complaints), then deactivate **Parks & Gardens** (0 open complaints, succeeds).
4. **Roles & Permissions (`admin/permissions`):** Select **Admin** to confirm `Manage users` and `Edit system settings` stay locked ON; select **Officer** and toggle a permission OFF to confirm the removal warning dialog.
5. **Analytics (`admin/analytics`):** Switch across all 6 tabs (**Overview**, **Areas** with **Map** link, **Departments**, **Categories**, **Time** with resolution-time definition, **AI** with `"Based on officer decisions"`).
6. **Reports (`admin/reports`):** Tap **+** to request a PDF or Excel report (try Custom with end date < start date to verify validation). Poll status changes, tap **Download** on a `ready` report (uses bundled sample PDF/XLSX), tap **Open** (shows fallback + Share option if no viewer app is installed), and tap **Share** (shows external-sharing privacy warning dialog). Delete removes the local file.
7. **Audit Log (`admin/audit-log`):** Search by actor name, filter by entity, and tap any row to inspect previous vs. new values (no edit or delete buttons).
8. **System Settings (`admin/settings`):** Edit complaint windows/overdue limits/report expiry, test **Reset Defaults** and **Save**, and use the linked rows to open **AI Priority Settings** (Module 9), **Duplicate Settings** (Module 10), and **Verification Settings** (Module 11).
9. **Access Guard & Logout:** Sign in as Citizen/Officer/Worker to confirm Admin routes show Access Denied. Logging out as Admin wipes cached Room admin tables and all downloaded report files from `filesDir/reports/`.

## Running Unit Tests

```bash
./gradlew :app:testDebugUnitTest
```

Includes `ComplaintValidatorsTest`, `Module3AiTests`, `MapModuleTests`, `Module5OfficerTests`, `Module6DashboardTests`, `Module7WorkerTests`, `TrackingModuleTests`, `Module9PriorityTests`, `Module10DuplicateTests`, `Module11VerificationTests`, `Module12AdminTests` (seeded counts, self/last-admin deactivation block, locked admin permissions, department deactivation guard, report date validation & polling timeout, immutable audit logging without storing passwords, non-admin `UNAUTHORIZED` blocking, Room offline cache + logout file cleanup, 409 conflict simulation), and integration tests for Modules 1, 2, 4 & 8.
