from pathlib import Path
root = Path("MCQBooks/app/src/main/java")
for p in root.rglob("*.kt"):
    s = p.read_text(encoding="utf-8")
    if any(k in s.lower() for k in ("bookdetail", "bookscreen", "bookprogress", "circularprogressindicator", "progressindicator")) or ("progress" in p.name.lower() and "ui" in str(p).lower()):
        print("\\n===== CANDIDATE:", p, "=====")
        lines = s.splitlines()
        hits = [i for i, line in enumerate(lines) if any(k in line.lower() for k in ("progress", "bookdetail", "bookscreen", "circularprogressindicator"))]
        for i in hits[:18]:
            lo, hi = max(0, i-3), min(len(lines), i+7)
            print("\\n".join(f"{n+1}: {lines[n]}" for n in range(lo,hi)))
