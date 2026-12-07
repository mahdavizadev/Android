You are building a complete Android app in this repository. I am not a programmer and I will not write, edit or upload any files myself. You create every file, commit everything and open the pull requests. My only actions are approving your plan, merging your PR, and installing the APK on my phone.

== FIRST TASK ==
1. Save this entire message verbatim as AGENTS.md in the repository root. It is the project spec for all future tasks.
2. Create PROGRESS.md with phase status, key decisions and known issues. Update it at the end of every task.
3. Implement Phase 0 (see PHASES at the end).

== WORKING RULES (every task) ==
- Each task implements the next unfinished phase in PROGRESS.md, unless I ask for a specific fix. If a phase is too large for one task, split it (e.g. 3a, 3b), finish one part completely, and record the rest in PROGRESS.md.
- Verify the build before submitting. Preferably build in your own environment: install JDK 17 and the Android SDK command-line tools (platform 35 and a matching build-tools version), then run the debug build. If you can't, rely on the GitHub Actions run on your PR and fix any failure. Never submit code you know doesn't compile.
- Every package declaration must match its folder path. Keep dependency versions stable and mutually compatible. Don't add libraries beyond this spec without explaining why in the PR description.
- The PR description must be a plain-language summary for a non-programmer, plus exact steps to test the new features on the phone.
- If something in this spec is technically wrong or a clearly better approach exists, choose the safer option and explain it in the PR description and PROGRESS.md.
- When I report a crash or bug, I'll paste the in-app crash report or log. Find the root cause, fix it, and note it in PROGRESS.md.

== THE APP ==
Name: BatchGrab. Package: com.batchgrab.app
Purpose: a personal batch video downloader, like a download manager with a link grabber. I paste the URL of a site's search-results page (e.g. a keyword search showing 60 videos across 5 pages). The app crawls every results page, lists all videos with thumbnails, I select some or all, and it downloads them in a queue at my default quality. It uses yt-dlp (via the youtubedl-android library) for extraction and downloading, and ffmpeg for merging. Personal use only: no DRM or paywall circumvention.

User flow:
1. Home: paste a URL (or share a URL from the browser into the app), tap "Grab".
2. Results: videos appear live as pages are crawled ("Page 3 · 36 videos", with a Stop button). Each row has a thumbnail, title, duration if found, and a checkbox. Buttons: Select all / None / Invert, plus the selected count. "Download selected" opens a small sheet with the quality preselected from settings; confirming adds the videos to the queue.
3. Queue: each task shows title, status, progress %, and ETA. Actions: Pause, Resume, Cancel, Retry, View log (copyable). Global Pause all / Resume all.
4. Settings (see below).

== TECH STACK & BUILD CONFIG ==
- Kotlin, Jetpack Compose (Material 3, dark mode, dynamic color), single activity, Navigation Compose, coroutines/Flow, ViewModels.
- Gradle Kotlin DSL. Use AGP 8.x (not 9.x) with the Gradle version it requires, Kotlin 2.x with the "org.jetbrains.kotlin.plugin.compose" plugin (same version as Kotlin), the Compose BOM, and JDK 17. Include a properly generated Gradle wrapper (gradlew plus gradle-wrapper.jar).
- compileSdk 35, targetSdk 35, minSdk 29. If a library version needs a higher compileSdk, use an older version of that library.
- abiFilters: arm64-v8a only (smaller APK, faster builds).
- Dependencies: youtubedl-android "io.github.junkfood02.youtubedl-android:library" and ":ffmpeg" (same version for both; use a recent version from the README at github.com/yausername/youtubedl-android), OkHttp, Jsoup, Coil 2 (io.coil-kt:coil-compose:2.7.0), DataStore Preferences, kotlinx.serialization JSON, androidx.documentfile, Navigation Compose, lifecycle-viewmodel-compose.
- No Hilt, no kapt, no KSP, no Room. Use manual dependency injection with one AppContainer created in the Application class. Persist the download queue as a JSON file with kotlinx.serialization. (Annotation processors frequently break builds, so avoid them.)
- youtubedl-android requires android:extractNativeLibs="true" on the manifest's application tag, and packaging { jniLibs { useLegacyPackaging = true } } in app/build.gradle.kts.
- Launcher icon: an adaptive icon built from XML vectors (mipmap-anydpi-v26). UI strings can be hardcoded in Kotlin; only app_name needs to be in strings.xml.
- Debug builds only, no minify.
- Signing: in Phase 0, generate app/debug.keystore with keytool (store password "android", alias "androiddebugkey", key password "android", RSA 2048, validity 10000 days) and commit it. The debug signing config uses it, so every build has the same signature and new versions install over old ones. If you cannot create binary files, add a CI step that generates and commits the keystore when it's missing.

