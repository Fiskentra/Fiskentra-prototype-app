# Fiskentra Project Status

The current Android version is **0.30.75 / versionCode 120**. Every update merged into main gets the next version (patch +1, versionCode +1); APK files are named `Fiskentra-<version>-<feature>-debug.apk` in the shared APK folder.

- 0.30.1 — reworked forecast page (bite outlook, charts, more weather data).
- 0.30.2 — journal keeps entries when one stored entry is damaged; trip days marked in the calendar.
- 0.30.3 — Map tools: Import GPX (waypoints as saved points, tracks/routes as reference lines, no duplicates on re-import) and Imported routes; old map-tools stubs removed, voice navigation and SOS hidden.
- 0.30.4 — Catch details gain depth and tackle (saved, synced and backed up); audio-note and location-sharing stubs removed; Map tools "Distance ring" (on/off) draws a circle around the live GPS position whose radius follows the zoom (round steps like 50 m, 200 m, 1 km) and is labelled with the distance; an inner ring at half the radius has its own label.
- 0.30.5 — Code clean-up: removed the old map panel (FieldMapPanel and its HUD/search/canvas), road routing (Valhalla client, RoadRoute), voice guidance (also from the guidance and track-return panels), the 12 legacy MainActivity screens and their helpers, and resources only they used.
- 0.30.6 — Forecast page: wind in km/h, m/s or mph (tap Wind), and the last measured Kp with its time when NOAA's feed has a gap.
- 0.30.7 — Bite score: the tide adds a point for flounder and sea trout and a rising river for Atlantic salmon; surge, as in the Baltic, is not counted as a tide.
- 0.30.8 — Bite score: warm water lowers salmon, trout, sea trout, pike and cod; a score that stays the same all day is no longer shown as a best window.
- 0.30.9 — Catches keep the bite outlook of their hour for every fish (shown in the catch editor, included in cloud points and full backups), so the forecast can later be compared with catches.
- 0.30.10 — Finished trips keep the bite outlook of each hour for every fish, with or without a catch (shown in the trip summary, included in full backups), so the forecast can later be compared fairly.
- 0.30.11 — The forecast page shows the Flic, GPS and local capture row at the top instead of the Forecast and Map tabs.
- 0.30.12 — Bite score: cold sea lowers mackerel, garfish are out of season in Denmark and the Baltic from December to March, and warm water lowers burbot and grayling.
- 0.30.14 — Same app as 0.30.12. 0.30.13 (versionCode 58) was not merged: its screen comparing the forecast with catches is postponed, the code stays in the local branch `claude/forecast-comparison`.
- 0.30.15 — The wind indicator on the Map page shows metres per second (m/s) instead of km/h for metric units.
- 0.30.16 — On the Charts tab, air temperature and pressure open full size: pinch or the buttons zoom in time, dragging moves, a tap shows the value; the time and value axes follow the window.
- 0.30.17 — Wind, rain chance and cloud, geomagnetic activity, sea level and river flow open full size with zoom too, like air temperature and pressure.
- 0.30.18 — A recording started with the Flic button gets its own trip in the journal, and a day left open earlier is closed on its own date instead of taking over a later route.
- 0.30.19 — Points and catches saved while such an old day is still open are no longer added to it.
- 0.30.20 — Zooming out in the full-size forecast charts shows past years: weather since 1940, Kp since 1932, river flow and sea level as far as the sources keep them.
- 0.30.21 — the pause between requests for past years in the full-size charts has an automated test; the rain line says "per week", so inches read correctly.
- 0.30.22 — Reworked Journal page: the calendar shows each date's saved weather and marks trips, catches and other points separately; totals are for the month on screen; entries are grouped by date with points inside their trip, and trips of several days mark every date they covered.
- 0.30.23 — Weather for every kind of journal entry: points of any type and finished trips that were saved without weather get that of their own hour later; trip cards show the weather of their start and end.
- 0.30.24 — Points placed on the map get the current weather as soon as they are saved.
- 0.30.25 — Map page: a larger compass with a red north and a blue south needle; the Wind layer shows moving lines around the visible map, coloured by wind speed.
- 0.30.26 — The compass on the Map page shows the north of the map and turns with it, instead of the magnetic sensor of the phone.
- 0.30.27 — Map page: the second guidance panel at the bottom is removed; the panel at the top shows the same guidance and opens the same menu.
- 0.30.28 — New colours for the whole app: black with lime (`ui/Palette.java`). On the map your position is an arrow in a compass ring, with a dashed line and the direction in degrees.
- 0.30.29 — The corner compass is gone from the map; the location button turns the map north. The compass around your position is switched in Tools.
- 0.30.30 — The speed on the map is large, at the top right and without a background; the Wind panel sits below it.
- 0.30.31 — The Flic battery is shown in percent on the map beside the Bluetooth icon and in Connections; 20% and less is red. The button reports it itself, as an estimate.
- 0.30.32 — The Flic battery on the map is a battery icon instead of percent; the percent stays in Connections.
- 0.30.33 — The "Low GPS accuracy" notice is gone from the map; the accuracy stays beside the GPS icon. The map no longer creeps a little at every start.
- 0.30.34 — Search on the map is a round button that opens the text field; map layers are a round button at the right. The Bluetooth, battery and GPS icons are smaller and have no background or "Flic" label. Bluetooth is green when the button is connected, blue while it is being connected and red otherwise.
- 0.30.35 — Place and address search on the map uses Google Places (New) with the Google Maps key instead of MapTiler, whose key was missing from builds since 0.30.1. The key needs the "Places API (New)" service.
- 0.30.36 — The Bluetooth, battery and GPS icons are in the top left corner of the map; the search button is beside the map layers button.
- 0.30.37 — The map has a scale bar. Locate also zooms in when the map is far out. The map buttons have no background; locate and add point are as large as the others and stand higher. The danger button and the point count badge are gone: danger zones and the state of the point filter are in Map tools, which is now in groups. The battery icon is upright and GPS is a satellite. Layer credits appear at the bottom.
- 0.30.38 — The scale bar is longer and the map layers button is lime like the search button.
- 0.30.39 — A tap on the red Bluetooth icon reconnects the Flic button; it also asks for Bluetooth or its permission when they are missing. The map layers button is white again.
- 0.30.40 — The scale is a ruler over the whole width of the map. A tap on the red Bluetooth icon calls the Flic button directly, so a button that lost the phone by distance (it calls for 24 hours) connects without a press. A button that the phone disconnected, for example by an app update, sleeps and still needs one press.
- 0.30.41 — When Bluetooth is switched off on the phone, the app first tells the Flic button to keep calling, and calls it directly when Bluetooth is on again. The command is in the published Flic protocol but not in the public part of the library (`FlicStayAwake`); check it after every update of the library. Checked with a real button and Bluetooth off for 7 seconds; a longer time is not checked.
- 0.30.42 — Boat guidance is a larger, half-transparent panel over the whole width at the bottom of the map; the scale and the Google logo stand above it. Its turn angle follows the arrow on the map (the course while moving), not the phone. Locate zooms in to level 16.
- 0.30.43 — On the map the main menu is a drawer: swipe up from the bottom or tap the handle; it closes after 5 seconds, on a tap outside, a swipe down or Back. Other pages keep the menu in sight. The battery of the Flic button is shown only while the button is connected.
- 0.30.44 — The labels of the distance ring move below the position while the direction label is near the top, so that they do not overlap.
- 0.30.45 — New points take the icon and colour of their type ("By type"); stopping a trip on the map asks first; the track chip shows the time; Pause is offered only while recording; readable dates in Point details; Map workspace is replaced by Weather & forecast in Map tools.
- 0.30.46 — "+" on the map opens large buttons: Waypoint, Catch, Camp and Danger save at the live position with one tap, with Undo. Danger is a danger marker that warns on the next approach. Other places and types are one button further.
- 0.30.47 — The layers button on the map switches between Normal and Satellite. A new button between it and search opens one sheet with everything else: tiles that show or hide layers, the compass and the distance ring at once, and the tools below. Trip details is in Trip & recording; importing and managing GPX routes is one entry.
- 0.30.48 — The button of that sheet is a gear.
- 0.30.49 — The catch heatmap is removed. The layers, the compass and the distance ring are check boxes again, in Layer options, the first entry under the gear; that window holds nothing else. Past trips always shows the latest 12, depth shading is fixed at 60%.
- 0.30.50 — The straight-line distance from the boat stands under every saved point and danger on the map (to the edge of a danger zone), and in a large lime label at the destination of the guidance, with the same number as the panel. Clusters have none, and without a usable GPS position the distances are hidden. Layer options turns them off (Distance to points). The names of points are larger and stand above the point instead of beside it.
- 0.30.51 — Distances to points are also shown with a rough GPS position (over 50 m, as indoors), marked with ≈; the guidance panel then shows the distance and the GPS accuracy instead of waiting. Only without a fresh position are they hidden. A long press on the map and a place found by search show the distance before anything is saved.
- 0.30.52 — The circle around the destination of the guidance and the line to it are bright pink; the distance label there stays lime.
- 0.30.53 — The destination point itself is filled with the same pink, with a white edge; its icon stays.
- 0.30.54 — The dashed line to the destination is lime again; the point and its circle stay pink.
- 0.30.55 — The line to the destination is thicker, distances under points are orange and the distance label at the destination is green.
- 0.30.56 — The distances on the map are 50% larger and the line to the destination is 10% thicker.
- 0.30.57 — The line to the destination is another 10% thicker and the distance label at the destination 20% smaller.
- 0.30.58 — Merged points show the distance to their nearest point. It is hidden while the circle is under the compass, and where labels would overlap the nearer group keeps its own.
- 0.30.59 — All map buttons and the speed are lime; the add button is a red plus on a lime circle. A filled centre in the location button shows that the map follows the position.
- 0.30.60 — The screen stays on while the app is in front, and the distance label at the destination is lime again.
- 0.30.61 — In New point and Point appearance the size is a horizontal wheel from 0 to 100 and the colour is chosen from 24 circles. The preview has the size the marker has on the map.
- 0.30.62 — Saving a point turns the map layers Saved points and Point labels back on, also for points of the Flic button.
- 0.30.63 — New point and Point appearance: the colour is picked with a finger on a round palette, with a bar for darker shades and a circle for the colour of the type; it replaces the 24 circles.
- 0.30.64 — Nine point types (new: Fishing spot, Bottom, Launch) as a row of circles and 30 drawn marker icons in five groups in New point and Point appearance; the new types are also in the map filter, the Saved editor and GPX import.
- 0.30.65 — Point appearance: the type of a saved point can be changed; a catch with details stays a catch and says so.
- 0.30.66 — Point window: every point type has its own row of marker icons with captions, no icon is repeated (47 icons); Sighting is pink.
- 0.30.67 — Point appearance has no point type any more (the type is changed in Details → Edit); both point windows show the marker icons used most and an arrow opens all of them.
- 0.30.68 — Point windows: twelve colours instead of the colour wheel; the size is shown on a small map around the point.
- 0.30.69 — Point windows: the default look checkbox names the point type ("Use for all new Waypoint points").
- 0.30.70 — Marker icon: the user can change the five icons shown in the point windows (All → EDIT).
- 0.30.71 — Marker icon: the button that changes the five icons is called CHANGE.
- 0.30.72 — Points without a title have a number: #12 on the map, "Waypoint #12" in the lists. The number stays when other points are deleted.
- 0.30.73 — The numbers are written without #: 12 on the map, "Waypoint 12" in the lists.
- 0.30.74 — The speed stands on the left, under the Bluetooth and GPS icons; the wind panel moved up on the right.
- 0.30.75 — The speed is hidden while the search is open.

