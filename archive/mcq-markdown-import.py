#!/usr/bin/env python3
"""Apply the on-device Markdown importer, source search, and question recovery patches."""
import base64
import lzma
import re
import subprocess
from pathlib import Path, PurePosixPath

ROOT = Path("MCQBooks")
PATCH_PARTS = sorted(Path(".").glob("mcq-markdown.patch.xz.b64.*"))
if not ROOT.is_dir():
    raise SystemExit("MCQBooks source folder is missing; extract MCQ Books.rar first")
if not PATCH_PARTS:
    raise SystemExit("Markdown source patch is missing")

try:
    encoded = "".join(path.read_text(encoding="ascii").strip() for path in PATCH_PARTS)
    patch_text = lzma.decompress(base64.b64decode(encoded, validate=True)).decode("utf-8")
except Exception as exc:
    raise SystemExit(f"Could not decode Markdown source patch: {exc}")

# PROGRESS.md is maintained in the repository and may contain newer CI notes
# than the historical snapshot bundled in this source patch. Exclude only that
# documentation diff; all application/source hunks remain mandatory.
sections = re.split(r"(?=^diff --git )", patch_text, flags=re.MULTILINE)
kept_sections = []
skipped_progress = 0
for section in sections:
    header = section.splitlines()[0] if section.splitlines() else ""
    if header.startswith("diff --git ") and header.endswith(" b/PROGRESS.md"):
        skipped_progress += 1
        continue
    kept_sections.append(section)
if skipped_progress != 1:
    raise SystemExit(f"Expected exactly one PROGRESS.md patch section; found {skipped_progress}")
patch_text = "".join(kept_sections)

for line in patch_text.splitlines():
    if line.startswith(("--- ", "+++ ")):
        raw_path = line[4:].split("\t", 1)[0].split(" ", 1)[0]
        if raw_path == "/dev/null":
            continue
        path = PurePosixPath(raw_path[2:] if raw_path.startswith(("a/", "b/")) else raw_path)
        if path.is_absolute() or ".." in path.parts:
            raise SystemExit(f"Unsafe path in Markdown source patch: {raw_path}")

result = subprocess.run(
    ["patch", "-p1", "-d", str(ROOT), "--batch", "--forward"],
    input=patch_text,
    text=True,
    capture_output=True,
)
if result.returncode != 0:
    raise SystemExit("Could not apply Markdown source patch:\n" + result.stdout + result.stderr)

search_index = ROOT / "app/src/main/java/com/mcqbooks/study/data/importer/MarkdownSearchIndex.kt"
search_source = search_index.read_text(encoding="utf-8")
search_source = search_source.replace("internal enum class SearchMatchKind", "enum class SearchMatchKind")
search_source = search_source.replace("internal data class QuestionSearchResult", "data class QuestionSearchResult")
old_match = '''            val excerpt = lines.subList(contextStart, contextEnd + 1).joinToString("\\n").trim()
            val normalizedExcerpt = normalize(excerpt)
            if (!tokens.all { normalizedExcerpt.contains(it) }) continue

            val lineNumber = index + 1
'''
new_match = '''            val excerpt = lines.subList(contextStart, contextEnd + 1).joinToString("\\n").trim()
            val normalizedExcerpt = normalize(excerpt)
            if (!tokens.all { normalizedExcerpt.contains(it) }) continue

            var bestIndex = -1
            var bestScore = -1
            for (candidate in contextStart..contextEnd) {
                val candidateText = normalize(lines[candidate])
                val tokenCount = tokens.count { candidateText.contains(it) }
                if (tokenCount == 0) continue
                val candidateLine = candidate + 1
                val priority = when {
                    questionByLine.containsKey(candidateLine) -> 2
                    missingByLine.containsKey(candidateLine) -> 1
                    else -> 0
                }
                val score = tokenCount * 10 + priority
                if (score > bestScore) {
                    bestScore = score
                    bestIndex = candidate
                }
            }
            if (bestIndex != index) continue

            val lineNumber = bestIndex + 1
'''
if old_match not in search_source:
    raise SystemExit("Could not find Markdown search match block to refine result classification")
search_source = search_source.replace(old_match, new_match, 1)
search_index.write_text(search_source, encoding="utf-8")

required = [
    ROOT / "app/src/main/python/extract_mcq.py",
    search_index,
    ROOT / "app/src/main/java/com/mcqbooks/study/ui/library/QuestionSearchDialog.kt",
    ROOT / "app/src/test/java/com/mcqbooks/study/data/importer/MarkdownSearchIndexTest.kt",
]
missing = [str(path) for path in required if not path.is_file()]
if missing:
    raise SystemExit("Markdown patch incomplete; missing: " + ", ".join(missing))
