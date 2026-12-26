"""Stronger, more distinct theme palettes (visual only)."""
from pathlib import Path

settings = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/data/settings/Settings.kt")
theme = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/theme/Theme.kt")
screen = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/settings/SettingsScreen.kt")

s = settings.read_text(encoding="utf-8")
t = theme.read_text(encoding="utf-8")
ui = screen.read_text(encoding="utf-8")

old_enum = "enum class ThemePalette { ROSE, OCEAN, FOREST, LAVENDER, AMBER }"
new_enum = "enum class ThemePalette { ROSE, OCEAN, FOREST, LAVENDER, AMBER, SLATE, CRIMSON, MINT, MIDNIGHT }"
if old_enum in s:
    s = s.replace(old_enum, new_enum, 1)
    print("ThemePalette enum expanded")
elif "SLATE" in s:
    print("ThemePalette already expanded")
else:
    raise SystemExit("ThemePalette enum not found")

old_when = '''    val accent = when (palette) {
        ThemePalette.ROSE -> Triple(Color(0xFFC62F4D), Color(0xFFFFD9DE), Color(0xFF40000F))
        ThemePalette.OCEAN -> Triple(Color(0xFF176B87), Color(0xFFC8EAF5), Color(0xFF001F2A))
        ThemePalette.FOREST -> Triple(Color(0xFF39734B), Color(0xFFD2EBD7), Color(0xFF092713))
        ThemePalette.LAVENDER -> Triple(Color(0xFF7056A8), Color(0xFFE9DDFF), Color(0xFF251047))
        ThemePalette.AMBER -> Triple(Color(0xFF986000), Color(0xFFFFE2B3), Color(0xFF2D1900))
    }'''

new_when = '''    val accent = when (palette) {
        ThemePalette.ROSE -> Triple(Color(0xFFC62F4D), Color(0xFFFFD9DE), Color(0xFF40000F))
        ThemePalette.OCEAN -> Triple(Color(0xFF0B6E99), Color(0xFFB8E7F7), Color(0xFF001F2A))
        ThemePalette.FOREST -> Triple(Color(0xFF1B7A3D), Color(0xFFC5F0D0), Color(0xFF042010))
        ThemePalette.LAVENDER -> Triple(Color(0xFF6B3FA0), Color(0xFFE8D6FF), Color(0xFF1E0A3D))
        ThemePalette.AMBER -> Triple(Color(0xFFB86A00), Color(0xFFFFE0A3), Color(0xFF2A1600))
        ThemePalette.SLATE -> Triple(Color(0xFF3D5A80), Color(0xFFD6E4F0), Color(0xFF0D1B2A))
        ThemePalette.CRIMSON -> Triple(Color(0xFF9B1D20), Color(0xFFFFD5D5), Color(0xFF2B0002))
        ThemePalette.MINT -> Triple(Color(0xFF0F766E), Color(0xFFCCFBF1), Color(0xFF042F2E))
        ThemePalette.MIDNIGHT -> Triple(Color(0xFF7C3AED), Color(0xFFEDE9FE), Color(0xFF1E1B4B))
    }'''

if old_when in t:
    t = t.replace(old_when, new_when, 1)
    print("Accent triples expanded")
elif "ThemePalette.SLATE" in t:
    print("Accents already expanded")
else:
    raise SystemExit("accent when() not found")

old_bg = '''        background = if (darkTheme) base.background else when (palette) {
            ThemePalette.ROSE -> Color(0xFFFBF6EF)
            ThemePalette.OCEAN -> Color(0xFFF0F7FA)
            ThemePalette.FOREST -> Color(0xFFF2F7F0)
            ThemePalette.LAVENDER -> Color(0xFFF6F2FB)
            ThemePalette.AMBER -> Color(0xFFFAF5E9)
        },
        surface = if (darkTheme) base.surface else when (palette) {
            ThemePalette.ROSE -> Color(0xFFFBF6EF)
            ThemePalette.OCEAN -> Color(0xFFF7FBFD)
            ThemePalette.FOREST -> Color(0xFFF8FBF6)
            ThemePalette.LAVENDER -> Color(0xFFFBF9FE)
            ThemePalette.AMBER -> Color(0xFFFFFBF2)
        },
        surfaceContainerHigh = if (darkTheme) base.surfaceContainerHigh else when (palette) {
            ThemePalette.ROSE -> Color(0xFFECE3D7)
            ThemePalette.OCEAN -> Color(0xFFE0EDF2)
            ThemePalette.FOREST -> Color(0xFFE2EDE0)
            ThemePalette.LAVENDER -> Color(0xFFEAE3F3)
            ThemePalette.AMBER -> Color(0xFFF0E6D1)
        },'''

