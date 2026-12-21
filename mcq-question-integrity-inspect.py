from pathlib import Path
root = Path("MCQBooks/app/src/main/java/com/mcqbooks/study")
patterns = ("audit", "question", "library", "book", "study", "import")
for path in sorted(root.rglob("*.kt")):
    low = str(path).lower()
    if any(p in low for p in patterns):
        print(f"\\n===== {path} =====")
        lines = path.read_text(encoding="utf-8").splitlines()
        hits = [i for i, line in enumerate(lines) if any(s in line.lower() for s in (
            "missing_answers", "missing answer", "needs_review", "reviewflag",
            "review_flags", "option", "answerlabel", "questioncard", "bookcard",
            "TextQuestionContent", "LibraryScreen", "StudyScreen"
        ))]
        if len(lines) <= 260:
            print("\\n".join(f"{i+1}: {line}" for i, line in enumerate(lines)))
        else:
            shown = set()
            for hit in hits[:28]:
                for i in range(max(0, hit-8), min(len(lines), hit+15)):
                    shown.add(i)
            for i in sorted(shown):
                print(f"{i+1}: {lines[i]}")