print("Applied on-device Markdown import and source-search patch.")

recovery_patch = Path("mcq-question-recovery.patch.xz.b64")
if not recovery_patch.is_file():
    raise SystemExit("Question recovery patch is missing")
try:
    recovery_text = lzma.decompress(
        base64.b64decode(recovery_patch.read_text(encoding="ascii").strip(), validate=True)
    ).decode("utf-8")
except Exception as exc:
    raise SystemExit(f"Could not decode question recovery patch: {exc}")

for line in recovery_text.splitlines():
    if line.startswith(("--- ", "+++ ")):
        raw_path = line[4:].split("\t", 1)[0].split(" ", 1)[0]
        if raw_path == "/dev/null":
            continue
        path = PurePosixPath(raw_path[2:] if raw_path.startswith(("a/", "b/")) else raw_path)
        if path.is_absolute() or ".." in path.parts:
            raise SystemExit(f"Unsafe path in question recovery patch: {raw_path}")

result = subprocess.run(
    ["patch", "-p1", "-d", str(ROOT), "--batch", "--forward"],
    input=recovery_text,
    text=True,
    capture_output=True,
)
if result.returncode != 0:
    raise SystemExit("Could not apply question recovery patch:\n" + result.stdout + result.stderr)
print("Applied question recovery feature.")

recovery_service = ROOT / "app/src/main/java/com/mcqbooks/study/data/importer/QuestionRecoveryService.kt"
if not recovery_service.is_file():
    raise SystemExit("Question recovery patch did not create QuestionRecoveryService.kt")
recovery_source = recovery_service.read_text(encoding="utf-8")
bad_regex = r'raw.replace(Regex("(?i)<br\s*/?>|</t[dh]>|</tr>"), "\n")'
good_regex = r'raw.replace(Regex("""(?i)<br\s*/?>|</t[dh]>|</tr>"""), "\n")'
if bad_regex in recovery_source:
    recovery_source = recovery_source.replace(bad_regex, good_regex, 1)
elif good_regex not in recovery_source:
    raise SystemExit("Could not locate the QuestionRecoveryService HTML regex to validate/fix")
out = []
i = 0
changed = 0
while i < len(recovery_source):
    if recovery_source.startswith('"""', i):
        end = recovery_source.find('"""', i + 3)
        if end < 0:
            raise SystemExit("Unterminated Kotlin raw string in question recovery source")
        out.append(recovery_source[i:end + 3])
        i = end + 3
        continue
    ch = recovery_source[i]
    if ch != '"':
        out.append(ch)
        i += 1
        continue
    out.append(ch)
    i += 1
    while i < len(recovery_source):
        ch = recovery_source[i]
        if ch == '"':
            out.append(ch)
            i += 1
            break
        if ch == "\\" and i + 1 < len(recovery_source):
            nxt = recovery_source[i + 1]
            if nxt not in "tbnr'\"$\\u":
                out.append("\\\\")
                changed += 1
            out.append(ch)
            out.append(nxt)
            i += 2
            continue
        out.append(ch)
        i += 1
    else:
        raise SystemExit("Unterminated Kotlin string in question recovery source")
recovery_service.write_text("".join(out), encoding="utf-8")
print(f"Escaped {changed} unsupported Kotlin string escape(s) in question recovery source.")

# Four UI features (optional if decode incomplete)
try:
    subprocess.check_call(["python3", "decode_compact.py"])
    subprocess.check_call(["python3", "apply_four_compact.py"])
    ss = ROOT / "app/src/main/java/com/mcqbooks/study/ui/settings/SettingsScreen.kt"
    ss_text = ss.read_text(encoding="utf-8")
    bad_pad = "modifier = Modifier.padding(horizontal = Dimens.sm, top = Dimens.sm)"
    good_pad = "modifier = Modifier.padding(horizontal = Dimens.sm).padding(top = Dimens.sm)"
    if bad_pad in ss_text:
        ss.write_text(ss_text.replace(bad_pad, good_pad, 1), encoding="utf-8")
        print("Fixed SettingsScreen padding overload")
    print("Applied four UI features.")
except Exception as exc:
    print(f"Four UI features skipped: {exc}")

# Study logic: starHits, seenCount, 1:N filters, recommendations
subprocess.check_call(["python3", "decode_study.py"])
subprocess.check_call(["python3", "apply_study_logic.py"])
print("Applied study logic.")
