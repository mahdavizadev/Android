# MCQ Books — build progress

## Source baseline
- Source: the user's uploaded `MCQ Books.rar` in the December 15, 2026 chat.
- Extracted project contains 126 files; archive integrity was checked after packaging.
- Package/application ID in source: `com.mcqbooks.study`.
- The source includes Room v3 with explicit 2→3 migration, format-2 question IDs/order, manual page cutting, PDF/image extraction through Chaquopy, and the chapter/page repair UI.

## CI setup
- Branch: `mcq-books/update-from-chat-2026-12-15`, created from latest `main` at `cc878f6859eab6ee5f4da140fdd6c7073fa681db`.
- A dedicated workflow builds the exact uploaded source ZIP with JDK 17, Python 3.10, Gradle 9.6.0, Android SDK 37.2/build-tools 37.0.0.
- Build and unit tests are required before the APK artifact is uploaded; the workflow checks the APK package and label.

## Pending
- The generated source ZIP is ready, but the GitHub connector cannot transfer a binary from this chat's local file storage into the repository.
- Upload `mcq-books-updated-source.zip` to the branch root using the direct upload URL below. That push starts the build automatically.
- APK remains unverified until the workflow from this branch succeeds and its artifact is checked.

## Verification still required
- CI compile and unit tests.
- APK package name and displayed app label.
- APK artifact from the exact source commit.
- On-device upgrade/install compatibility and actual UI behavior cannot be verified in CI.