Earlier candidate **0.29.2 / versionCode 47**. Personal danger zones can be drawn with one finger. The app alerts within 100 m of the nearest boundary. See the [Android 0.29.2 notes](README.md#android-0292-versioncode-47) for drawing and alert behavior. The Wind layer now stays visible on short or zoomed displays (compact panel, then a one-line row), no longer requires Android's validated-network flag and shows the failure reason. APK file `artifacts/Fiskentra-0.29.2-wind-fix-debug.apk`.

## Android 0.28.3 full backup

Checked 7 November 2026. See [full-backup behavior and verification](RELEASE_NOTES_0.28.3.md), the agreed [Free and Premium split](PRODUCT_TIERS.md) and [closed-beta plan](BETA_ROADMAP.md). APK file `artifacts/Fiskentra-0.28.3-full-backup-debug.apk`.

Private immutable full backups now include original saved photos, routes, point details and their links, with an explicit enable action and restore from version history. Unfinished tracks restore as saved routes without auto-starting GPS. Account ownership, checksums, staged immutable jobs and local-conflict protection guard the transfer; missing files fail the new copy rather than disappear from it. Background work runs while the process is alive. Old cloud versions survive local deletion; deletion UI, retention pruning and object garbage collection are not implemented.

Debug assembly and debug/release Lint (**0 errors / 0 warnings**) pass; final core runner: **28/28 PASS**. Focused checks: ledger 84, byte reconstruction 52, fresh-local import 77, intercepted HTTP transport 543, isolated SQL 61 and smoke fixtures 10, all PASS. The APK is installed on Galaxy A33/API 36 with **26/26 original private files identical immediately after upgrade**. After the initial missing bucket was corrected, the same staged job survived actual process relaunch and APK update and completed. **Real full upload → history → restore passes for the real dataset: 3 points, 0 photos, 0 trips.** Final jobs 0, restore journal complete 1, unchanged point-ledger/legacy-queue SHA, FATAL 0; account and enabled backup state persist after relaunch.

Live role smoke: **32/32 PASS with ROLLBACK**, no Auth/Storage writes, two temporary backup rows rolled back, original backup unchanged. A's own commit/replay and B/anonymous negative access, bucket configuration and complete inventories are checked; B positive own-CRUD and SQL-side JWT signature validation are excluded. Independent anonymous HTTP manifest/public/private routes all deny access. The current requested implementation/live gates are complete. Physical second-device/clean-install photo-and-route recovery is not claimed: it is covered by fresh local fixtures, not a second phone. Wider beta acceptance, physical Flic and field navigation remain separate work.

The rest of this file preserves status through v0.20, last updated 2026-09-07. Its old install, cloud, offline-map and road-routing statements do not establish readiness of 0.28.3.

## Historical stage (v0.20)

- Version: `v0.20` (versionCode 28)
- Stage: Offline GPX trip export — implemented, built, installed and regression-tested; final document-picker test awaits a recorded trip on the phone
- Platform order: Android launch first, iPhone afterward. Watch OS / Wear OS is not in the current app scope.
- Launch readiness: Not ready for public users
- Selected field button: Flic 2 Single Pack
- Product: https://flic.io/shop/flic-2-single-pack
- Retired hardware plan: BlueUP SafeX Lite
- Build status: v0.20 debug APK built in Android Studio and installed as an update; 59 focused pure-Java regression checks pass
- Physical Flic 2 validation: User confirmed single press, double press and hold save the correct points without missed events offline and with the screen locked on v0.16.1 (2026-09-04)
- Physical Flic 2 callbacks: Confirmed working by user on 2026-08-18
- Map marker hotfix: Saved points now render above the live GPS dot and overlapping points spread visibly
- Map marker follow-up: The live GPS position is reserved, rendered last and remains visible inside overlapping saved-point clusters
- Background service: Implemented; locked-screen Flic capture confirmed by user on v0.16.1 (2026-09-04)
- Fishing day log: Implemented and physically validated with active-session recovery, event summaries and calendar history
- Weather: Implemented with Open-Meteo capture, seven-day forecast, species outlook, local persistence and offline-safe cache; physical validation pending
- Supabase weather storage: `public.saved_points.weather jsonb` migration applied and verified on project `dwlbefpmwzmhutlvqfmu` on 2026-08-30
- Catch details: Implemented local-first with optional private-device photo and Supabase JSONB upsert; physical validation pending
- Supabase catch storage: `public.saved_points.catch_details jsonb` plus device-owned update policy applied and verified on 2026-08-30
- Supabase sync hotfix: v0.9.1 sends `X-Device-Id` on point upserts; live Data API verification returned HTTP 401 without the header and HTTP 201 with it
- Offline sync recovery: one process-wide sequential queue now retries persisted local points when Android validates internet access
- Fishing map layers: Outdoor, Satellite/Hybrid, Topographic and Ocean are selectable and persist locally; physical validation pending
- Offline map areas: 2, 5 or 10 km around the current GPS position with progress, pause/resume and delete; physical download/offline rendering validation pending
- Accounts and profiles: production-shaped email/password UI, encrypted sessions, email deep links, recovery and private owner-only profile RLS implemented; physical validation pending
- Settings: device-local units, Explore start page, default map layer, target fish, delete confirmation and sync overview implemented; physical validation pending
- Onboarding: four-step first-run quick start with deferred permission requests, local-first/Flic education and safe existing-install migration implemented; physical validation pending
- Closed beta: in-app readiness checks and explicit privacy-safe diagnostic sharing implemented; tester validation pending
- Full structure design: native screen renderer rebuilt around all six English reference boards. All 24 routes recaptured after restoring unobstructed phone access. Targeted post-fix comparisons and device navigation/toggle smoke checks completed; see `design-qa.md` for evidence and remaining fidelity limits.

## v0.20 GPX trip export

- Map & Layers and Trip Summary now open a real Android document picker instead of showing `Coming soon`.
- The exported GPX 1.1 document contains the recorded trip route as an ordered track and saved trip events as waypoints.
- Waypoint names use the Fiskentra event type and preserve their timestamps; XML special characters are escaped safely.
- Route points are validated, sorted and written with UTC timestamps. Invalid coordinates and timestamps are omitted rather than producing a broken GPX file.
- Completed trip tracks are archived with their fishing-day record, so GPX export remains available after the active tracker is stopped or the app is restarted.
- Existing fishing-day JSON remains backward compatible: older records without a `route` property load with an empty track.
- Export uses Android's Storage Access Framework, needs no broad file-storage permission and works without internet.
- Ten dedicated GPX checks plus the existing Flic, trip-statistics, tracking, point-metadata and offline-area policy suites pass (59 checks total).
- Android Studio built and installed versionCode 28/versionName 0.20 over the existing app without clearing user data. The Export GPX control was reached and invoked on the connected phone; because that phone currently has no archived track, the final system save-dialog check remains part of the physical test below.
- APK: `C:/Fiskentra/Fiskentra-v0.20-gpx-export.apk`; SHA-256 `03BDDB4ED67C7EB659CA4566BCFAA4972104CF265A3ED923B5373BC6FDEC9457`.

## v0.19 offline map areas

- Map & Layers and Devices now open a real Offline maps manager instead of a Coming soon message.
- A user can explicitly download one managed area around the latest valid GPS position with a 2, 5 or 10 km radius. Fiskentra never starts a tile download automatically.
- The area stores the currently selected Outdoor, Satellite, Topographic or Ocean style at zoom levels 8–16 and uses the device display density for map resources.
- Download progress, downloaded bytes and connection state remain visible. Incomplete downloads can be paused and resumed; the saved area can be deleted without deleting points, trips or cloud data.
- MapLibre's application-wide offline database is reused by the normal map when the requested style and viewport fall inside the downloaded region.
- The controller checks existing Fiskentra-owned regions before creation, blocks duplicate rapid taps, rejects invalid GPS coordinates and keeps provider errors free of the MapTiler key.
- Offline region metadata contains only the Fiskentra owner marker, creation time, centre, radius and style. It is device-local and is not sent to Supabase.
- Nine pure-Java policy checks cover radius normalization, geographic bounds, coordinate rejection, provider latitude/longitude clamps and zoom ordering.
- Android `assembleDebug` and `lintDebug` pass. The no-area, downloading and ready layouts were rendered on the physical OPPO device, and the real screen opened with the current GPS and persisted Satellite style. A real tile download was deliberately not triggered automatically; the user field test remains the final gate.
- APK: `C:/Fiskentra/Fiskentra-v0.19-offline-maps.apk`; SHA-256 `1EE78AC3BEF9AB6CC2B6AB3E84CB92C9F7832A7764A1E23CC5C87EC1CB20CBE4`.

## v0.18 background trip tracking

- The existing location foreground service now records an active trip route while Fiskentra is backgrounded or the phone is locked; internet is not required.
- Starting a trip starts the service even when no Flic 2 is paired. When a paired Flic is available, the same service continues to own both button capture and route recording.
- `TrackStore` uses a process-wide lock so simultaneous Activity and service callbacks cannot append the same GPS fix twice or overwrite one another.
- Route fixes must belong to the active trip, be no more than two minutes old, have at most 75 m reported accuracy, move at least 8 m and remain below an impossible 55 m/s jump threshold.
- Stored route timestamps now come from the GPS fix instead of the callback processing time, preserving the real order of the track.
- The persistent notification changes to `Fiskentra trip recording`, and the active trip UI explains that recording continues with the screen locked.
- The service drops itself after a trip finishes only when no paired Flic still needs background capture.
- Ten pure-Java policy checks cover inactive trips, coordinates, stale/cached fixes, accuracy, minimum movement, duplicates and GPS jumps.
- Android `assembleDebug` and `lintDebug` pass. APK: `C:/Fiskentra/Fiskentra-v0.18-background-trip-tracking.apk`; SHA-256 `0BCE0C6D7FD2E4371BC8FF5364BE1FA2B6C2B91EFB330CAB50F0DA124C4987F9`.

## v0.17 saved-point editing

- Every saved point now opens a common editor for its custom name, type and general note; catch-specific measurements remain available from a separate action.
- Type and note reuse the existing `public.saved_points` fields and enqueue an upsert of the same stable point ID, including when the edit is made offline.
- Custom names are stored on this phone and are clearly labelled as device-only. A future Supabase migration is required before names can be restored on another device.
- Catch points with attached catch details keep their type locked to avoid silently orphaning structured catch data. Other points can use Catch, Waypoint, Tackle change, Camp or Hazard.
- Existing local JSON remains backward compatible because the optional `title` property defaults to an empty value.
- `PointMetadata` has 10 passing pure-Java validation checks. Android `assembleDebug` and `lintDebug` pass.
- Installed with `adb install -r` without clearing existing data. The isolated preview verified the editor layout, five-type selector and save navigation without modifying user records.
- APK: `C:/Fiskentra/Fiskentra-v0.17-saved-point-editing.apk`; SHA-256 `622795120013A76F8287CF29D665C397E397F2D0696D2702EF6D821973BBDF04`.

## v0.16.2 Android-first follow-up

- Removed the Watch / Wear OS card, legacy watch action and watch navigation asset. Devices now uses a Bluetooth icon.
- Detailed forecast now includes the reference's range row, five-day chart, hourly layout and grouped factors. Unsupported hourly, moon, wave and water-temperature data is explicitly unavailable.
- Trip summary includes session-only catches, recorded heaviest catch, a gallery, four-hour histogram and lure distribution. Fourteen pure-Java checks cover boundaries, timezones, empty data and aggregation.
- Profile setup now follows the reference's progress, avatar, fields, activities and units hierarchy. Unsupported avatar/region/activity features are marked Coming soon. Signed-out name editing routes to Sign In.
- Debug-only loaded fixtures provide repeatable visual checks without reading or modifying real account data.
- APK: `C:/Fiskentra/Fiskentra-v0.16.2-android-design.apk`; update install and signature verification passed. Four changed screens were compared with source boards; three layout defects were fixed and recaptured. Lower-scroll content and preview unit switching passed; see `design-qa.md` for scope and residual test gaps.
- Final APK SHA-256: `40BEB261AB05839105CB92AEF45E01EE1BE8116C4F1CB8660BA55FC5150A7EAF`. Normal Home restored with debug keep-awake disabled.
- No changes to Flic event capture or cloud services in this follow-up. The v0.16.1 physical field-test confirmation below remains the latest hardware evidence.

## v0.16.1 design rebuild verification

- Normal Gradle `assembleDebug` and `lintDebug` passed (0 errors, 36 warnings).
- Installed using `adb install -r`, without clearing the real account, Flic pairing or 61 saved moments.
- Compact four-tab navigation, full-height map, forecast/trip screens, calendar/feed, saved cards, catch editor, account and Flic setup rebuilt in English.
- Physical Flic test events no longer create journal points while the visible setup test step is active.
- Missing functions remain visible as Coming soon; this does not imply public-release readiness.
- Live GPS and saved map markers were visible after fixing the OPPO MapLibre SurfaceView resize freeze with the supported TextureView renderer. Sustained map-performance and battery field tests remain pending.
- User field-test confirmation (2026-09-04): single press, double press and hold saved the correct points without omissions offline and with the screen locked; after restoring internet, points synchronized without duplicates. This is user-reported physical validation, not an automated hardware test.
- Sign-in spacing, password visibility, reset-email composition, map controls, Flic test labels and unavailable switches refined using combined source/device comparisons.
- Latest APK: `C:/Fiskentra/Fiskentra-v0.16.1-design-rebuild.apk`. No GitHub commit/push performed for this rebuild.
- Ordinary tap navigation and two repeated unavailable-toggle attempts passed. Home restored with the debug keep-awake flag cleared; global phone settings were not changed by the test.

## Selected hardware

| Property | Flic 2 |
|---|---|
| Triggers | Push, double push, hold |
| Connection | Bluetooth 5 LE, direct Android support |
| Battery | Replaceable CR2032, advertised up to 3 years |
| Advertised indoor range | Up to 50 m |
| Water protection | IP44 splashproof; not waterproof |
| Android integration | Official `flic2lib-android` SDK |

## Button mapping

| Flic action | Fiskentra action | Saved point type |
|---|---|---|
| Single press | Save a waypoint | `Waypoint` |
| Double press | Register a catch | `Catch` |
| Hold | Record a tackle change | `Tackle change` |

## Roadmap to launch

| Version | Goal | Status |
|---|---|---|
| `v0.4.1` | Record Flic 2 as the selected hardware and update the prototype | Complete |
| `v0.5` | Integrate `flic2lib-android` and test the physical Flic 2 | Complete |
| `v0.6` | Support reliable button events with the app backgrounded or phone locked | Superseded by v0.6.1 hotfix |
| `v0.6.1` | Fix foreground fallback and true offline Flic capture | Superseded by v0.6.2 sync-status hotfix |
| `v0.6.2` | Prevent offline points from remaining in `Syncing` | Complete · physical offline test confirmed by user on 2026-08-30 |
| `v0.7` | Add fishing day log and calendar | Complete · physical app test confirmed by user on 2026-08-30 |
| `v0.8` | Add weather capture, forecast and fishing outlook | Complete · advanced to v0.9 |
| `v0.9` | Add catch details | Superseded by v0.9.1 sync hotfix |
| `v0.9.1` | Fix Supabase RLS authorization for point upserts | Complete · advanced to v0.10 |
| `v0.10` | Polish offline storage and sync recovery | Complete · physical recovery test confirmed by user on 2026-08-30 |
| `v0.11` | Improve fishing maps and layers | Implemented · physical validation pending |
| `v0.12` | Add user profiles and authentication | Superseded by v0.12.1 profile/auth hotfix |
| `v0.12.1` | Repair profiles and complete the real-user auth flow | Implemented · physical validation pending |
| `v0.13` | Add settings | Implemented · physical validation pending |
| `v0.14` | Add onboarding | Implemented · physical validation pending |
| `v0.15` | Closed beta | Implemented · tester validation pending |
| `v0.16` | Merge full-structure application design | Implemented · on-device visual validation pending |
| `v0.17` | Edit saved point name, type and note | Implemented · installed and preview-validated; physical edit/sync test pending |
| `v0.18` | Record active trip routes in the foreground service | Implemented · automated checks passed; screen-off field test pending |
| `v0.19` | Download and manage MapLibre/MapTiler areas for offline use | Implemented · build/device UI checks passed; physical offline-map test pending |
| `v0.20` | Export recorded trips and their saved events as GPX | Implemented · built/installed and automated checks passed; recorded-trip picker test pending |
| `v1.0` | Official public launch | Planned |

## v0.5 implementation

- Official `flic2lib-android` 2.0.1 dependency and JitPack repository added.
- The SDK manager initializes at application startup.
- Previously paired Fiskentra buttons reconnect when the foreground app starts.
- The Device screen pairs a new Flic 2 through the official SDK.
- Single, double and hold callbacks map to `Catch`, `Waypoint` and `Tackle change`.
- Queued events older than 15 seconds are ignored, preventing an old press from saving a point with a fresh GPS position.
- The existing `FiskentraBleManager` remains dormant source for diagnostics only. It is not used by the app UI and cannot create points.

## v0.6 implementation

- One application-scoped Flic controller feeds both UI and service listeners without duplicate SDK callbacks.
- A `connectedDevice|location` foreground service keeps Flic and GPS active with the screen off.
- Android 14+ foreground-service permissions and Android 13+ notification permission are declared/requested.
- Flic actions use a GPS fix no older than 30 seconds.
- If GPS is stale, the service waits up to 20 seconds for a fresh fix and refuses to save a false position.
- Points are written locally first, then synced to Supabase on the service's background executor.
- The service is sticky across ordinary process reclamation and exposes its state on the Device screen.

## v0.6.1 reliability fix

- Restored the v0.5 foreground capture path when Android cannot start or has stopped the background service.
- Every service-handled Flic action now reports `press received` immediately before GPS processing.
- A fresh GPS fix is still preferred, but a recent fix up to five minutes old can be saved immediately when offline.
- After the normal GPS wait, a cached fix up to 30 minutes old is used instead of silently losing the button event.
- Local storage always happens before cloud sync.
- When Android reports no validated internet connection, Supabase is skipped immediately and the point is marked `Saved locally · offline`.
- Pending local points remain available for the existing `Sync local points` action after connectivity returns.

## v0.6.2 physical test gate

1. Install v0.6.2 over the existing Fiskentra build and open the app once.
2. On Device, confirm `Flic 2 ready` and `BACKGROUND CAPTURE ACTIVE`.
3. With internet enabled, test single, double and hold and confirm three new saved points.
4. Disable Wi-Fi and mobile data but keep Bluetooth and Location enabled.
5. Repeat single, double and hold; each press must be acknowledged and saved locally.
6. Open Saved and confirm the points show `Saved locally · offline`.
7. Restore internet and tap `Sync local points`; confirm the points change to `Synced to cloud`.

## v0.6.2 sync-status fix

- Offline state is checked before a point is marked as syncing.
- Network state is checked again inside the background upload task in case Android connectivity changes between capture and upload.
- Offline points now immediately show `Saved locally · offline`.
- Sync attempts store an update timestamp.
- A `Syncing` state older than 20 seconds is recovered automatically as `sync interrupted · retry when online` when Saved opens.
- Supabase upload timeouts were reduced so a stale Android network state cannot leave misleading UI for long.

## v0.6 physical test gate

1. Install the v0.6 debug APK and allow Location, Nearby devices and Notifications.
2. Open Fiskentra once after installation or phone reboot; confirm the persistent `Fiskentra field button active` notification.
3. Lock the phone and test single press, double press and hold.
4. Unlock the phone and confirm exactly three new points with the expected types and current coordinates.
5. Repeat after leaving Bluetooth range and returning; confirm reconnect and no stale point.
6. Repeat without internet; confirm local points appear, then use `Sync local points` after connectivity returns.

Force-stopping Fiskentra disables all Android background work until the user opens the app again.

## v0.7 implementation

- A new `Log` destination provides the fishing-day journal and calendar.
- A fishing day can be started and finished from Home or Log.
- The active session is stored locally and remains active after the activity or process is recreated.
- Saved events created by the phone or Flic 2 are included automatically when their timestamps fall inside a fishing session.
- Each journal day summarizes session duration, all events, catches, waypoints and tackle changes.
- The monthly calendar marks dates that contain one or more fishing sessions.
- Tapping a logged event opens its exact position on the field map.
- Multiple fishing sessions on the same calendar day are supported and aggregated into one day summary.

## v0.7 physical test completed

Physical validation was confirmed by the user on 2026-08-30 using the corrected v0.7 build based on v0.6.2.

1. Install v0.7 over v0.6.2 so existing paired buttons and saved points remain available.
2. Open `Log`, tap `START FISHING DAY`, then verify the active state also appears on Home.
3. Save one Catch, one Waypoint and one Tackle change using Flic 2 or the Device test controls.
4. Return to `Log` and confirm the three counters and event list update.
5. Finish the fishing day and confirm the session remains on its marked calendar date.
6. Close and reopen Fiskentra, select that date and confirm the journal remains available.

## v0.8 implementation

- Open-Meteo current conditions are captured by GPS coordinate without embedding an API key.
- Each weather snapshot stores observation time, temperature, apparent temperature, humidity, precipitation, pressure, wind speed/direction, WMO code, timezone and provider.
- New points are always stored locally before weather lookup or Supabase sync.
- Foreground and background Flic capture use the same enrichment flow without blocking the button acknowledgement.
- A 15-minute, 5 km local cache prevents rapid Flic actions from making duplicate weather requests and can enrich points during a short connectivity loss.
- Saved point cards, selected map points and fishing-log events show their recorded weather.
- Missing weather can be added or refreshed from Saved.
- Fishing-day sessions and the local trip track retain weather at start and finish.
- Existing v0.7 points, sessions and tracks remain readable because all weather fields are optional.
- Supabase stores a structured optional `weather jsonb` object; the production migration is applied, while v0.8 still retains a compatibility retry without weather.
- Explore now has adjacent Map and Weather pages with visible tabs and horizontal swipe navigation; map-to-weather swipe starts at the right edge so ordinary map panning remains available.
- The Weather page shows current conditions and seven daily forecasts, cached for 30 minutes within 10 km and available from the last cache when offline.
- The user can select Pike, Perch, Zander, Trout or Carp. A documented air-temperature, wind and precipitation heuristic produces an indicative score and reason, not a catch guarantee.
- Fishing-calendar cells show the icon and temperature from the session's saved observed weather. Forecast data is never substituted for historical observations.

## v0.8 physical test gate

1. Install v0.8 over v0.7 without clearing app data.
2. With GPS and internet enabled, save a point and confirm a weather summary appears in Saved and on the selected map point.
3. Start and finish a fishing day and trip track; confirm start/finish conditions persist after restarting Fiskentra.
4. Disable internet and test all three Flic actions; point capture and `Saved locally · offline` must remain correct whether cached weather is present or not.
5. Restore internet, add weather to a point that has none, then sync pending local points.
6. Confirm older v0.7 points and fishing journals still open normally.
7. From Map, use the `WEATHER` tab and the left/right swipe gestures; verify the seven-day forecast and return to the interactive map.
8. Change target fish and confirm each forecast card updates its fishing score and explanation.
9. Start a fishing day online, wait for its weather, and confirm the journal calendar cell retains the observed weather after restarting Fiskentra.

## v0.9 implementation

- Every `Catch` point can hold species, length in centimetres, weight in kilograms, lure/bait, notes and released/kept status.
- Existing points remain readable because catch details are optional.
- Saved, selected-map and fishing-log event cards show the catch summary.
- Catch photos use Android's document picker and are copied into Fiskentra's private app storage for reliable offline access.
- Photos can be changed or removed and are intentionally not sent as device file paths to Supabase.
- The existing Supabase row is upserted by its stable point ID, so editing details does not create duplicates.
- `catch_details jsonb`, its object constraint, UPDATE grant and device-header RLS policy are applied in production.
- A real anonymous Data API test completed with HTTP 201 insert, HTTP 200 upsert and HTTP 204 cleanup delete.

## v0.9.1 physical test gate

1. Install v0.9.1 over v0.8 or v0.9 without clearing app data.
2. Create a Catch with Flic 2, open Saved and add all catch-detail fields.
3. Add a photo, restart Fiskentra, then change and remove the photo.
4. Confirm the catch summary is visible in Saved, Map and the fishing-day Log.
5. Edit a cloud-synced catch and confirm Supabase keeps one row and updates `catch_details`.
6. Repeat an edit offline, restore connectivity and use `SYNC LOCAL POINTS`.
7. Retry points that failed in v0.9 with HTTP 401 and confirm they become `Synced to cloud` without being recreated locally.

## v0.10 implementation

- `PointSyncQueue` is initialized at process start and shared by MainActivity and the foreground Flic service.
- Android's validated-network callback automatically retries persisted unsynced points after connectivity returns.
- Uploads are serialized, and one point is attempted only once per queue run.
- A newer edit made during an upload remains pending and is uploaded again after the older request finishes.
- Cloud delete is placed on the same remote executor after any active upload, preventing the upload from recreating a deleted row.
- Existing v0.6-v0.9.1 sync states remain readable; interrupted `syncing` states older than 20 seconds recover to the retry queue and interrupted deletes become retryable.
- No database migration or broader Supabase grant is required.

## v0.10 physical test completed

The user confirmed the v0.10 offline queue and automatic recovery flow on a physical Android phone on 2026-08-30.

1. Install v0.10 over v0.9.1 without clearing app data.
2. Save three different Flic points offline and confirm all three remain local with automatic retry queued.
3. Background Fiskentra, restore internet and verify all three sync without pressing `SYNC LOCAL POINTS`.
4. Edit one Catch twice during sync and verify one Supabase row contains the latest details.
5. Delete a point while another upload is running and verify the deleted row does not reappear.
6. Restart the app with pending points and confirm the persisted queue resumes automatically.

## v0.11 implementation

- Replaced the deprecated `outdoor-v2` style with MapTiler `outdoor-v4`.
- Added selectable `hybrid-v4`, `topo-v4` and `ocean-v4` base layers alongside Outdoor.
- The chosen layer is stored locally and restored after app restart.
- GPS, trip track, saved markers, collision spreading and selected-point highlighting remain Fiskentra overlays above every base layer.
- The Map page reports layer loading, success and failure without displaying request URLs or the MapTiler key.
- Ocean is described accurately as marine bathymetry; it does not promise depth data for inland lakes.

## v0.11 physical test gate

1. Install v0.11 over v0.10 without uninstalling or clearing data.
2. Switch through Outdoor, Satellite, Topographic and Ocean and confirm each reaches its ready state.
3. Confirm the live GPS dot, existing saved markers and active trip track remain visible on all four layers.
4. Open a saved point on Map, switch layers and confirm the point stays centered and highlighted.
5. Restart Fiskentra and confirm the last selected layer is restored.
6. Test without internet and confirm the layer status reports failure while local point saving and Flic actions continue normally.

## v0.12.1 implementation

- Added an optional Profile destination; authentication never gates Flic, GPS, Saved, Map or the fishing journal.
- Replaced temporary auth dialogs with dedicated Sign Up, Sign In and password-recovery forms.
- Email/password sign-up handles confirmation, resend and app deep-link return with safe user-facing errors.
- Password recovery opens a verified in-app new-password form.
- A valid access/refresh-token session is restored on launch and refreshed through Supabase Auth when needed.
- Passwords are never persisted. Session JSON is encrypted with AES-GCM using a non-exportable Android Keystore key.
- Sign-out attempts to revoke the Supabase session and always clears the encrypted local session, including offline use.
- Display names are stored in `public.profiles`, not trusted JWT user metadata, and can be edited from the Profile screen.
- Migration `20260831121112_add_private_user_profiles` created the profiles table with owner-only SELECT, INSERT and UPDATE policies.
- Migration `20260831153334_repair_profiles_primary_key` removed an accidental empty `Email` array column and restored `profiles.id` as the primary key without deleting the existing profile row.
- Migration `20260831163827_optimize_saved_points_owner_policy_lookup` removes the remaining Supabase performance-advisor warnings without changing device ownership rules.
- Anonymous Data API access to profiles returns HTTP 401. Security Advisor reports only the Pro-plan leaked-password-protection recommendation.
- Android system-bar insets prevent the title and bottom navigation from overlapping status/navigation controls; five primary tabs replace the crowded six-tab layout, with Device still reachable from Home.
- Existing saved points stay device-owned in v0.12, avoiding any silent ownership or data migration during sign-in.

## v0.12.1 physical test gate

1. Add `com.fiskentra.app://auth/callback` to Supabase Auth Redirect URLs, then install v0.12.1 over v0.11/v0.12 without clearing app data.
2. Verify all field features still work in local mode without creating an account.
3. Create an email/password account and confirm the email returns directly to Fiskentra.
4. Edit the display name and restart Fiskentra; the same account and profile should be restored.
5. Disable internet, reopen Profile and save all three Flic actions; the profile remains locally available and points remain local-first.
6. Restore internet and confirm the existing automatic point-sync behavior is unchanged.
7. Sign out and verify local points and journal data remain, while Profile returns to local mode.
8. Request a password reset, open the newest email and set a new password in Fiskentra.

## v0.13 implementation

- Added a Settings screen reachable from Profile in both local mode and signed-in mode.
- Metric remains the default; Imperial changes displayed weather, catch summaries and catch-entry fields while canonical local/cloud storage stays in centimetres, kilograms and Celsius.
- Explore can default to Map or Weather when opened from another bottom tab. Opening a saved point always overrides the preference and opens the map itself.
- Outdoor, Satellite, Topographic and Ocean can be selected from Settings using the same persisted map-layer preference as Explore.
- Pike, Perch, Zander, Trout and Carp can be selected as the default fishing-outlook species using the existing weather preference.
- Delete confirmation remains enabled by default and can be disabled explicitly. Failed cloud deletion still preserves the local point.
- Settings shows local saved-point and pending-sync counts and exposes the existing safe sync action without adding a destructive clear-data command.
- All settings remain local to the phone and work without an account or internet connection.

## v0.13 physical test gate

1. Install v0.13 over v0.12.1 without uninstalling or clearing data; confirm existing Flic pairing, points, journal and account session remain.
2. Open Profile → Settings in local mode and signed-in mode.
3. Switch Metric to Imperial and verify Weather, forecast cards, calendar temperatures and catch summaries show °F, mph, inches and pounds.
4. Edit an existing catch in Imperial, switch back to Metric and confirm the converted value is unchanged rather than duplicated or corrupted.
5. Select Weather as the Explore start page, leave Explore, then reopen it from another tab. Open a saved point and confirm it still opens Map.
6. Change the default map layer and target fish, restart Fiskentra and confirm both choices persist.
7. Disable delete confirmation, delete a disposable point, then re-enable confirmation and verify the dialog returns.
8. Create a point offline, confirm Settings reports one pending point, restore internet and use Sync Now.

## v0.14 implementation

- A clean installation now opens a four-step quick start before Android permission dialogs.
- The welcome step explains the GPS, journal, weather and local-first field workflow.
- The permission step explains Location, Nearby devices and Notifications individually, shows their current Android state and requests only permissions that are still missing.
- The Flic 2 step documents the production mapping: single press Waypoint, double press Catch and hold Tackle change, including offline queue behavior.
- The final step keeps account creation optional and offers either Map or direct Device setup.
- Existing installations with saved local state, an account, Flic pairing, track, journal or cloud identity are migrated as onboarding-complete and open Map normally.
- Quick Start can be replayed from Profile → Settings without resetting preferences, pairing, account session, journal or saved points.
- Completing or skipping onboarding persists locally and does not depend on Supabase or internet access.

## v0.14 physical test gate

1. Install over the previous version without uninstalling or clearing data; confirm Map opens normally and all existing data remains.
2. Open Profile → Settings → View Quick Start and verify Back, Continue, Close and all four progress states.
3. Open the permission step and confirm the three status rows match Android permissions; use Allow Field Access and deny one permission to confirm onboarding can still continue.
4. Confirm the Flic action mapping and offline explanation are accurate.
5. Finish on Map, reopen Quick Start, then finish on Device and confirm the existing button remains paired.
6. Clear app data or use a clean test installation and confirm onboarding appears before system permission prompts.
7. Complete or Skip, restart Fiskentra and confirm onboarding does not appear again automatically.

## v0.15 implementation

- Added a Closed Beta Center reachable from Profile → Settings without changing the five primary navigation tabs.
- Readiness checks cover precise location, Nearby devices, notifications, Flic pairing, the screen-off foreground service, cloud reachability and pending sync.
- Recheck runs the existing safe pending-point queue and performs a fresh lightweight Supabase health request.
- The support report includes only app/build version, Android/device model, locale, boolean feature states and aggregate local counts.
- Coordinates, notes, catch details, account email, credentials, session tokens, API keys and the per-install device identifier are explicitly excluded.
- Reports are never uploaded automatically; the tester must tap Share Beta Report and choose a destination in Android's share sheet.
- The page documents beta limitations, local-first safety and the Android Force Stop restriction for background Flic capture.
- No analytics SDK, crash uploader, storage permission or new Supabase table was added.

## v0.15 tester gate

1. Install v0.15 over v0.14 without uninstalling or clearing data and verify all existing local/account/Flic state remains.
2. Compare all seven Beta Center checks with the actual Android permission, Flic, service, cloud and sync state.
3. Test Recheck with internet disabled and restored, including one point saved offline.
4. Inspect the shared report before sending and verify no private field content, coordinates, account identity or secrets appear.
5. Test single, double and hold with the screen locked, then confirm the service and point counts update after returning to Fiskentra.
6. Verify Settings, Quick Start, local mode and signed-in Profile remain usable.

## v0.16 implementation

- Merged the visual direction from `design/fiskentra-full-structure` into the existing native Android application without replacing working field behavior.
- Replaced the previous green theme with deep navy surfaces, electric-blue actions, thin slate borders, warm off-white text and the condensed display hierarchy used by the boards.
- Consolidated bottom navigation into Forecast / Map, Journal, Saved and Devices using Android icon assets instead of text glyphs.
- Kept Home accessible from the Fiskentra wordmark and exposed Profile/Sign in, Settings and beta tools through the Devices area.
- Added production image assets for the Flic 2 setup flow, signed-out account lake hero and Pike forecast badge; existing MapLibre maps and private catch photos remain live data.
- Added the complete English design flow: Today, detailed forecast, species forecast, trip setup, active trip, map tools, trip summary, Saved search/filter chrome, Devices/Settings, account confirmation and four-step Flic setup.
- Real GPS, Flic 2, MapLibre, weather, journal, offline storage and Supabase actions remain functional. SOS, GPX, Wear OS, voice guidance, Google sign-in and downloadable map packs are present as clearly labelled `Coming soon` controls.

## v0.16 physical and visual test gate

1. Install v0.16 over v0.15 and verify the existing local/account/Flic state remains intact.
2. Capture Today, detailed/species forecast, trip setup/active/summary, Map/Tools, Journal, Saved, Devices, Flic setup and account screens at the phone's native viewport.
3. Compare those captures with the corresponding English full-structure boards for typography, spacing, palette, imagery, icon alignment and copy.
4. Verify every bottom destination, the wordmark Home action, Devices → Profile/Settings, Map/Weather swipe and all primary forms.
5. Repeat offline Flic single/double/hold capture and cloud recovery to confirm the visual refactor introduced no field regression.
