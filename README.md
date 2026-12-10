# Fiskentra - Google Maps and boat navigation

## Android 0.29.2 (versionCode 47)

On the map, choose **+ → Add danger zone** and trace the boundary with one finger. Lifting your finger closes the outline. Review the shaded area, choose **Redraw** to try again or **Done** to name and save it. To mark a single location, choose **Add danger point** and tap the map. Hazards are stored on the device.

Android alerts at 100 m from a point or the nearest edge of a drawn zone. The alert rearms at 130 m. Its rhythm is three 110 ms pulses with 75 ms gaps, followed by a 420 ms pause and one 170 ms pulse. Screen-off monitoring uses the Android location service and requires precise location and notifications.

Build the APK with `scripts/Build-Android.ps1`. On a Samsung Galaxy A33, a continuous curved gesture produced a shaded zone that could be redrawn, named and reopened after an app restart with the same boundary. The phone rejected a self-crossing trace and resumed normal map panning after saving. A separate test on a locked Samsung running 0.29.1 used simulated GPS positions. At 101 m the test recorded silence, and at 99 m Android recorded the full pattern for both the point and the zone, approaching the middle of a polygon side.

## Android 0.28.3 (versionCode 44)

The 7 November 2026 candidate adds private versioned backups of original photo bytes, point details, recorded routes and their links. Use **Saved → SYNC → BACK UP PHOTOS & TRIPS**; on the destination phone, sign into the same account and choose **RESTORE A FULL BACKUP**. Unfinished tracks restore as saved routes without starting recording. Explicit consent enables subsequent backups while Fiskentra is running. See [0.28.3 behavior and verification](RELEASE_NOTES_0.28.3.md).

Current APK: `artifacts/Fiskentra-0.28.3-full-backup-debug.apk`. Debug assembly and debug/release Lint pass with **0 errors / 0 warnings**; the final core run passes **28/28 suites**. Focused checks pass: ledger 84, byte reconstruction 52, isolated fresh-local restore 77, transport 543, SQL 61 and 10 smoke-fixture cases. **Real full upload → history → restore and live 32/32 role checks with ROLLBACK pass.** The missing-bucket failure stopped completion; after correction, the same pending copy resumed across process relaunch and APK update. All **26/26 private files matched immediately after upgrade**. Final backup jobs: 0; restore complete: 1; point ledger and legacy queue unchanged; FATAL: 0. Anonymous manifest/public/private object routes are denied. Account and backup state persist after actual relaunch. Physical clean-install/second-phone photo/route recovery is not claimed: the real phone contains three points and no photos/archived trips; original photo/route/link recovery is verified in isolated fresh-local fixtures.

Local edits and other-account records are protected; failed copies do not silently omit missing files or replace local data. Completed versions remain in history after local deletion. There is no backup-deletion UI or automatic retention/garbage collection. Size and quota limits, background-process limits and remaining field acceptance are recorded in the release notes. The separate points-only sync and wind below the compass from [0.28.2](RELEASE_NOTES_0.28.2.md) remain available; the legacy anonymous queue is not sent.

Run `scripts/Build-Android.ps1` for debug assembly plus debug/release Lint, and `scripts/Test-AndroidCore.ps1` for standalone checks. Both resolve the local `.tools` installation or configured JDK/SDK environment variables. The candidate uses compile/target SDK 37 and minimum SDK 26. The sections below describe the 0.28 baseline and earlier history; their earlier installation and server claims do not validate 0.28.3.

Product decisions and the closed-beta scope are recorded in [Free and Premium](PRODUCT_TIERS.md) and the [0.28 to closed beta plan](BETA_ROADMAP.md), dated 30 October 2026. The beta is free; a paid Premium launch has separate requirements. These documents do not mark the planned features or field acceptance as completed.

Map layers now include wind at a selected/current location, EMODnet marine depths and contours, OpenSeaMap sea marks, a local catch heatmap and completed trip overlays. Layer choices, opacity, catch species and selected trips persist. See [RELEASE_NOTES_0.28.md](RELEASE_NOTES_0.28.md) for behavior, verification and coverage limits. APK: `artifacts/Fiskentra-0.28-map-layers-debug.apk` (versionCode 41).

Compact Google map with top search, continuous compass, measured GPS speed (`km/h` / `mil/h`), settings-only unit selection and approximate boat arrival within 50 m. See [RELEASE_NOTES_0.27.md](RELEASE_NOTES_0.27.md) for the changes, validation and field-test limits.

The active Android app is the Android project in this repository. The field map uses Google Maps SDK for Android; Walk and Driving are disabled. Boat guidance uses the existing direct bearing/distance and recorded-track backtracking. It does not calculate a verified navigable waterway or check depth, shoreline or hazards. Google Maps is the base map, not a marine routing service.

`MainActivity` opens `BoatMapPanel`, with Google overlays drawn by `GoogleMapFeatureRenderer`. The earlier `FieldMapPanel`, MapLibre renderer, road routing and voice guidance were removed in 0.30.5; older notes such as ADDRESS_NAVIGATION.md describe that removed flow.

