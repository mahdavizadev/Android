# Chat A: data layer notes

## Done
- Room v3 + explicit Migration(2,3) (non-destructive; sortKey = position, origin 'auto', removed 0). New entity ChapterMetaEntity, ChapterMetaDao.
- BookParser reads format 1 and 2 (unknown fields ignored). ParsedQuestion/ParsedBook only gained defaulted fields.
- mergeBook() (id, then legacyId matching; manual untouched; absent auto -> removed in format 2). mergeQuestions() kept with its old signature (format 1 behaviour).
- repo/: Models.kt, Ids.kt, Renumber.kt, BookStore.kt (single write path), LibraryRepository.kt, LibraryRepositoryImpl.kt.
- BookImporter now ends in LibraryRepositoryImpl.registerExtractedBook(dirName, NONE, null); also copies chapter preview images.
- Existing DAO queries forBook/observeForBook/observeSummaries/Session helpers ignore removed rows. New DAO methods are additive (allForBook, observeAllForBook, removedRows, ...).
- Backup keeps "format": 1 and adds optional per-book "removed", "actualCounts", "forcedVerified". Import only adds (soft-removes, fills empty totals, switches verified on).
- Tests: IdsTest, NumberingTest (new); BookParserTest, QuestionMergeTest, ProgressTest (extended; format-2 "unsupported" test now uses format 3).

## Assumptions
- books.pagesJson = JSON array of {"name","chapter"}; chapters.page is stored as firstPage as given.
- Format-1 book: numbers from book.json are kept until something is removed/added; then the full renumber applies.
- Chapter of a format-2 question comes from pages[page].chapter, else the "chapter" field.
- A question that was auto-removed because it was absent stays removed if it reappears (contract: keep removed); the user can restore it.
- A legacy-id match re-keys the row: new row gets the progress, old row id is deleted (session_state ids fall back to index).
- registerExtractedBook updates books.dirName to the given folder; sourceKind NONE never downgrades an existing source.
- Manual questions are not part of the backup file (no source to rebuild them).
- Session.kt: only added removed filters. Strings: data_msg_bad_format replaces msg_bad_format in BookImporter.

## Double-check
- Compile (I could not): Room query with `(:includeRemoved = 1 OR removed = 0)`, JsonObject builders in Progress.kt.
- Migration SQL vs entity defaults (Room schema validation at first launch on an existing v2 DB).
- Callers of QuestionDao.forBook that need removed rows must use allForBook.
