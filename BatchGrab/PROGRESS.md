# BatchGrab Progress

## Project rules
- BatchGrab remains a separate Android app under \`BatchGrab/\`; do not modify the Rounds app.
- Package: \`com.batchgrab.app\`; Kotlin + Jetpack Compose; min API 29; target API 35; arm64-v8a.
- The user works from an Android phone and GitHub. The assistant creates complete files, commits, pull requests, and checks CI; the user reviews, merges, and installs.
- Implement only the next unfinished phase unless the user requests a specific fix.
- Preserve the stable debug signing key and application ID so updates install over the existing app.
- Do not implement DRM or paywall circumvention.

## Phase status

### Phase 0 — Foundation
- [x] Separate app and package identity.
- [x] Compose shell, adaptive launcher icon, version/build commit display.
- [x] In-app crash report.
- [x] GitHub Actions APK build and stable debug signing key.
- [x] Merged as PR #2; successful initial APK build.

### Phase 1 — Single-video downloader
- [x] Add yt-dlp Android engine and FFmpeg integration.
- [x] Add URL input and video metadata inspection.
- [x] Add best-available and height-based quality selection.
- [x] Add single-video download with progress feedback.
- [x] Save completed videos to public \`Download/BatchGrab\` using MediaStore.
- [x] Add in-app stable yt-dlp update action.
- [ ] Verify GitHub Actions build and resolve any compilation/package issues.
- [ ] Install and test on the user's phone: analyze a supported URL, download at two qualities, confirm saved file location, test yt-dlp update.

### Phase 2 — Batch grabbing
Not started. Begin only after Phase 1 is built and tested.