Before running, configure `GOOGLE_MAPS_API_KEY` as described under [Google Maps setup](#google-maps-setup). Local GPS capture, saved points, Flic actions and trip storage remain local-first. Google base-map tiles require connectivity; explicit offline area downloads are unavailable for Google Maps. Old provider packs are not Google offline maps.

The version sections below preserve development history and their APKs describe the behavior before this migration.

# Fiskentra v0.25 - field map update

Version **0.25** (versionCode **37**) keeps the app interface, dates and map SDK controls in English. The test phone uses 100% system font size; the app continues to respect Android font accessibility settings.

This update adds point/catch sheets, shared map filters, camera follow modes, GPS quality states, offline-area management, recorded-track backtracking, place search and native map rendering. Driving/Walking routes, turn instructions, ETA, the Fiskentra logo and weather swipes are retained. Local data migration, capture deduplication and queued deletion protect existing records.

See [v0.25 changes and validation](RELEASE_NOTES_0.25.md), [implementation](MAP_BETA_IMPLEMENTATION.md), [recheck](MAP_RECHECK.md) and [acceptance limits](MAP_BETA_ACCEPTANCE.md). Configure map/search credentials in ignored `local.properties` using `local.properties.example`; real keys and device backups are not shipped in Git. Local APK: `artifacts/Fiskentra-0.25-debug.apk`.

The following version sections preserve development history.

# Fiskentra v0.24-navigation-design

Navigation now follows the September 14 reference: large turn arrow, distance/action/street hierarchy, compact Walking/Driving/Steps/voice row, and time/distance/ETA summary. See [MAP_V024.md](MAP_V024.md) and [design-qa.md](design-qa.md). APK: `build/distributions/Fiskentra-v0.24-navigation-design.apk`.

# Fiskentra v0.23.1-track-hold

Built on v0.23-road-navigation, retaining road routes, turn instructions and the map redesign. Flic 2 hold now starts track recording when idle, pauses it when recording, and resumes the same track when paused. Pause preserves saved points and creates a segment break when recording resumes. Physical hold uses the foreground service; screen controls use the same TrackStore action. See [TRACK_HOLD.md](TRACK_HOLD.md).

# Fiskentra v0.23-road-navigation

Driving and Walking now build road/path routes with turn instructions, a Steps list, remaining distance, travel time and ETA. The last route is saved locally; new routes and recalculation require internet. ETA excludes live traffic. See [MAP_V023.md](MAP_V023.md) for service configuration, validation and limitations. APK: `build/distributions/Fiskentra-v0.23-road-navigation.apk`.

The map header now uses the same Fiskentra symbol + wordmark asset, size and color as Forecast. Tapping it opens Forecast. APK: `build/distributions/Fiskentra-v0.22.2-map-logo.apk`.

Weather is accessible from the cloud/sun button in the map header. Swipe either way across the header or from a map edge to switch to Forecast; swipe horizontally on Forecast to return. Map-body dragging and multi-touch remain map gestures. APK: `build/distributions/Fiskentra-v0.22.1-weather-swipe.apk`.

Current map development builds on v0.20 and v0.21. See [MAP_V022.md](MAP_V022.md) for the reference-based map redesign, device validation and limitations; [MAP_V021.md](MAP_V021.md) covers the underlying map features. The following sections retain the v0.20 project history.

# Fiskentra Android Prototype

Native Android MVP/prototype for Fiskentra — an outdoor companion for fishing, hunting, hiking, tourism and general adventures.

## Project stage

- Current version: `v0.25` field map update (versionCode 37).
- Platform order: Android launch first; iPhone follows later. Watch OS / Wear OS UI is removed from the current scope.
- Hardware decision: Fiskentra will use the **Flic 2 Single Pack**. BlueUP SafeX Lite is no longer planned.
- Current target: validate the improved field map and navigation for a closed beta. GPX export remains available. See `MAP_BETA_ACCEPTANCE.md` and `RELEASE_NOTES_0.25.md` for verification and remaining field tests.
- Current local APK: `artifacts/Fiskentra-0.25-debug.apk`.
- Launch readiness: not ready for public users.

## What works in this prototype

- Native Android app, minimum Android 8.0 (API 26).
- GPS permission + live location acquisition using Android `LocationManager` (no Google dependency).
- Save a current outdoor "Moment" with latitude/longitude/time to local device storage.
- Start/stop a local-first trip track; the foreground service keeps recording with Fiskentra backgrounded or the screen locked, and the route renders on the field map.
- Export a current or completed trip as GPX 1.1, including its ordered route and saved event waypoints, without internet or broad storage permission.
- Saved points list with delete confirmation that removes cloud-synced points from Supabase before removing them locally.
- Clear delete status in the Saved screen: deleting from cloud, deleted from cloud, or cloud delete failed.
- Per-point cloud sync status in the Saved screen: saved locally, syncing, synced, deleting, or sync/delete pending.
- Edit the name, marker type and general note of a saved point. Type and note are cloud-queued against the same point ID; custom names are explicitly device-only in v0.17.
- Saved screen backfill action to re-sync older local points and mark them as cloud synced.
- A process-wide sequential sync queue shared by the app and Flic service, preventing duplicate concurrent uploads.
- Automatic retry when Android validates internet access again, including while the foreground Flic service is active.
- Saved point map action: tap a saved point or `OPEN MAP` to center and highlight it on Google Maps.
- Normal Map prioritizes the selected point, then live GPS, then the newest saved point; it avoids opening between unrelated distant saved locations.
- Selectable Normal, Satellite, Terrain and Hybrid Google Maps layers powered by Maps SDK for Android; older saved layer preferences migrate to their Google equivalents.
- The selected layer persists across app restarts, while Fiskentra overlays keep current position, track, saved points and selected point visible on every layer.
- Explicit offline-area download is unavailable for Google Maps. Saved points, recorded tracks and GPS capture still work without internet.
- Map loading and configuration status is shown without exposing API keys.
- Optional Supabase email/password registration and sign-in; local Flic, GPS, map and journal features remain available without an account.
- Full-page Sign Up and Sign In forms with confirmation-email resend, password visibility, safe inline validation and password recovery.
- Email confirmation and password-reset links can return directly to Fiskentra through the private Android callback `com.fiskentra.app://auth/callback`.
- Access and refresh tokens are encrypted on-device with an Android Keystore AES-GCM key; passwords are never stored.
- `public.profiles` uses owner-only authenticated RLS policies and is inaccessible to unauthenticated clients.
- Profile now opens a device-local Settings screen in both local and signed-in modes.
- Metric/Imperial display and catch-entry units can be changed without changing canonical local or Supabase values.
- Explore start page, map layer, target fish and delete confirmation persist across restarts.
- Settings reports saved and pending-sync counts and can start the existing safe retry queue.
- New installs open a four-step quick start before Android permission prompts, explaining local-first capture, field permissions, Flic 2 actions and optional accounts.
- Existing installations skip onboarding automatically, while `Profile → Settings → View Quick Start` can reopen it at any time.
- Settings opens a Closed Beta Center with live checks for permissions, Flic pairing, screen-off service, cloud reachability and pending sync.
- Testers can share an explicit privacy-safe support report containing app/device state and counts but never coordinates, notes, catches, email, credentials, tokens, API keys or install ID.
- The beta build has no analytics or automatic diagnostic upload; Android's share sheet opens only after the tester taps Share Beta Report.
- Type-colored map markers and legend, so `Catch`, `Waypoint`, `Tackle change` and other saved point types are visually different on the map.
- Official `flic2lib-android` 2.0.1 pairing, persisted SDK pairing and foreground reconnect flow.
- Real Flic 2 single-press, double-press and hold callbacks routed to the existing button/GPS action mapping.
- Protection against stale queued Flic events older than 15 seconds after reconnect.
- Collision-aware map markers that reserve the live GPS position, spread overlapping Flic-created points around it and keep both layers visible.
- Device UI with real pairing and single/double/hold test status driven only by physical button callbacks; test-mode presses do not create saved points.
- Foreground service with a persistent notification that keeps one Flic connection and GPS updates active while the screen is off.
- Background capture that requires a GPS fix no older than 30 seconds, waits up to 20 seconds for a new fix and saves locally before cloud sync.
- Local fishing-day sessions that can be started and finished from Home or the new Log tab.
- Monthly fishing calendar with marked journal dates, multiple sessions per day and persistent history.
- Automatic fishing-day summaries for duration, catches, waypoints, tackle changes and all saved events.
- Journal event rows that open the saved GPS position directly on the field map.
- Open-Meteo current conditions captured for new saved points, including temperature, apparent temperature, humidity, precipitation, pressure and wind.
- Weather conditions stored locally for fishing-day and trip-track start/finish, with a 15-minute nearby-location cache that avoids repeated network calls.
- Saved-point weather can be added or refreshed later; a weather failure never blocks local point capture or Flic actions.
- Map and Weather are adjacent Explore pages: use the visible tabs or swipe left from the map's right edge and swipe right from Weather.
- Weather includes the current conditions and a cached seven-day Open-Meteo forecast.
- The weather page’s fish button opens an alphabetical dropdown of 29 English fish names with thumbnails. Selecting one closes the list, updates the forecast guide, and saves the selection for the next launch. Twenty guides use local sunrise or sunset to plan a fishing session. Nine give advice about habitat, season or tidal conditions. For example, the European flounder guide points to high water in tidal estuaries and asks the angler to check a local tide table. Each guide links to its source under Data Source.
- Fishing-calendar cells show the saved weather icon and temperature when a journal session captured conditions for that day.
- Catch points can store fish species, length, weight, lure/bait, notes and released/kept status.
- Catch details are local-first, survive restarts and update the existing Supabase point instead of creating a duplicate row.
- An optional catch photo is copied into Fiskentra's private on-device storage; it can be changed or removed without requesting broad photo-library permission.
- Dark outdoor-first prototype visual system.
- Official Fiskentra compass/pin branding supplied for the prototype, including the launcher icon.

## Important Flic integration note

The selected hardware is the [Flic 2 Single Pack](https://flic.io/shop/flic-2-single-pack), replacing the previously planned BlueUP SafeX Lite. The old generic `FiskentraBleManager` source is retained only as a dormant BLE diagnostic utility. The app UI no longer uses it, and raw GATT notifications cannot create saved points.

Fiskentra will use the official [`flic2lib-android`](https://github.com/50ButtonsEach/flic2lib-android) SDK. It owns Flic 2 scanning, pairing, reconnect behavior and button callbacks.

Verified hardware details relevant to the prototype:

- Triggers: push, double push and hold.
- Connection: Bluetooth 5 LE with direct Android support; no Flic Hub is required for phone use.
- Battery: replaceable CR2032, advertised for up to three years.
- Range: advertised up to 50 m indoors.
- Protection: IP44 splashproof, not waterproof or suitable for submersion.

The Fiskentra action mapping is:

| Flic action | Saved point type |
|---|---|
| Single press | `Waypoint` |
| Double press | `Catch` |
| Hold | `Tackle change` |

The `v0.5` implementation state is:

1. Complete: add `flic2lib-android` 2.0.1 and replace the UI's generic scan/connect flow with Flic 2 SDK pairing.
2. Complete: route click, double-click and hold callbacks through the existing action mapping.
3. Complete: ignore queued events older than 15 seconds so an old press cannot save a new GPS point after reconnection.
4. Ready for hardware: validate local save, GPS, Supabase sync and reconnect behavior on a physical Android phone.
5. Ready for field test: test the button inside a splash-resistant case or wristband; the button itself is only IP44.

The Flic Android app may remain installed, but Fiskentra creates and stores its own official SDK pairing.

### Background and locked-phone test

1. Install and open Fiskentra v0.6.1.
2. Allow Location, Nearby devices and Notifications.
3. Confirm the persistent **Fiskentra field button active** notification appears.
4. Wait until Flic 2 reports ready, lock the phone and test single press, double press and hold.
5. Unlock the phone and confirm exactly one new `Catch`, `Waypoint` and `Tackle change` point.
6. Turn off internet and repeat; the points must appear locally. After connectivity returns, open Saved and tap **Sync local points**.

Open Fiskentra once after every phone reboot so Android can start the location foreground service from a visible activity. Force-stopping the app disables the service until Fiskentra is opened again.

### v0.6.2 Flic and offline regression test

1. Install v0.6.2 over the current Fiskentra installation and open it once.
2. Confirm **Flic 2 ready** and **BACKGROUND CAPTURE ACTIVE** on Device.
3. Test single press, double press and hold with internet available.
4. Disable Wi-Fi and mobile data while leaving Bluetooth and Location enabled.
5. Repeat all three Flic actions. Fiskentra now acknowledges the press before checking GPS.
6. Open Saved and verify all three points are present with **Saved locally · offline**.
7. Restore internet, tap **Sync local points** and verify they become **Synced to cloud**.

If Android cannot start the foreground service, v0.6.1 restores foreground Activity capture instead of discarding Flic actions. For background capture, Fiskentra prefers a GPS fix newer than 30 seconds, can immediately use a recent fix up to five minutes old when necessary, and uses a cached fix up to 30 minutes old after waiting for GPS. Cached-location saves are clearly identified in the point note and service status.

v0.6.2 additionally prevents an offline point from remaining indefinitely in `Syncing to Supabase`. Fiskentra checks connectivity before and immediately after scheduling an upload. If Android briefly reports a disconnected network as available, Saved automatically changes a sync attempt older than 20 seconds to `sync interrupted · retry when online`.

### Fishing day log and calendar test

This v0.7 flow was physically validated by the user on 2026-08-30.

1. Install and open Fiskentra v0.7 without uninstalling the previous build.
2. Open **Log** and tap **START FISHING DAY**.
3. Create a Catch, Waypoint and Tackle change using Flic 2 or the Device test buttons.
4. Return to **Log** and verify the counters, duration and event rows.
5. Tap an event to verify that its exact point opens on the map.
6. Tap **FINISH FISHING DAY** and confirm the date remains marked in the calendar.
7. Close and reopen Fiskentra and confirm the completed journal is still available.

Fishing-day sessions are local-first. An event is included when its saved timestamp falls between the session start and finish times, so screen-off Flic events appear after the app is reopened.

### Pair and test your Flic 2

1. First verify the button works in the Flic Android app and update its firmware if the app offers an update.
2. Install and open Fiskentra v0.10, then allow Location, Nearby devices and Notifications.
3. Open **Device** and tap **PAIR FLIC 2**.
4. Hold the Flic 2 for 6 seconds until it glows. Keep it close to the phone and accept Android's **Pair & connect** dialog.
5. Wait for **Flic 2 ready**, then test single press, double press and hold with a live GPS fix.

If pairing says the button is busy with another device, temporarily disconnect it from that other phone/device and retry. Do not factory-reset it unless normal pairing repeatedly fails.

## Open and run

1. Install current stable Android Studio and Android SDK 35.
2. Open this folder as a project.
3. Let Android Studio use its bundled JDK and sync the included Gradle wrapper.
4. Run on a physical Android phone. BLE and real GPS are much easier to validate on hardware than an emulator.
5. Grant Location and Nearby Devices permissions.

A debug APK is built using Android SDK 35 and JDK 21. Run `scripts/Build-Android.ps1` to compile and lint the active project.

## Google Maps setup

1. In Google Cloud Console, choose a project with billing enabled and enable **Maps SDK for Android**.
2. Create an API key restricted to Android apps: package `com.fiskentra.app` plus the SHA-1 fingerprint of the signing certificate. Use the debug certificate for local builds and the Play App Signing certificate for Play releases.
3. Restrict the key to **Maps SDK for Android**. No Google Directions or Navigation SDK is used for boat guidance.
4. Add `GOOGLE_MAPS_API_KEY=YOUR_KEY` to ignored `local.properties` or `maps.local.properties`. Alternatively set the `GOOGLE_MAPS_API_KEY` environment variable. Resolution order is `maps.local.properties`, `local.properties`, then the environment; empty values are skipped. Keep the existing `sdk.dir` and other service configuration.
5. Sync Gradle, rebuild and run on an Android device or emulator with Google Play services. An empty key permits building but cannot load Google base-map tiles.

Gradle inserts the key into the manifest's `com.google.android.geo.API_KEY` metadata and exposes `BuildConfig.GOOGLE_MAPS_API_KEY` for configuration checks. Do not commit real keys. Google authorization also checks that billing, enabled API, package and signing certificate match.

The pinned Android dependency is:

```kotlin
implementation("com.google.android.gms:play-services-maps:20.1.0")
```

MapLibre remains a dependency of the previous provider's offline-area storage code. MapTiler credentials are retained for the existing address-search provider; they are not used to render the Google base map. Walk/Driving routing code and `ROUTING_URL` are retained for future use and disabled in the current app.

The current fishing map shows:

- Normal, Satellite, Terrain and Hybrid Google layers with the choice saved locally.
- A clear loading or error message when the selected online layer is unavailable.
- Current phone location.
- Local trip track.
- Saved point markers with different colors and letters: `Catch`, `Waypoint`, `Tackle change`, plus older prototype types such as `Sighting`, `Camp`, `Hazard` and `Map`.
- Compact marker legend on the Map screen.
- Camera follow and overview controls.
- Selected saved point highlight when opened from the Saved screen.

Google Maps does not supply the previous Ocean bathymetry layer. Dedicated depth and fishing-zone overlays remain future work. Do not treat the base map or a direct guide line as a verified safe water route. Preserve the SDK's visible Google attribution when placing overlays.

Google Maps does not expose the old provider's downloadable offline-area feature. Fiskentra does not prefetch or bulk-cache Google tiles. Previously downloaded MapTiler packs cannot be used as Google Maps tiles. The offline-map test below applies only to the historical v0.19 MapTiler implementation.

References: [Android setup](https://developers.google.com/maps/documentation/android-sdk/config), [API-key restrictions](https://developers.google.com/maps/api-security-best-practices), [SDK policies and attribution](https://developers.google.com/maps/documentation/android-sdk/policies).

### v0.19 offline-map test

1. Open `Forecast / Map`, open Map & Layers, then choose `Download area`.
2. Keep Location and internet enabled, select `2 km` for the first test and tap `DOWNLOAD CURRENT AREA` once.
3. Confirm progress and downloaded size increase. Pause once, close and reopen the screen, then resume and wait for `Ready offline`.
4. Enable airplane mode, then re-enable Location if Android disabled it. Open Map and pan/zoom inside the downloaded area; the base map, current GPS, saved points and recorded track must remain visible.
5. Leave and reopen Fiskentra while still offline and confirm the same area remains available.
6. Restore internet, open Offline maps and delete the test area. Confirm saved points, trips, Flic pairing and cloud records are unchanged.

Map downloads use device storage, network data and the configured MapTiler account quota. Fiskentra therefore requires an explicit user tap and does not download an area in the background automatically.

### v0.20 GPX export test

1. Start a trip and move far enough for Fiskentra to record at least two valid route points.
2. Save a Waypoint and a Catch during the trip, then finish the trip.
3. Open the resulting Trip Summary and tap `EXPORT GPX`, or open Map & Layers and choose `Export GPX`.
4. Confirm Android opens the document picker with a name beginning `Fiskentra-trip-` and ending `.gpx`.
5. Save the file, open it in a GPX-compatible map application and confirm the route plus the Waypoint and Catch are visible at the expected positions.
6. Repeat steps 3–5 in airplane mode. Export must still work because it uses the locally archived route and events.
7. Restart Fiskentra, reopen the completed trip and export it again to confirm the archived route persists.

GPX export does not upload the file or share it automatically. The user chooses its destination in Android's system document picker.

### v0.11 map-layer test

1. Install v0.11 over v0.10 without clearing app data.
2. Open Map and switch through `OUTDOOR`, `SATELLITE`, `TOPO` and `OCEAN`.
3. Confirm every layer reaches its ready state and that GPS, track and saved markers remain visible.
4. Open a point from Saved and confirm it remains centered and highlighted on every layer.
5. Leave one layer selected, restart Fiskentra and confirm the same layer is restored.
6. Disable internet, reopen Map and confirm a clear loading/error state appears without affecting local points or Flic capture.

### v0.12.1 account and profile test

1. Install v0.12.1 over v0.11 or v0.12 without uninstalling or clearing app data.
2. Open `Profile` and confirm local mode still allows Map, Saved, Log, Device and all three Flic actions.
3. Create an account with an email address you can receive mail at and a password of at least eight characters.
4. Open the Supabase confirmation email and confirm that Android returns directly to Fiskentra and signs in.
5. Change the display name, restart Fiskentra and confirm the encrypted session and profile name are restored.
6. Disable internet and confirm the existing account remains visible offline and local field capture still works.
7. Sign out and confirm saved points, the journal and Flic pairing remain on the phone.
8. Confirm an incorrect password shows a safe error and never exposes an access token or raw server response.
9. Use `FORGOT PASSWORD?`, open the newest reset email and set a new password inside Fiskentra.

### v0.13 settings test

1. Install v0.13 over v0.12.1 without uninstalling or clearing app data.
2. Open `Profile → Settings` and switch Metric/Imperial; verify weather, forecast, calendar and catch values update.
3. Edit an existing catch in Imperial, switch back to Metric and confirm the same canonical value is retained.
4. Select the Explore start page, map layer and target fish, restart Fiskentra and confirm all choices persist.
5. Open a saved point while Weather is the Explore default and confirm the selected point still opens on Map.
6. Disable and re-enable delete confirmation using a disposable point.
7. Create a point offline and confirm Settings reports it as pending, then restore internet and use `SYNC NOW`.

### v0.14 onboarding test

1. Install over the previous version without clearing app data and confirm it opens Map rather than interrupting an existing user.
2. Open `Profile → Settings → View Quick Start` and move through all four steps with Back and Continue.
3. On the permission step, verify Location, Nearby devices and Notification statuses match Android settings and `ALLOW FIELD ACCESS` opens only missing permission requests.
4. Confirm the Flic page shows single press = Waypoint, double press = Catch and hold = Tackle change.
5. Finish with `START FISKENTRA` and confirm Map appears with existing data unchanged.
6. Reopen Quick Start and finish with `START AND SET UP FLIC 2`; confirm Device opens without losing the existing pairing.
7. On a clean installation, confirm Quick Start appears before Android permission dialogs and does not return after completion or Skip.

### v0.15 closed-beta test

1. Install v0.15 over v0.14 without clearing app data and confirm points, journal, settings, account session and Flic pairing remain.
2. Open `Profile → Settings → Open Beta Center` and compare all seven readiness rows with Android and Device state.
3. Disable internet, tap `RECHECK NOW` and confirm cloud is not reported ready; restore internet and repeat.
4. Create one point offline and confirm Beta Center reports one pending item, then reconnect and recheck until the queue is clear.
5. Tap `SHARE BETA REPORT`, inspect the text before sending and confirm it has no coordinates, notes, catch details, email, tokens, API keys or install ID.
6. Lock the phone, use all three Flic actions, then reopen Beta Center and confirm background capture remains active.
7. Return to Settings and Home and confirm the five-tab navigation remains unchanged.

### v0.16 full-structure design test

1. Install v0.16 over v0.15 without clearing app data and verify local points, journal, account session, preferences and Flic pairing remain.
2. Confirm the app uses the navy/blue Fiskentra visual system, condensed typography, thin bordered cards and consistent compact buttons on every screen.
3. Test the four bottom destinations: Forecast / Map, Journal, Saved and Devices. Tap the Fiskentra wordmark on an inner screen to return Home.
4. Open Devices and verify Profile/Sign in and Settings remain reachable through Account & App.
5. Replay Quick Start and verify the real Flic 2 hero, action mapping and permission states fit without clipping.
6. Open Profile while signed out and verify the lake hero, sign-in, registration, password recovery and privacy copy remain usable.
7. Test Map/Weather swipe, active fishing day, Saved point details, offline point capture and all three Flic actions for regressions.
8. Open Detailed Forecast, Species Forecast, Trip Setup, Active Trip, Trip Summary and Map & Layers; verify every primary navigation path returns safely.
9. Tap each future control (SOS, GPX, Wear OS, voice guidance, Google sign-in and offline packs) and confirm it reports `Coming soon` instead of failing silently.

## Supabase backend

Fiskentra now uses Supabase project `ihrguwrdicwixbimunje` (2026-10-25).

The ignored `supabase.local.properties` overrides backend URL/key from `local.properties`.
For an empty replacement database, apply `supabase/bootstrap.sql`. It creates the health,
saved-point and private profile tables, enables RLS and grants the rights needed by REST upserts.
Existing historical migrations below describe the previous database; do not apply them blindly.
At first launch after changing projects, live local coordinates are queued for upload again,
while local tombstones prevent deleted events from returning. Auth sessions are stored separately
for this project. Users from the previous Supabase Auth database are not transferred automatically.
The existing installation-header point policies are a prototype contract, not authenticated
account ownership; use user-based RLS before public release. Profile rows already use auth.uid().

1. Copy `local.properties.example` to `local.properties`.
2. Keep your Android SDK path in `sdk.dir`.
3. In Supabase, open the Fiskentra project's **Connect** dialog and copy the current **publishable** key (`sb_publishable_...`). Put it in `SUPABASE_PUBLISHABLE_KEY`.
4. Never place a `service_role` key or `sb_secret_...` key in this Android project.

`local.properties` is ignored by Git. Gradle exposes only the URL and publishable key to `BuildConfig`, and `SupabaseConfig` is the single Android-side source for backend configuration. At runtime, `SupabaseConnection` performs a lightweight REST health check and the Home screen reports whether Fiskentra cloud is reachable.

Saved points can sync to Supabase through the REST Data API after this prototype table is created. The app stores each point locally first, enriches it with Open-Meteo conditions when available, then shows "Syncing to Supabase...", "Synced to cloud" or "Saved locally ... sync pending" in Saved. v0.10 keeps one sequential queue for the Activity and background Flic service, recovers interrupted states and retries unsynced points automatically when Android validates internet access again. The `SYNC LOCAL POINTS` button remains as a manual retry. v0.9 upserts by the stable point ID, so catch-detail edits update the existing row instead of creating duplicates. v0.9.1 adds the required `X-Device-Id` header to that upsert so the device-owned RLS INSERT/UPDATE policies accept it. If an optional JSONB column is unavailable, core point sync retries without that enrichment.

v0.12.1 adds optional Supabase Auth without making login a prerequisite for field use. Email confirmation is enabled on the Fiskentra Supabase project. Add `com.fiskentra.app://auth/callback` under **Authentication → URL Configuration → Redirect URLs** so confirmation and recovery emails return to the Android app. The default Supabase mailer is for team-member testing only; configure custom SMTP under **Authentication → Emails → SMTP Settings** before inviting external beta users. The account profile table is private by default: an authenticated user can select, insert and update only the row whose `id` equals `auth.uid()`. Existing saved points remain device-owned and are not silently reassigned when a user signs in.

The applied profile migrations are tracked at `supabase/migrations/20260831121112_add_private_user_profiles.sql` and `supabase/migrations/20260831153334_repair_profiles_primary_key.sql`. The follow-up `20260831163827_optimize_saved_points_owner_policy_lookup.sql` removes per-row request-header evaluation from the existing device-owner policies.

When a saved point is deleted, the app first shows `Deleting from cloud...`, then sends `DELETE /rest/v1/saved_points?select=local_id&device_id=eq.<install-id>&local_id=eq.<point-id>` to Supabase with an `X-Device-Id` header. Supabase must have a matching `SELECT` policy because RLS only lets `DELETE` affect rows that are visible to that role. If Supabase returns the deleted row, the app shows `Deleted from cloud` and removes the point from local storage. If the cloud delete fails or returns zero rows, the app shows `Cloud delete failed · try again` and the point stays on the phone so the user can retry with the normal `DELETE` action instead of leaving orphaned GPS data in the database.

```sql
create table if not exists public.saved_points (
  id text primary key,
  device_id text not null,
  local_id bigint not null,
  latitude double precision not null,
  longitude double precision not null,
  recorded_at timestamptz not null,
  type text not null default 'Moment',
  note text not null default '',
  weather jsonb,
  catch_details jsonb,
  created_at timestamptz not null default now(),
  unique (device_id, local_id)
);

alter table public.saved_points
add column if not exists weather jsonb;

alter table public.saved_points
add column if not exists catch_details jsonb;

alter table public.saved_points
drop constraint if exists saved_points_catch_details_object;

alter table public.saved_points
add constraint saved_points_catch_details_object
check (catch_details is null or jsonb_typeof(catch_details) = 'object');

alter table public.saved_points enable row level security;

drop policy if exists "Prototype clients can insert saved points" on public.saved_points;
drop policy if exists "Prototype clients can read own saved points for delete" on public.saved_points;
drop policy if exists "Prototype clients can delete saved points" on public.saved_points;
drop policy if exists "Prototype clients can update own saved points" on public.saved_points;

create policy "Prototype clients can insert saved points"
on public.saved_points
for insert
to anon
with check (true);

create policy "Prototype clients can read own saved points for delete"
on public.saved_points
for select
to anon
using (
  device_id = nullif(
    coalesce(nullif(current_setting('request.headers', true), ''), '{}')::json ->> 'x-device-id',
    ''
  )
);

create policy "Prototype clients can delete saved points"
on public.saved_points
for delete
to anon
using (
  device_id = nullif(
    coalesce(nullif(current_setting('request.headers', true), ''), '{}')::json ->> 'x-device-id',
    ''
  )
);

create policy "Prototype clients can update own saved points"
on public.saved_points
for update
to anon
using (
  device_id = nullif(
    coalesce(nullif((select current_setting('request.headers', true)), ''), '{}')::json ->> 'x-device-id',
    ''
  )
)
with check (
  device_id = nullif(
    coalesce(nullif((select current_setting('request.headers', true)), ''), '{}')::json ->> 'x-device-id',
    ''
  )
);

grant insert on table public.saved_points to anon;
grant select (device_id, local_id) on table public.saved_points to anon;
grant delete on table public.saved_points to anon;
grant update on table public.saved_points to anon;
```

This prototype policy lets the Android app upload and delete its own saved points with the publishable key and the phone's install ID header. It grants only the `device_id` and `local_id` columns for the delete verification read, not latitude/longitude. Use authenticated users and owner-based RLS before enabling account cloud backup.

The `weather` JSONB object is optional and contains only conditions returned for the point coordinates: observation time, Celsius temperature, humidity, precipitation, pressure, wind, WMO weather code, timezone and provider. This migration was applied and verified on Fiskentra Supabase project `dwlbefpmwzmhutlvqfmu` on 2026-08-30; the SQL remains here for reproducible setup.

The optional `catch_details` JSONB object contains species, length, weight, lure, notes and released/kept status. Local Android photo paths are deliberately excluded from cloud JSON. The v0.9 migration and device-owned update policy were applied and verified on the same project on 2026-08-30.

## v0.10 offline recovery test

1. Install v0.10 over v0.9.1 without uninstalling Fiskentra or clearing app data.
2. Disable Wi-Fi and mobile data, then save three different points with Flic 2.
3. Confirm every card says `Saved locally · offline · automatic retry queued`; no card may remain indefinitely in `Syncing`.
4. Leave Fiskentra in the background, restore internet and wait for Android to validate the connection.
5. Reopen Saved and confirm the three points changed to `Synced to cloud` without pressing the manual sync button.
6. Edit a Catch twice quickly during sync and confirm Supabase contains one row with the latest details.
7. Delete a point while another upload is active and confirm it does not reappear in Supabase.
8. Repeat once after force-closing and reopening Fiskentra to verify persisted queue recovery.

This v0.10 offline queue and automatic recovery flow was physically validated by the user on 2026-08-30.

## v0.9.1 catch-details and sync test

1. Install v0.9.1 over v0.8 or v0.9 without uninstalling Fiskentra.
2. Save a Catch with Flic 2 or the Device single-press test.
3. Open Saved, tap `ADD CATCH DETAILS`, enter species, length, weight, lure, notes and released/kept status, then save.
4. Reopen the card and confirm every value remains; open Log and Map and confirm the catch summary appears there too.
5. Tap `ADD PHOTO`, choose an image, restart Fiskentra and confirm the local photo remains. Test `CHANGE PHOTO` and `REMOVE LOCAL PHOTO`.
6. Edit the catch again while online and confirm it remains one Supabase row with updated `catch_details`.
7. Disable internet, edit another Catch, verify the local values remain, then restore internet and use `SYNC LOCAL POINTS`.
8. For points that showed `Supabase point sync HTTP 401` in v0.9, tap `SYNC LOCAL POINTS` and confirm they change to `Synced to cloud`.

## v0.8 weather test

1. Install v0.8 over v0.7 without uninstalling Fiskentra.
2. Keep Location and internet enabled, save a point, then open Saved.
3. Confirm the card shows condition, temperature, wind, humidity, pressure, precipitation and `Open-Meteo`.
4. Open that point on Map and confirm the weather summary appears in the selected-point card.
5. Start a fishing day and a trip track; confirm start weather appears on Home and in Log. Finish both and confirm finish/latest weather remains after reopening the app.
6. Disable Wi-Fi and mobile data, then create Catch, Waypoint and Tackle change with Flic 2. All points must still show `Saved locally · offline`; weather may use the recent 15-minute cache or remain `Weather not captured`.
7. Restore internet, open Saved, tap `ADD WEATHER` on a point without weather, then tap `SYNC LOCAL POINTS` for pending points.
8. Open Map, tap `WEATHER` or swipe left from the right edge, and confirm seven forecast days appear.
9. Select Pike, Perch, Zander, Trout and Carp; confirm the score and explanation change without claiming guaranteed catches.
10. Swipe right to return to Map and verify normal map panning still works.
11. Start a fishing day with internet, wait for weather capture, then open Log and verify its calendar cell contains the saved weather icon and temperature.

To test cloud delete after running the SQL:

```sql
select recorded_at, type, latitude, longitude
from public.saved_points
order by created_at desc;
```

Delete one point in the app, then run the query again. The Saved screen should show `Deleting from cloud...`, then `Deleted from cloud`, and the deleted row should disappear from Supabase. If the app shows `Cloud delete failed · try again`, the point remains in the Saved list so the delete can be retried.

To verify normal map saved-point markers, create several saved points in different nearby places, then open the Map tab directly from the bottom navigation. The Map screen should fit the camera around all saved points and show every marker in its real location. Marker colors and letters identify the saved point type, and the legend explains the visible types.

To verify selected saved point map opening, open Saved, then tap the point card or `OPEN MAP`. The Map screen should center Google Maps on that location and show a highlighted marker plus a selected-point details card. `CLEAR` returns the map to its normal view.

If an older app build already removed points from the phone but left rows in Supabase, clean those orphan rows manually by their visible `local_id` values:

```sql
delete from public.saved_points
where local_id in (1786374585128, 1786374588505, 1786374593521);
```

## GitHub repository

Repository target: `https://github.com/Fiskentra/Fiskentra-prototype-app.git`.

The source tree includes a `.gitignore` that excludes local SDK configuration, generated APK/AAB/ZIP files, Gradle build output, and IDE state.

## Suggested next integrations

- Complete the physical offline edit/sync test for saved-point name, type and notes.
- Complete physical Flic 2 validation and record the phone/Android version results.
- Complete the physical v0.19 download/airplane-mode/delete test for a small 2 km area.
- Complete the physical screen-off route recording test and tune GPS filters from field evidence.
- Complete the physical v0.20 recorded-trip export and open the result in a second GPX-compatible app.
- Weather provider abstraction (Open-Meteo, Tomorrow.io, Meteomatics, etc.) with user-selectable providers.
- Fishing-specific overlays: depth/bathymetry, bite forecast, species and catch log.
- Hunting/adventure modes, SOS/share flows and cloud sync.
