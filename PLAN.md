# Website-to-APK Builder — App Plan

Dec 25, 2026 · @1to10

## Goal

A self-service tool that turns any static website’s source files (HTML, CSS, JS, images — uploaded as a .zip) into a signed, installable Android APK, with no manual Android Studio setup. It generalizes the Lightweight APK Builder already built for PhotoWidgets: instead of wrapping one known HTML file, it accepts an arbitrary site and packages it into the same WebView-based app shell.

## User flow

1. User uploads a .zip of their site (index.html, /css, /js, /images, any other static assets).
2. Tool extracts and validates the archive — confirms an index.html exists, checks total size, rejects anything that looks unsafe.
3. User fills a short config form: app name, icon (or auto-generated default), package ID, version.
4. Tool injects the extracted site into the Android wrapper template.
5. A GitHub Actions workflow builds and signs the APK (same pattern as the existing widgetapps builds).
6. User downloads the finished, installable APK.

## Architecture: how site code becomes an app

*Diagram: A valid zip reaches a signed APK; an invalid one is rejected (zip-to-APK pipeline · 4 steps, 1 decision)*

Upload zip\
Validate & extract\
Looks valid?\
Build & sign\
Signed APK ready\
Reject with error\
yes\
no

Everything after upload runs the same way for every site — only the zip’s contents change what’s inside the wrapper.

## Handling zip uploads

- Support .zip only for v1. .rar is proprietary, needs unrar and messier licensing, and offers no real benefit over zip for this use case — skip it unless specifically requested later.
- Require an index.html at the archive root (or let the user point to its path if nested one folder deep).
- Sanitize every extracted path before writing to disk, to block zip-slip (entries like ../../ escaping the target folder).
- Cap upload size (e.g. 50–100 MB) and reject video-heavy or oversized sites up front with a clear message.
- Extract into the Android project’s local assets folder (assets/www/) as the single source of truth for that build.

## Making arbitrary site code actually work in a WebView

- Run a tiny embedded local HTTP server inside the app (e.g. NanoHTTPD) and load from http://localhost instead of file:// — fixes the most common breakage: absolute paths like /css/style.css, fetch() calls, and CORS-sensitive requests that assume a real server.
- Add a thin JavaScript bridge for native features the site’s JS might call: camera, geolocation, file downloads, share sheet, push notifications. Start with the most commonly needed ones, add more as real sites surface the need.
- Intercept target="\_blank" links and window.open() so they open inside the app (or in the system browser) instead of silently failing, which is WebView’s default behavior.
- Make clear in the tool (and to end users) that this only works for static sites — a site with a real backend/server-side API won’t function once bundled, since there’s no server to call.
- Run a basic smoke check after each build: load the index page, confirm no blank screen / fatal JS error, before handing back the APK.

## Customization options

| Field | Required | Default |
| --- | --- | --- |
| App name | Yes | Taken from the zip’s folder/site title |
| Icon | No | Generic placeholder icon |
| Package ID | Yes | Auto-generated reverse-domain, editable |
| Version code/name | No | Auto-incremented per build |
| Orientation | No | Unlocked (follows device) |
| Permissions | No | None added unless the JS bridge needs them |

## Build and signing pipeline

Reuses the pattern already working for widgetapps (github.com/1to10fr/widgetapps): builds happen on GitHub, not on a local machine with Android Studio.

1. The uploaded zip (plus the config form’s values) triggers a GitHub Actions workflow, passed in as a workflow artifact or commit payload.
2. The workflow drops the extracted site into the Android project’s assets folder and writes the config values (name, package ID, version) into the manifest/build files.
3. Gradle runs assembleRelease.
4. The APK is signed using a keystore stored as an encrypted GitHub secret (never committed to the repo).
5. The signed APK is attached to a GitHub Release, same as the existing build-apk.yml / release.yml workflows, and the download link is handed back to the user.

## MVP scope vs. later phases

| Phase | Scope |
| --- | --- |
| MVP | Zip upload, config form (name/icon/package ID), GitHub Actions build, download signed APK |
| Phase 2 | Embedded local HTTP server for robust arbitrary-site support, JS bridge for common native APIs, build history |
| Phase 3 | Auto-publish to Google Play, icon generator, push notification support |

## Risks and edge cases

| Risk | Mitigation |
| --- | --- |
| Zip-slip / path traversal in the archive | Sanitize every extracted path; reject entries that escape the target folder |
| Oversized or media-heavy sites | Cap upload size; reject clearly oversized archives up front |
| Site expects a real backend/server-side API | Document that only static sites work; no server means no API calls |
| Keystore or signing secrets leaking | Store only as encrypted GitHub secrets, never in the repo |
| Google Play rejects it as a “repackaged website” | Add real native value (offline caching, native share, icon/splash) so it reads as an app, not a bare wrapper |

## Suggested tech stack (optimized for speed)

For the generated apps, this trades plugin convenience for raw runtime speed:

| Layer | Choice | Why it’s fastest |
| --- | --- | --- |
| Android wrapper | Plain Kotlin WebView Activity — no Capacitor, no Cordova | Thinnest possible shell around Android’s built-in WebView (same Chromium engine Chrome uses). No JS-bridge framework overhead, smaller APK, faster cold start and smoother scrolling than any hybrid framework |
| Builder’s own UI (the upload/config page) | Plain HTML/CSS + vanilla JS, no framework | Nothing to compile or ship beyond the page itself — loads instantly, fully responsive with plain CSS; a framework (React/Vue) buys nothing here since it’s just a form and a status page |
| Build and signing | GitHub Actions, reusing the build-apk.yml pattern from widgetapps | Free, already proven, no server to host or maintain |
| Local server (phase 2 only, per-site opt-in) | NanoHTTPD, added only when a site actually needs it | Keeps v1 (and most generated apps) at zero added runtime overhead |

Capacitor only earns its overhead if a later phase needs its plugin ecosystem (camera, biometrics, etc.) across many generated apps. For a static-site wrapper, it’s extra weight with no speed or design benefit — plain WebView plus a small custom JS bridge (already planned above) covers the same ground faster.
