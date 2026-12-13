package com.studytracker.residency.ui.today

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors

/** The tile gets bolder as the task advances: wash, border, segments and badge. */
@Composable
internal fun GoalTile(title: String, value: String, progress: Float, tint: Color, note: String = "") {
    val colors = LocalAppColors.current
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(700), label = "goal")
    val done = progress >= 1f
    val color = if (done) colors.ok else tint
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
            .drawBehind {
                val w = size.width * p
                val x = if (layoutDirection == LayoutDirection.Rtl) size.width - w else 0f
                drawRect(color.copy(alpha = 0.06f + 0.24f * p), Offset(x, 0f), Size(w, size.height))
            }
            .border((1f + p).dp, color.copy(alpha = 0.15f + 0.85f * p), shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(
                if (done) "✓ 100%" else "${(p * 100).toInt()}%",
                Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.1f + 0.9f * p))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                color = if (p > 0.6f) MaterialTheme.colorScheme.surface else colors.text,
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(10) { i ->
                val fill = (p * 10 - i).coerceIn(0f, 1f)
                Box(Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(50))
                    .background(color.copy(alpha = 0.12f))) {
                    Box(Modifier.fillMaxWidth(fill).fillMaxHeight()
                        .background(color.copy(alpha = 0.35f + 0.065f * (i + 1))))
                }
            }
        }
        if (note.isNotBlank()) Text(note, style = AppText.caption, color = colors.muted)
    }
}
