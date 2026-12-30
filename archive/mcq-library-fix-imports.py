from pathlib import Path

path = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/library/LibraryScreen.kt")
source = path.read_text(encoding="utf-8")

REQUIRED = [
    "import androidx.compose.foundation.layout.Box",
    "import androidx.compose.foundation.layout.heightIn",
    "import androidx.compose.foundation.layout.width",
    "import androidx.compose.foundation.layout.size",
    "import androidx.compose.foundation.layout.fillMaxWidth",
    "import androidx.compose.foundation.layout.padding",
    "import androidx.compose.foundation.layout.Arrangement",
    "import androidx.compose.foundation.layout.Row",
    "import androidx.compose.foundation.layout.Column",
    "import androidx.compose.foundation.layout.Spacer",
    "import androidx.compose.foundation.layout.PaddingValues",
    "import androidx.compose.foundation.lazy.LazyRow",
    "import androidx.compose.material3.CircularProgressIndicator",
    "import androidx.compose.material3.LinearProgressIndicator",
    "import androidx.compose.material3.FilterChip",
    "import androidx.compose.material3.FilterChipDefaults",
    "import androidx.compose.material3.OutlinedTextFieldDefaults",
    "import androidx.compose.material3.DropdownMenu",
    "import androidx.compose.material3.DropdownMenuItem",
    "import androidx.compose.material3.Surface",
    "import androidx.compose.ui.draw.clip",
    "import androidx.compose.ui.text.style.TextOverflow",
    "import androidx.compose.foundation.shape.CircleShape",
]

def ensure_import(src: str, imp: str) -> str:
    if imp in src:
        return src
    last = src.rfind("\nimport ")
    if last < 0:
        return src
    end_of_line = src.find("\n", last + 1)
    return src[:end_of_line + 1] + imp + "\n" + src[end_of_line + 1:]

for imp in REQUIRED:
    source = ensure_import(source, imp)

# Safety: rewrite any remaining .height(N.dp) to heightIn (avoids unresolved height)
source = source.replace(".height(6.dp)", ".heightIn(min = 6.dp, max = 6.dp)")
source = source.replace(".height(8.dp)", ".heightIn(min = 8.dp, max = 8.dp)")
source = source.replace(".height(4.dp)", ".heightIn(min = 4.dp, max = 4.dp)")

path.write_text(source, encoding="utf-8")
print("Missing Compose imports fixed; height -> heightIn rewritten.")
