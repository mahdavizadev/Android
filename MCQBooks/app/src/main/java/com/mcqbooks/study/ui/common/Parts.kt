package com.mcqbooks.study.ui.common

// Icons: Material Symbols Rounded (Google, Apache License 2.0).

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.mcqbooks.study.R

/** An icon. Pass a description unless text beside it already says the same. */
@Composable
fun McqIcon(@DrawableRes icon: Int, description: String?, modifier: Modifier = Modifier.size(20.dp), tint: Color = LocalContentColor.current) {
    Icon(painterResource(icon), description, modifier, tint)
}

/** Icon and text, for the inside of a button. */
@Composable
fun IconLabel(@DrawableRes icon: Int, text: String, end: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!end) McqIcon(icon, null)
        Text(text, maxLines = 1)
        if (end) McqIcon(icon, null)
    }
}

/** A 48dp icon-only button. */
@Composable
fun McqIconButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit) {
    IconButton(onClick) { McqIcon(icon, description) }
}

@Composable
fun BackButton(label: String, onClick: () -> Unit) {
    TextButton(onClick) { IconLabel(R.drawable.ic_arrow_back, label) }
}
