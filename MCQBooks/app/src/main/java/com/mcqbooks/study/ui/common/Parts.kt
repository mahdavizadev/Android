package com.mcqbooks.study.ui.common

// Icons: Material Symbols Rounded (Google, Apache License 2.0).

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetState
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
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
    McqTextButton(onClick) { IconLabel(R.drawable.ic_arrow_back, label) }
}

@Composable
fun McqButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    Button(onClick, modifier.heightIn(min = 48.dp), enabled, shape = MaterialTheme.shapes.small, contentPadding = contentPadding, content = content)
}

@Composable
fun McqOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    OutlinedButton(onClick, modifier.heightIn(min = 48.dp), enabled, shape = MaterialTheme.shapes.small, contentPadding = contentPadding, content = content)
}

@Composable
fun McqFilledTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    FilledTonalButton(onClick, modifier.heightIn(min = 48.dp), enabled, shape = MaterialTheme.shapes.small, contentPadding = contentPadding, content = content)
}

@Composable
fun McqTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    TextButton(onClick, modifier.heightIn(min = 48.dp), enabled, shape = MaterialTheme.shapes.small, contentPadding = contentPadding, content = content)
}

/** The one dialog of the app, also used to confirm. */
@Composable
fun McqDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest, confirmButton, modifier, dismissButton,
        title = title, text = text, shape = MaterialTheme.shapes.large, tonalElevation = 0.dp,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun McqBottomSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismissRequest, sheetState = sheetState, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun McqTopBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    colors: TopAppBarColors = TopAppBarDefaults.topAppBarColors(),
) {
    TopAppBar(title = title, modifier = modifier, navigationIcon = navigationIcon, actions = actions, colors = colors)
}

/** Opens Settings from any tab. */
val LocalOpenSettings = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
fun SettingsGear() {
    McqIconButton(R.drawable.ic_settings, "Settings", LocalOpenSettings.current)
}

/** The title row of a tab, with the gear at the end. */
@Composable
fun TabHeader(title: String, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.headlineMedium)
        actions()
        SettingsGear()
    }
}
