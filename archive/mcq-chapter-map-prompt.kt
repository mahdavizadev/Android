package com.mcqbooks.study.ui.library

internal const val CHAPTER_MAP_AI_PROMPT = """
You are preparing a chapter map for the Round/MCQ Books question-extraction app.

I will attach the COMPLETE book PDF. Use the PDF itself as the source of truth. Inspect its table of contents and chapter-opening pages. Count the PDF pages (physical PDF page positions, starting at 1; do not use printed page numbers). Identify every chapter that contains questions and determine the inclusive PDF page range belonging to each chapter. A chapter begins on its chapter-opening page and ends on the page immediately before the next chapter begins. Front matter before the first chapter may be left uncovered. Do not invent boundaries or question counts. Estimate/count the expected number of MCQs in each chapter from the PDF; if a count cannot be determined reliably, use your best defensible count.

Return ONLY one valid JSON object, with no Markdown fences and no prose, matching this exact schema:
{
  "schema_version": 1,
  "book_title": "Book title",
  "pdf_page_count": 420,
  "total_questions": 690,
  "chapters": [
    {
      "chapter_number": 1,
      "chapter_name": "Chapter name",
      "start_pdf_page": 12,
      "end_pdf_page": 56,
      "expected_question_count": 85,
      "first_question_number": 1,
      "last_question_number": 85
    }
  ]
}

Rules:
- Page ranges are inclusive, 1-based PDF page numbers.
- Chapter numbers must be sequential starting at 1, in the order chapters appear.
- Ranges must not overlap. Leave non-chapter front matter uncovered if needed.
- Include all chapters, not only the chapters visible in the table of contents.
- expected_question_count values must add up exactly to total_questions.
- first_question_number and last_question_number are optional; either include both or omit both for a chapter.
- Use integer values, not strings, for all numeric fields.
- Do not add, remove, or rename schema fields.
- Check that pdf_page_count is the exact number of pages in the attached PDF.
- If the PDF is scanned, inspect chapter opener pages and question numbering visually. Do not assume one printed page equals one PDF page.
"""
