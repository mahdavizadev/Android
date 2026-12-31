package com.mcqbooks.study.ui.library

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mcqbooks.study.data.repo.Starred
import com.mcqbooks.study.data.repo.StarredStore
import com.mcqbooks.study.ui.common.McqTextButton
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** All starred questions, or one book's, shown directly. */
@Composable
internal fun StarredDeck(onClose: () -> Unit) {
    val context = LocalContext.current
    val store = remember { StarredStore(context) }
    val scope = rememberCoroutineScope()
    var all by remember { mutableStateOf<List<Starred>?>(null) }
    var picked by remember { mutableStateOf(store.picked()) }
    var book by remember { mutableStateOf<Long?>(null) }
    var sort by remember { mutableIntStateOf(0) }
    var oneByOne by remember { mutableStateOf(false) }
    var version by remember { mutableIntStateOf(0) }
    LaunchedEffect(version) { all = withContext(Dispatchers.IO) { store.load() } }

    val items = all.orEmpty().filter { book == null || it.q.bookId == book }
        // An exam question starred in several books shows once.
        .distinctBy { if (it.q.questionId.startsWith("exam_")) it.q.questionId else it.key }
        .let { list ->
            when (sort) {
                0 -> list.sortedByDescending { it.q.starHits }
                1 -> list.sortedByDescending { it.starredAt }
                else -> list.sortedWith(compareBy({ it.book }, { it.q.chapter }, { it.q.number }))
            }
        }

    val card: @Composable (Starred) -> Unit = { item ->
        var answer by remember(item.key) { mutableStateOf(false) }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text("${item.book} · ch ${item.q.chapter} · Q ${item.q.number} · ★×${maxOf(1, item.q.starHits)}", style = MaterialTheme.typography.labelMedium)
                item.q.imagePath?.let { Picture(File(item.dir, it)) }
                if (answer) {
                    Text("Answer: ${item.q.answerLabel ?: "see picture"}")
                    item.q.answerImagePath?.let { Picture(File(item.dir, it)) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Add to PDF", Modifier.weight(1f))
                    Switch(item.key in picked, { store.pick(item.key, it); picked = store.picked() })
                }
                Row {
                    McqTextButton({ answer = !answer }) { Text(if (answer) "Hide answer" else "Answer") }
                    McqTextButton({
                        scope.launch {
                            if (store.stillHard(item)) version++
                            else Toast.makeText(context, "Already counted this round", Toast.LENGTH_SHORT).show()
                        }
                    }) { Text("Still hard") }
                    McqTextButton({ scope.launch { store.unstar(item); picked = store.picked(); version++ } }) { Text("Unstar") }
                }
            }
        }
    }

    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.padding(horizontal = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Starred (${items.size}) · ${items.count { it.key in picked }} in PDF", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    McqTextButton(onClose) { Text("Close") }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { FilterChip(book == null, { book = null }, { Text("All books") }) }
                    items(all.orEmpty().distinctBy { it.q.bookId }) { b ->
                        FilterChip(book == b.q.bookId, { book = b.q.bookId }, { Text(b.book) })
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("Most starred", "Recent", "Book order").withIndex().toList()) { (i, name) ->
                        FilterChip(sort == i, { sort = i }, { Text(name) })
                    }
                    item { FilterChip(oneByOne, { oneByOne = !oneByOne }, { Text("One by one") }) }
                }
                if (all != null && items.isEmpty()) Text("No starred questions here.")
                if (oneByOne) {
                    val pager = rememberPagerState { items.size }
                    HorizontalPager(pager, Modifier.weight(1f), pageSpacing = 12.dp, key = { items[it].key }) {
                        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { card(items[it]) }
                    }
                } else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(items, key = { it.key }) { card(it) }
                }
            }
        }
    }
}

@Composable
private fun Picture(file: File) {
    val picture by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }
    }
    picture?.let { Image(it, null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth) }
}
