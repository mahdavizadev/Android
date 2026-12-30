"""Clarify Settings labels for MCQ starred + non-starred % rounds."""
from pathlib import Path

path = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/settings/SettingsScreen.kt")
source = path.read_text(encoding="utf-8")

replacements = [
    (
        'Text("Round 4 and later", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = Dimens.sm))',
        'Text("Rounds 2 and later", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = Dimens.sm))',
    ),
    (
        'Text("Default selection: ${roundStudySettings.roundFourPlusLimitPercent}% of the book", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = Dimens.sm))',
        'Text("Spare-time non-starred sample: ${roundStudySettings.roundFourPlusLimitPercent}% (after stars)", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = Dimens.sm))',
    ),
]

for old, new in replacements:
    if old in source:
        source = source.replace(old, new, 1)
        print("Updated:", new[:60])
    elif new in source:
        print("Already:", new[:60])
    else:
        print("WARNING miss:", old[:70])

# Slider should work for STARRED_FIRST on all R2+
# enabled line is fine as-is

path.write_text(source, encoding="utf-8")
print("Settings labels updated")