new_bg = '''        background = if (darkTheme) base.background else when (palette) {
            ThemePalette.ROSE -> Color(0xFFFBF6EF)
            ThemePalette.OCEAN -> Color(0xFFE8F4FA)
            ThemePalette.FOREST -> Color(0xFFEAF6EC)
            ThemePalette.LAVENDER -> Color(0xFFF3ECFB)
            ThemePalette.AMBER -> Color(0xFFFFF4DF)
            ThemePalette.SLATE -> Color(0xFFE8EEF4)
            ThemePalette.CRIMSON -> Color(0xFFFAEEED)
            ThemePalette.MINT -> Color(0xFFE6F7F4)
            ThemePalette.MIDNIGHT -> Color(0xFFEEE9FE)
        },
        surface = if (darkTheme) base.surface else when (palette) {
            ThemePalette.ROSE -> Color(0xFFFFFBF7)
            ThemePalette.OCEAN -> Color(0xFFF5FBFE)
            ThemePalette.FOREST -> Color(0xFFF5FBF6)
            ThemePalette.LAVENDER -> Color(0xFFFBF8FF)
            ThemePalette.AMBER -> Color(0xFFFFFBF0)
            ThemePalette.SLATE -> Color(0xFFF4F7FA)
            ThemePalette.CRIMSON -> Color(0xFFFFF8F7)
            ThemePalette.MINT -> Color(0xFFF2FCFA)
            ThemePalette.MIDNIGHT -> Color(0xFFF7F5FF)
        },
        surfaceContainerHigh = if (darkTheme) base.surfaceContainerHigh else when (palette) {
            ThemePalette.ROSE -> Color(0xFFECE3D7)
            ThemePalette.OCEAN -> Color(0xFFCDE4F0)
            ThemePalette.FOREST -> Color(0xFFCDE8D4)
            ThemePalette.LAVENDER -> Color(0xFFDFD2F5)
            ThemePalette.AMBER -> Color(0xFFF0DCB0)
            ThemePalette.SLATE -> Color(0xFFCDD8E6)
            ThemePalette.CRIMSON -> Color(0xFFF0D0CE)
            ThemePalette.MINT -> Color(0xFFBFE8E0)
            ThemePalette.MIDNIGHT -> Color(0xFFD6CCF7)
        },'''

if old_bg in t:
    t = t.replace(old_bg, new_bg, 1)
    print("Background surfaces expanded")
elif "ThemePalette.MIDNIGHT -> Color(0xFFEEE9FE)" in t:
    print("Backgrounds already expanded")
else:
    print("WARNING: background when() not fully matched")

old_labels = '''                        val label = when (preset) {
                            ThemePalette.ROSE -> "Rose"
                            ThemePalette.OCEAN -> "Ocean"
                            ThemePalette.FOREST -> "Forest"
                            ThemePalette.LAVENDER -> "Lavender"
                            ThemePalette.AMBER -> "Amber"
                        }'''

new_labels = '''                        val label = when (preset) {
                            ThemePalette.ROSE -> "Rose"
                            ThemePalette.OCEAN -> "Ocean"
                            ThemePalette.FOREST -> "Forest"
                            ThemePalette.LAVENDER -> "Lavender"
                            ThemePalette.AMBER -> "Amber"
                            ThemePalette.SLATE -> "Slate"
                            ThemePalette.CRIMSON -> "Crimson"
                            ThemePalette.MINT -> "Mint"
                            ThemePalette.MIDNIGHT -> "Midnight"
                        }'''

if old_labels in ui:
    ui = ui.replace(old_labels, new_labels, 1)
    print("Settings palette labels expanded")
elif "ThemePalette.MIDNIGHT" in ui:
    print("Settings labels already expanded")
else:
    raise SystemExit("Settings palette label when() not found")

settings.write_text(s, encoding="utf-8")
theme.write_text(t, encoding="utf-8")
screen.write_text(ui, encoding="utf-8")
print("Stronger themes applied.")