== BUILD PIPELINE (GitHub Actions) ==
- .github/workflows/build.yml: triggered by pushes to main, pull requests and workflow_dispatch, with a concurrency group per branch and cancel-in-progress. Steps: checkout, setup-java (temurin 17), Gradle caching, build the debug APK with --stacktrace, upload the APK as an artifact.
- On pushes to main only: publish the APK to a GitHub pre-release with the tag "latest-debug", replacing the previous one. Use the preinstalled gh CLI: delete the old latest-debug release and tag if they exist, then create a new one for the current commit with the APK attached. The workflow needs "contents: write" permission.
- README.md: a short line telling me to download the APK from the "latest-debug" release on the Releases page.

== ENGINE (yt-dlp) ==
- In Application.onCreate, on a background thread, initialize YoutubeDL and FFmpeg. Expose the engine state (Initializing / Ready / Error(message)) as a StateFlow. The UI shows "Preparing engine…" until ready, or the error text if init fails.
- Settings has an "Update yt-dlp" button (stable channel) showing the current version and the update result. On first run, show a hint to update, since the bundled yt-dlp may be outdated.
- Each download runs a YoutubeDLRequest for the video page URL, with processId = task id (used for pause/cancel via destroyProcessById) and a progress callback. Throttle progress updates to at most 2 per second.
- Options per download:
  - Video quality: -f "bv*+ba/b" plus -S with a resolution cap, e.g. -S "res:720,ext:mp4:m4a" (best up to 720p, or the smallest available if nothing is at or below 720p). "Best" has no res cap. If "Prefer H.264" is on, add vcodec:h264 after res. Audio only: -f "ba/b" with -x (keep the original audio format, or convert to MP3 if that setting is on).
  - Also: --merge-output-format mp4 (video modes only), --no-playlist, --retries 10, --fragment-retries 10, --concurrent-fragments 4, --no-mtime, --referer <the search page URL>.
  - -o "<tempRoot>/<taskId>/%(title).150B [%(id)s].%(ext)s" with tempRoot = context.getExternalFilesDir("tmp"). One folder per task means pausing (killing the process) and resuming (re-running the identical request) continues the .part file.
  - After success, the final file is the largest file in the task folder that isn't .part/.ytdl/temp. Copy it to the save location (see Storage), delete the task folder, and mark the task DONE.
- Keep the last 100 output lines of each task as its log. On failure, store the error and the log, and show a friendly message (e.g. "Unsupported URL" → "yt-dlp can't extract videos from this site's pages. Try updating yt-dlp.").

== CRAWLER ==
Input: a results-page URL. Output: a Flow of VideoItem(pageUrl, title, thumbnailUrl?, duration?) emitted page by page, deduplicated by normalized absolute URL (fragment removed).
Strategy, in order:
1. Site rule: if a rule exists for the domain (built-in or user-defined), use its CSS selectors.
2. yt-dlp flat playlist: run yt-dlp with --flat-playlist -J --playlist-end 500 on the URL (60 s timeout). If it returns at least 2 entries, use them (link = webpage_url, else url if it starts with http; plus title, thumbnail, duration) and skip HTML crawling.
3. Generic HTML heuristic (OkHttp + Jsoup):
  - Fetch with a mobile Chrome User-Agent, a cookie jar, redirects enabled, and timeouts of 15 s connect / 30 s read.
  - Collect all a[href] links on the same host (ignoring a leading "www." or "m."). Ignore obvious non-video links: login, signup, register, tag(s), category, channel, user, profile, search, sort, javascript:, mailto:.
  - Give each link a pattern signature: its path with numeric IDs, hashes and slugs replaced by placeholders (e.g. /video/123/my-title → /video/{id}/{slug}). Score each pattern group: links containing an img count most, then paths with words like video, watch, v, embed, view, or a ?v= / ?id= parameter, then group size. The highest-scoring group with at least 3 links is the video grid.
  - For each item: title from the title attribute, img alt, or link text; thumbnail from img src / data-src / data-original / data-lazy-src / the first srcset URL (made absolute); duration from nearby text matching h:mm:ss or m:ss.
  - Pagination, tried in order: link[rel=next] or a[rel=next]; a link whose text, aria-label or class means "next" ("Next", "›", "»", ">"); a page number in the URL (query params page, p, pg, pagenum, or a /page/N/ path segment), incremented by one.
  - Stop when a page adds no new videos, the max page count (setting) is reached, 500 items are found, a page URL repeats, or an HTTP error occurs. On an error, keep what was found and show the error.
  - Wait the configured delay between pages (default 1000 ms).
