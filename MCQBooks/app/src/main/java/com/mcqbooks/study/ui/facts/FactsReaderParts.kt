package com.mcqbooks.study.ui.facts

import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.LaunchedEffect
import com.mcqbooks.study.ui.common.McqButton
import com.mcqbooks.study.ui.common.McqOutlinedButton
import com.mcqbooks.study.ui.common.McqTextButton
import com.mcqbooks.study.ui.common.McqDialog
import com.mcqbooks.study.ui.common.SoftProgress
import com.mcqbooks.study.ui.common.McqIcon
import com.mcqbooks.study.ui.common.IconLabel
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import android.net.Uri
import android.graphics.BitmapFactory
import java.util.Base64
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcqbooks.study.McqApp
import com.mcqbooks.study.R
import com.mcqbooks.study.ui.common.BarAction
import com.mcqbooks.study.ui.common.BottomActionBar
import com.mcqbooks.study.CrashReportStore
import com.mcqbooks.study.data.db.FactEntity
import com.mcqbooks.study.data.db.FactStudiedEntity
import com.mcqbooks.study.data.facts.*
import com.mcqbooks.study.engine.DirNames
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collect

@Composable
internal fun ZoomableFactImage(encoded: String, onDismiss: () -> Unit) {
    var scale by remember(encoded) { mutableFloatStateOf(1f) }
    var offsetX by remember(encoded) { mutableFloatStateOf(0f) }
    var offsetY by remember(encoded) { mutableFloatStateOf(0f) }
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, encoded) {
        value = withContext(Dispatchers.IO) { runCatching { val bytes = Base64.getMimeDecoder().decode(encoded); BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull() }
    }
    Dialog(onDismissRequest = onDismiss) {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black), contentAlignment = Alignment.Center) {
            bitmap?.let { image -> Image(image, "Zoomed fact illustration", Modifier.fillMaxSize()
                .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offsetX, translationY = offsetY)
                .pointerInput(encoded) { detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 8f)
                    offsetX = if (scale > 1f) offsetX + pan.x else 0f
                    offsetY = if (scale > 1f) offsetY + pan.y else 0f
                } }, contentScale = ContentScale.Fit) }
            McqTextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd)) { Text(stringResource(R.string.t_close), color = androidx.compose.ui.graphics.Color.White) }
        }
    }
}

internal fun readerAnnotatedFactText(raw: String, hide: Boolean): AnnotatedString {
    val rtl = containsPersianArabic(raw)
    if (hide) return AnnotatedString(readerFactText(raw, true))
    return buildAnnotatedString {
        var from = 0
        while (from < raw.length) {
            val start = raw.indexOf("{{", from)
            if (start < 0) {
                append(readerBidiText(raw.substring(from), rtl))
                break
            }
            append(readerBidiText(raw.substring(from, start), rtl))
            val close = raw.indexOf("}}", start + 2)
            if (close < 0) {
                append(readerBidiText(raw.substring(start + 2), rtl))
                break
            }
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                append(readerBidiText(raw.substring(start + 2, close), rtl))
            }
            from = close + 2
        }
    }
}

@Composable
internal fun TableColumnName(label: String, modifier: Modifier, textSize: Int, rtl: Boolean) {
    val labelRtl = containsPersianArabic(label)
    Text(readerBidiText(label, labelRtl), modifier.padding(horizontal = 6.dp, vertical = 4.dp), fontSize = (textSize - 4).coerceAtLeast(11).sp,
        fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = LocalTextStyle.current.copy(textAlign = if (rtl) TextAlign.Right else TextAlign.Left, textDirection = if (labelRtl) TextDirection.Rtl else TextDirection.Ltr))
}

