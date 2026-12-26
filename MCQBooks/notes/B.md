# Chat B: Python extractor (notes)

## Done
- `app/src/main/python/extract.py` (changed): book.json FORMAT 2, new ids `p{page:04d}_{col}_{y:04d}`
  (page/col/top of the first kept piece, per-mille), `legacy_id` (old chNN_qNNN), `origin:"auto"`,
  `pages[]` (name + chapter, chapter 0 before the first opener), `chapters{}` (preview webp = top of the
  opener page down to the Preview box, plus 0-based `page`), `skipped[]` (non-blank slivers dropped),
  `source[].page_index`. Pages now come from a Kotlin PageProvider, a PDF (desktop, fitz) or a folder.
  Progress and cancel callbacks; `Cancelled` exception on cancel. Detection logic itself is unchanged.
- `app/src/main/python/bridge.py` (new): `run_book(...)` and `cut_manual(...)` exactly as in the contract.
- `cut_manual`: id `m{page}_{col}_{y}` per the contract; box crop saved exactly as drawn; answer crop saved
  as `_a.webp`; letter found by running the book's own answer-bar detector (style read from book.json)
  on the answer box's column strip, else null.
- Tested on the sample pages (pill, boxes, pink), with a fake PageProvider returning signed Java-style bytes,
  and cancel.

## Assumptions
- `name` = book display name and folder name (only `/ \ NUL` replaced by `_`). The engine should pass an already safe dirName.
- `pages[].name` = provider.name(i) (or file name for folders). `chapters[n].page` and `page_index` are 0-based.
- A re-cut into an existing folder deletes stale automatic images only after the new book.json is written;
  files starting with `m` (manual cuts) are never deleted.
- `progress.onProgress(page, total, questions)`: page is 1-based, called after each finished page.
- No review.html on the phone (desktop CLI still writes it).

## Double-check
- Chaquopy: `renderPng` byte[] is read with `bytes(arr)`, falling back to masking signed values.
- opencv-python-headless wheel must include WebP (the standard wheel does).
- Existing detection quirks are untouched (e.g. some NO ANSWER flags on the sample pages).
