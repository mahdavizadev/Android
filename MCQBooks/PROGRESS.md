# MCQ Books — build progress

## Source baseline
- Source: the user's uploaded `MCQ Books.rar` received in this chat on December 15, 2026.
- The archive was extracted and its project structure verified; it contains the MCQ Books Android app.
- Application ID: `com.mcqbooks.study`.
- The build uses this uploaded source archive, not the unrelated Round/ResidencyTracker ZIP.

## GitHub build
- Repository: `mahdavizadev/Android`.
- Branch / PR: `mcq-books/update-from-chat-2026-12-15` / PR #61 (not merged).
- Build commit: `fd62bd01d58d29b084aa77590260132124d8f745`.
- Workflow: `.github/workflows/mcq-books-build.yml`.
- Run: [49493740477](https://github.com/mahdavizadev/Android/actions/runs/49493740477).
- Environment: JDK 17, Python 3.10, Gradle 9.6.0, Android SDK platform 37.2 and build-tools 37.0.0.
- The workflow extracts the uploaded RAR using 7-Zip, applies the small compile/ID corrections described below, builds, runs unit tests, checks APK identity, and only then uploads the APK.

## Build fixes applied during CI
- Removed the invalid top-level import of `matchParentSize`; the BoxScope modifier call remains.
- Qualified three `AnimatedVisibility` calls with the surrounding Row receiver to resolve Compose overload selection.
- Corrected manual question IDs to the expected `m####_#_####` format and updated the ID parser to accept both `m` and `p` prefixes. This fixed the corresponding ID and numbering unit tests.
- These fixes are applied in the CI extraction step; the original uploaded RAR is preserved unchanged in the repository.

## Verification
- APK assembly: PASS.
- Unit tests: PASS.
- APK identity check: PASS — package `com.mcqbooks.study`, label `MCQ Books`.
- Artifact: `MCQ-Books-updated-debug-APK`, artifact ID `16857311525`, SHA-256 `3ba054ac277530d47e709378a31f753ce274b249ae3797b01e4d6cabfcd60ea7`.
- Artifact expires January 14, 2027.

## Not verified
- Installation and upgrade over an existing installation on the user's phone.
- Runtime behavior on a physical Android device.
- PR #61 has not been merged; the user retains merge approval.