/** The number and "70" together are one 40dp tap target; filled when the item is in the Final 70. */
@Composable
internal fun SeventyButton(
    number: String, selected: Boolean, partial: Boolean, onClick: () -> Unit,
    numberColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Column(
        Modifier.widthIn(min = 40.dp).heightIn(min = 40.dp)
            .clickable(role = Role.Button, onClickLabel = if (selected) "Remove from Final 70" else "Add to Final 70", onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(number, style = com.mcqbooks.study.ui.theme.McqType.small, color = numberColor, fontWeight = FontWeight.SemiBold)
        Text(
            "70", style = com.mcqbooks.study.ui.theme.McqType.small, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = when {
                selected -> MaterialTheme.colorScheme.onPrimary
                partial -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier
                .background(if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(6.dp))
                .border(1.dp, if (selected || partial) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                .padding(horizontal = 5.dp),
        )
    }
}

/** The ✓ of a table row, with a 40dp tap target. */
@Composable
internal fun StudiedButton(studied: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clickable(enabled = enabled, role = Role.Button, onClickLabel = "Mark studied", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        McqIcon(if (studied) R.drawable.ic_check else R.drawable.ic_radio_button_unchecked, if (studied) "Studied" else "Not studied", Modifier.size(24.dp), if (studied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.4f))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ReaderFactLine(
    fact: FactEntity, marker: String, hide: Boolean, textSize: Int, hard: Boolean, wasHard: Boolean, rounds: List<Int>,
    onTap: () -> Unit, on70: (Boolean) -> Unit, onEdit: () -> Unit, onDelete: () -> Unit,
    image: String? = null, onImageClick: (String) -> Unit = {},
    studied: Boolean = false, canMarkStudied: Boolean = false, onMarkStudied: () -> Unit = {}, onUnmarkStudied: () -> Unit = {},
    onToggleHard: () -> Unit = {},
    onStudiedUpTo: () -> Unit = {},
    onStudiedClick: () -> Unit = {},
) {
    var menu by remember { mutableStateOf(false) }
    var revealed by remember(fact.id) { mutableStateOf(false) }
    val raw = fact.displayText()
    val shown = readerAnnotatedFactText(raw, hide && !revealed)
    // Detect direction from the original text so hiding it does not move the number to the left.
    val rtl = containsPersianArabic(raw)
    CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Row(Modifier.fillMaxWidth().combinedClickable(onClick = { if (hide && !revealed) revealed = true else onTap() }, onLongClick = { menu = true }).padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
            SeventyButton(
                marker, selected = fact.displayFinal70(), partial = false,
                onClick = { on70(!fact.displayFinal70()) },
                numberColor = if (studied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(5.dp))
            Column(Modifier.weight(1f)) {
                Text(shown, fontSize = textSize.sp, lineHeight = (textSize * 1.75f).sp,
                    style = LocalTextStyle.current.copy(textAlign = if (rtl) TextAlign.Right else TextAlign.Left, textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr))
                image?.let { ReaderFactImage(it, null) { onImageClick(it) } }
                FactMarks(fact.displayStars().coerceIn(1, 3), hard, wasHard, rounds)
            }
            StudiedButton(studied, enabled = studied || canMarkStudied, onClick = onStudiedClick)
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    DropdownMenu(menu, { menu = false }) {
        DropdownMenuItem(text = { Text(if (hard) stringResource(R.string.v_clear_hard) else stringResource(R.string.v_mark_hard)) }, onClick = { menu = false; onToggleHard() })
        if (canMarkStudied) DropdownMenuItem(text = { Text(stringResource(R.string.t_mark_studied)) }, onClick = { menu = false; onMarkStudied() })
        if (!studied) DropdownMenuItem(text = { Text(stringResource(R.string.t_studied_up_to_here)) }, onClick = { menu = false; onStudiedUpTo() })
        if (studied) DropdownMenuItem(text = { Text(stringResource(R.string.t_unmark_from_here)) }, onClick = { menu = false; onUnmarkStudied() })
        DropdownMenuItem(text = { Text(stringResource(R.string.t_edit)) }, onClick = { menu = false; onEdit() })
        DropdownMenuItem(text = { Text(stringResource(R.string.t_delete)) }, onClick = { menu = false; onDelete() })
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ReaderTableCell(
    fact: FactEntity, hide: Boolean, textSize: Int, hard: Boolean, wasHard: Boolean, rounds: List<Int>,
    modifier: Modifier = Modifier, label: String? = null, rowRtl: Boolean = false,
    onTap: () -> Unit, on70: (Boolean) -> Unit, onEdit: () -> Unit, onDelete: () -> Unit,
    image: String? = null, onImageClick: (String) -> Unit = {},
    rowStudied: Boolean = false, canMarkRow: Boolean = false,
    onMarkRowStudied: () -> Unit = {}, onUnmarkRowStudied: () -> Unit = {},
    onStudiedUpTo: () -> Unit = {}, onToggleHard: () -> Unit = {},
) {
    var menu by remember { mutableStateOf(false) }
    var revealed by remember(fact.id) { mutableStateOf(false) }
    val rawCellText = fact.displayText()
    val cellText = readerAnnotatedFactText(rawCellText, hide && !revealed)
    // A "column: value" line follows its row's direction; a lone value follows its own text.
    val rtl = if (label.isNullOrBlank()) containsPersianArabic(rawCellText) else rowRtl
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val shown = if (label.isNullOrBlank()) cellText else buildAnnotatedString {
        withStyle(SpanStyle(color = labelColor, fontWeight = FontWeight.SemiBold)) { append(readerBidiText(label, rtl) + ": ") }
        append(cellText)
    }
    CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Column(
            modifier.combinedClickable(onClick = { if (hide && !revealed) revealed = true else onTap() }, onLongClick = { menu = true })
                .padding(horizontal = 6.dp, vertical = if (label == null) 6.dp else 3.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(shown, modifier = Modifier.fillMaxWidth(), fontSize = (textSize - 1).sp, lineHeight = ((textSize - 1) * 1.75f).sp,
                style = LocalTextStyle.current.copy(textAlign = if (rtl) TextAlign.Right else TextAlign.Left,
                    textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr))
            image?.let { ReaderFactImage(it, 96.dp) { onImageClick(it) } }
            FactMarks(0, hard, wasHard, rounds)
        }
    }
    DropdownMenu(menu, { menu = false }) {
        if (canMarkRow) DropdownMenuItem(text = { Text(stringResource(R.string.t_mark_studied)) }, onClick = { menu = false; onMarkRowStudied() })
        DropdownMenuItem(text = { Text(stringResource(R.string.t_studied_up_to_here)) }, onClick = { menu = false; onStudiedUpTo() })
        if (rowStudied) DropdownMenuItem(text = { Text(stringResource(R.string.t_unmark_from_here)) }, onClick = { menu = false; onUnmarkRowStudied() })
        DropdownMenuItem(text = { Text(if (hard) stringResource(R.string.v_clear_hard) else stringResource(R.string.v_mark_hard)) }, onClick = { menu = false; onToggleHard() })
        DropdownMenuItem(text = { Text(if (fact.displayFinal70()) stringResource(R.string.v_remove_this_cell_from_70) else stringResource(R.string.v_add_this_cell_to_70)) }, onClick = { menu = false; on70(!fact.displayFinal70()) })
        DropdownMenuItem(text = { Text(stringResource(R.string.t_edit)) }, onClick = { menu = false; onEdit() })
        DropdownMenuItem(text = { Text(stringResource(R.string.t_delete)) }, onClick = { menu = false; onDelete() })
    }
}

@Composable
internal fun ReaderFactImage(encoded: String, maxHeight: androidx.compose.ui.unit.Dp?, onClick: () -> Unit) {
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, encoded) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = Base64.getMimeDecoder().decode(encoded)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2
                val options = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
            }.getOrNull()
        }
    }
    bitmap?.let {
        Image(it, "Fact illustration", Modifier.fillMaxWidth().then(if (maxHeight == null) Modifier else Modifier.heightIn(max = maxHeight)).clickable(onClick = onClick), contentScale = ContentScale.Fit)
    }
}

@Composable
internal fun ReaderField(
    value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier,
    label: String? = null, singleLine: Boolean = false, minLines: Int = 1,
) {
    val rtl = containsPersianArabic(value)
    CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        OutlinedTextField(
            value, onValueChange, modifier = modifier, singleLine = singleLine, minLines = minLines,
            label = label?.let { { Text(it) } },
            textStyle = LocalTextStyle.current.copy(textAlign = if (rtl) TextAlign.Right else TextAlign.Left, textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr),
        )
    }
}

/** Stars, Hard and the Hard rounds: the same words and place under every fact, row and cell. */
@Composable
internal fun FactMarks(stars: Int, hard: Boolean, wasHard: Boolean, rounds: List<Int>) {
    if (stars == 0 && !hard && !wasHard && rounds.isEmpty()) return
    val style = com.mcqbooks.study.ui.theme.McqType.small
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (stars > 0) Text("★".repeat(stars), style = style, color = grey)
        if (hard) Text(stringResource(R.string.t_hard), style = style, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
        else if (wasHard) Text(stringResource(R.string.t_was_hard), style = style, color = grey)
        if (rounds.isNotEmpty()) Text("#" + rounds.joinToString(","), style = style, color = grey)
    }
}