4. WebView fallback (Phase 5): if the generic heuristic finds 0 videos, offer "Try with browser rendering": load the page in an off-screen WebView with JavaScript enabled, wait for load plus 3 s, read document.documentElement.outerHTML, and run the same parser. Navigate the same WebView for next pages.
Site rules: SiteRule(domain, itemSelector, linkSelector?, titleSelector?, thumbSelector?, durationSelector?, nextPageSelector?). Settings has an editor to add/edit/delete rules, stored as JSON. The Results screen has a debug action "Share page HTML" that sends page 1's HTML as a .txt file through the share sheet.

== DOWNLOAD QUEUE & BACKGROUND ==
- DownloadTask(id, pageUrl, title, thumbnailUrl, referer, qualityPreset, status, progress, eta, errorMessage, log, outputUri, createdAt). Status: QUEUED, RUNNING, PAUSED, DONE, FAILED, CANCELED.
- QueueRepository holds tasks in a StateFlow and persists them to a JSON file, written atomically (temp file then rename) and guarded by a Mutex.
- DownloadService: a foreground service with foregroundServiceType="dataSync". It runs QUEUED tasks through a Semaphore sized to "max parallel downloads" (setting, default 2), holds a partial WakeLock and a WifiLock while working, and stops itself when nothing is queued or running. Start it only from a user action while the app is in the foreground (Android 12+ rule). Implement onTimeout (Android 15 dataSync time limit) to pause running tasks and stop.
- Notifications: one ongoing notification with overall progress ("2 running · 5 queued · 43%") and a Pause all action, plus a completion notification when the queue empties. Request POST_NOTIFICATIONS at runtime on Android 13+.
- On app start, tasks left RUNNING (the process was killed) become QUEUED, and Home shows a banner "N downloads pending — Resume".
- Manifest permissions: INTERNET, POST_NOTIFICATIONS, FOREGROUND_SERVICE, FOREGROUND_SERVICE_DATA_SYNC, WAKE_LOCK, ACCESS_WIFI_STATE. No storage permissions.

== STORAGE ==
Save location setting:
- Downloads (default): MediaStore.Downloads, RELATIVE_PATH "Download/BatchGrab".
- Movies: MediaStore.Video, "Movies/BatchGrab" (shows in gallery apps). Audio-only files go to MediaStore.Audio "Music/BatchGrab" instead, since Movies rejects audio MIME types.
- Custom folder: chosen with ACTION_OPEN_DOCUMENT_TREE, with a persisted URI permission, written via DocumentFile.
Use IS_PENDING while copying, set the MIME type from the file extension, and let MediaStore handle name conflicts.

== SETTINGS (DataStore) ==
Default quality (Best, 2160p, 1440p, 1080p, 720p, 480p, 360p, Audio only; default 1080p), Prefer H.264 (default on), max parallel downloads (1–5), max pages to crawl (default 10), delay between pages, save location, convert audio to MP3, User-Agent override, site rules editor, Update yt-dlp + current version.

== DEBUGGING AIDS (required from Phase 0) ==
I can't see Logcat, so:
- Global crash handler: Thread.setDefaultUncaughtExceptionHandler saves the stack trace plus the app and Android versions to a file. On the next launch, show a dialog "The app crashed last time" with Copy and Dismiss buttons.
- Every task log has a Copy button. Crawl errors show the URL and the exception message, with a Copy button.
- Show the app version and build commit (from CI) at the bottom of Settings, so I can tell which build I'm running.

== OTHER ==
- Share target: MainActivity accepts ACTION_SEND text/plain, extracts the first URL, and opens Home with it filled in.
- Long-press a result to open it in the browser.
- Keep the UI simple and functional. Correctness over polish.

== PHASES (each must build and be testable on its own) ==
Phase 0 — Foundation: Gradle setup with wrapper, manifest, adaptive icon, theme, MainActivity with a simple screen showing the app version, crash handler, debug keystore, build workflow with the latest-debug release, README, AGENTS.md, PROGRESS.md. Goal: the APK from the latest-debug release installs and opens.
Phase 1 — Engine: Application init with engine state; a Home screen with a URL field, quality dropdown and a Download button for ONE video URL, showing progress and the log; saving to Download/BatchGrab; the Update yt-dlp button. Goal: one real video downloads and appears in the folder.
Phase 2 — Settings: the DataStore settings screen, the quality → yt-dlp options mapping, and navigation between screens.
Phase 3 — Crawler + Results: the yt-dlp flat-playlist attempt, the generic HTML crawler with pagination, and the live Results screen with selection. "Download selected" downloads videos one by one in the foreground for now.
Phase 4 — Queue: the persistent queue, DownloadService, parallel downloads, notifications, pause/resume/cancel/retry, recovery after process death, and the Queue screen.
Phase 5 — Extras: share target, Movies and custom folder locations, the site rules editor, "Share page HTML", the WebView fallback, and the MP3 option.

Start now with the FIRST TASK.