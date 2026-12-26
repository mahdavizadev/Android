# MCQ Books

Offline Android app for studying image-based MCQ books (Persian / RTL friendly).
One question per screen, tap to reveal the answer bar exactly as printed in the book,
star questions to re-take them later. No internet permission, no accounts, no analytics.

## 1. Put the project on GitHub
Upload everything in this folder to a **private** repository, **including the hidden
`.github` folder and `.gitignore`**. Without `.github/workflows/build.yml` nothing gets built.
(On a Mac press Cmd+Shift+. in Finder to show hidden files.)

## 2. Get the APK
1. Open the repository on GitHub, then the **Actions** tab.
2. Open the latest run of **Build APK** (it starts on every push; or press **Run workflow**).
3. When it is green, scroll to **Artifacts** and download `mcq-books-debug-apk` (a zip).
4. Unzip it on your phone or computer. Inside is `app-debug.apk`.

If the run is red, open it, copy the log of the failed step and send it back to get a fix.

## 3. Install
1. Copy `app-debug.apk` to the phone (or download it there) and tap it.
2. Android asks to allow installs from this source (browser or Files app). Allow it once.
3. Install. Later builds install over the old one and **keep your stars and progress**,
   because every build is signed with the same debug key.

## 4. Import your books
Your library folder contains one folder per book, each with `book.json` and `images/`.
Copy it to the phone first (internal storage or SD card).
1. Library screen, **Import library folder**, pick the folder that contains all books
   (or use **Import one book folder** and pick a single book folder).
2. Wait for the progress bar. Keep the app open. If it is cut off, press **Resume**.
3. The images are copied into the app, so the original folder is not needed afterwards.

Importing the same book again **updates** it and keeps your stars and progress.
Books with a `format` other than 1, or a broken `book.json`, are skipped with a message.

## 5. Import Markdown directly and find missed questions
- From **Add**, choose **Import Markdown / extractor output** and select a `.md` / `.markdown` book. The app runs the bundled Persian/English MCQ extractor locally on the phone; no separate desktop extraction step is needed.
- The original Markdown, extractor manifest and validation report are kept with the imported book. Chapter and appendix counts are reported during import.
- Tap the search icon in the Library header and search for remembered Persian or English keywords. Results search the original source text, show the chapter and source line, and distinguish an extracted question from an expected question slot that the extractor did not find.
- A source-only match is shown separately rather than being presented as a verified question. The app does not invent answer keys or missing options.

## 6. Study
- **Library:** tap a book to see its chapters (questions, starred, seen, progress bar).
- **Whole book / one chapter / several chapters:** tap a row, or long-press chapters to
  select several, then **Study selected**.
- **Session options:** All / Odd / Even (the number inside the chapter), Starred only,
  Not yet seen only, In order / Shuffled. Filters combine. The count updates live.
  Shuffled sessions keep their order when you resume.
- **Study screen:** pinch or double-tap to zoom, **Show answer** reveals the answer bar and
  marks the question as seen, ★ stars it, swipe or use Previous / Next.
- **Rounds:** **Start new round** on a chapter or the whole book clears *seen* only. Stars stay.
- **Browse:** thumbnails of a chapter. Tap one to study from there, tap its ★ to toggle.
- **Clear stars:** per chapter or per book, with confirmation. Seen stays.
- **Delete** (chapter list, top right): removes a book from the phone, with confirmation.

## 7. Backup and moving phones
Settings, **Export progress** saves one JSON file with stars and seen marks of all books.
On the other phone, import the books first, then Settings, **Import progress**.
Loading a file only adds stars and seen marks; it never removes any.

## Settings
Keep screen on while studying, haptic feedback, theme (system, light, dark). Book images keep
their white background in dark mode.

## Versions
Android Gradle plugin 9.4.1, Gradle 9.6.0, JDK 17, Kotlin 2.4.10, KSP 2.3.10,
Compose BOM 2026.11.01, Room 2.8.5, Coil 3.6.3, compileSdk 37.1, targetSdk 37, minSdk 26.
All are listed in `gradle/libs.versions.toml`.

## Signing
`debug.keystore.base64` is a debug-only signing key. Keep the repository private and do not
use this key to publish the app.

## Tests
`gradle testDebugUnitTest` (also run by the workflow after the APK is uploaded): book.json
parsing, re-import merge, every session filter combination, per-chapter odd/even, new round,
clear stars, progress export/import.
