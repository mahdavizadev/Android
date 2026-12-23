# Chat C: engine and build

## Done
- Chaquopy 17.2.0 added (root + app Gradle, version catalog). Python 3.10, arm64-v8a only, `numpy==1.26.2`, `opencv-python-headless==4.5.1.48`, python source dir = default `app/src/main/python`.
- `versionCode` 5. Manifest: service (`dataSync`), FOREGROUND_SERVICE, FOREGROUND_SERVICE_DATA_SYNC, POST_NOTIFICATIONS; INTERNET still removed.
- `McqApp.kt` exactly as in the contract.
- `engine/`: `ExtractionEngine` (public API exactly as in the contract), `EngineService`, `EngineState`/`ManualCut`/`EngineTransitions`, `PageProvider`+`ProgressSink`+`CancelFlag`, `PdfPageProvider`/`PdfBookPages`/`ImageFolderPages`, `BookPages`, `DirNames`, `PageMath`.
- Workflow `mcq-books-build.yml` delivered next to the zip (not inside it).
- Tests (`src/test/.../engine`): `DirNamesTest`, `EngineTransitionsTest`, `PageMathTest`. I compiled the pure files and ran all 28 tests locally with a stub JUnit: 0 failures.

## Version choice (verified on chaquo.com and developer.android.com)
- Chaquopy 17.2.0 (2026-10-26) is the newest release. 17.0.0 added AGP 9.0 to 9.4 (17.2.0 adds 9.5), so AGP 9.4.1 works: **no downgrade of AGP, Gradle, Kotlin or KSP**.
- Python 3.10 (Chaquopy's default) is forced: in Chaquopy's repository the only OpenCV wheels for Android are `opencv-python-headless` 4.5.1.48 for cp38 and cp310 (nothing for 3.11+). Newest numpy for cp310 is 1.26.2. numpy 2.x would break this OpenCV, so numpy is pinned.
- Python 3.10 does not get the October 2024 fix for 16 KB memory-page devices for numpy (its wheel is from Dec 2023). Almost all phones use 4 KB pages and are fine. On a phone running in 16 KB mode, numpy may fail to load.

## Deviations
- **Workflow uses `actions/setup-python` 3.10** instead of the runner's own `python3`. Chaquopy requires the build Python to have the same major.minor as the app's (3.10); the runner's `python3` is 3.12 and would fail. The path goes to Gradle through env `MCQ_BUILD_PYTHON` (read in `app/build.gradle.kts`; unset = Chaquopy finds `python3.10` itself).
- `settings.gradle.kts`: `FAIL_ON_PROJECT_REPOS` changed to `PREFER_SETTINGS`, so a plugin that adds a project repository cannot break the build. Same two repositories.
- Workflow: still installs `platforms;android-37.2` as before; the project asks for compileSdk 37.1, so AGP fetches that one itself (unchanged behaviour from the earlier workflow).
- Not changed: `gradle.properties`, `debug.keystore.base64` handling, Gradle 9.6.0.

## Assumptions about other areas
- `library.registerExtractedBook(dirName, kind, sourcePath)` is called with `sourcePath` = absolute path of `source.pdf` (PDF) or of the `pages` folder (IMAGES). For a re-cut it is called again with the same `dirName` and must **merge** (stars, edits, manual questions). `attachPdf` calls it again with `PDF` for an existing book and expects it to update `sourceKind`/`sourcePath` without touching questions.
- `ExtractionEngine` does not write manual questions to the DB: `cutManual` returns a `ManualCut`; chat E must then call `library.addManualQuestion`. `ManualCut.imagePath` is relative to the book folder (as returned by Python).
- Python names: `bridge.run_book(input, library_dir, name, provider, progress, cancel)` and `bridge.cut_manual(input, book_dir, page_index, box, answer_box, provider)`, all positional. `box` arrives as a real Python `list` of floats. Pictures: provider/`None`; PDF: `PdfPageProvider` (`count()`, `name(i)` = `p0001`..., `renderPng(i, dpi)`).
- When Python is cancelled it may raise: any exception after Cancel is treated as a cancel (output deleted, state Idle).

## Behaviour notes
- One job at a time (`start` while Running is ignored). `cutManual` waits for the same lock, so it suspends until a running extraction ends.
- Output goes to `filesDir/staging/job-*/<dirName>` first and is renamed into `filesDir/library/<dirName>` only when Python succeeded (then registered). Cancel/failure deletes staging and the copied source. A re-cut keeps the old folder aside until registration works, and copies `images/m*.webp` (hand-cut questions) into the new folder. After a crash, start-up restores an aside-kept folder, empties staging and removes source folders that have no library folder.
- Picture folders are copied (non-recursive) as `pages/0001.jpg`, `0002.png`, ... in natural name order. PDF is copied as `source.pdf`. Folder name = sanitized display name, "(2)" added if taken; Persian names are kept.
- `Failed.log` = job notes + stack trace of the last error, last 3000 characters. Python's own prints go to logcat only (not captured).
- The notification is only shown if POST_NOTIFICATIONS is granted. **Nothing in my area asks for it**: whoever owns the screen that starts an import (chat D) should request it once; if never granted, jobs still run, just without a visible notification. No "done" notification is posted; the app shows `Finished`/`Failed` from `engine.state`.

## APK size (estimate, not measured here)
About **+25 to +35 MB** for the arm64 APK: CPython 3.10 runtime + stdlib (~7 MB), numpy (~5 MB wheel, larger unpacked), OpenCV 4.5.1 (~9 MB wheel). Because the libraries are stored uncompressed for direct loading, expect the upper end. The workflow now writes the real APK size into the job summary (step "APK size"); compare with the previous run.

## Double-check
- First CI run needs network for pip (PyPI + chaquo.com). If it fails on `opencv-python-headless`, the pinned version is the only one offered for cp310.
- `bridge.py` must live in `app/src/main/python` (owned by the extractor chat) or startup fails with "No module named bridge".
- Chaquopy's Kotlin DSL (`chaquopy { defaultConfig { version = ...; pip { install(...) } } }`) and `ndk { abiFilters += ... }` are used as in its docs; if Gradle complains there, that block is the place.
