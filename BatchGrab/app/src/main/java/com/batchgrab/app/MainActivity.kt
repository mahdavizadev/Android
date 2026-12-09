package com.batchgrab.app

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yausername.youtubedl_android.mapper.VideoInfo
import java.io.File
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var downloader: DownloaderEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        downloader = DownloaderEngine(applicationContext)
        val crashFile = File(filesDir, BatchGrabApplication.CRASH_REPORT_FILE)
        val previousCrash = runCatching { crashFile.takeIf { it.exists() }?.readText() }.getOrNull()

        setContent {
            BatchGrabTheme {
                val clipboard = LocalClipboardManager.current
                var crashReport by remember { mutableStateOf(previousCrash) }
                var initialized by remember { mutableStateOf(false) }
                var busy by remember { mutableStateOf(true) }
                var url by remember { mutableStateOf("") }
                var video by remember { mutableStateOf<VideoInfo?>(null) }
                var availableHeights by remember { mutableStateOf(emptyList<Int>()) }
                var selectedHeight by remember { mutableStateOf<Int?>(null) }
                var qualityMenu by remember { mutableStateOf(false) }
                var progress by remember { mutableStateOf<Float?>(null) }
                var status by remember { mutableStateOf("Preparing the video engine…") }
                var logLine by remember { mutableStateOf("") }
                var error by remember { mutableStateOf<String?>(null) }
                var ytDlpVersion by remember { mutableStateOf<String?>(null) }

                LaunchedEffect(Unit) {
                    worker.execute {
                        runCatching { downloader.initialize() }
                            .onSuccess {
                                val version = runCatching { downloader.installedYtDlpVersion() }.getOrNull()
                                mainHandler.post {
                                    initialized = true
                                    busy = false
                                    status = "Ready. Paste a video URL to begin."
                                    ytDlpVersion = version
                                }
                            }
                            .onFailure { failure ->
                                mainHandler.post {
                                    busy = false
                                    error = failure.message ?: "Could not initialize yt-dlp."
                                    status = "Engine initialization failed."
                                }
                            }
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("BatchGrab", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                            Text(
                                "Grab a video from a link",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Card {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("Video URL", style = MaterialTheme.typography.titleMedium)
                                OutlinedTextField(
                                    value = url,
                                    onValueChange = { url = it; video = null; progress = null },
                                    modifier = Modifier.fillMaxWidth(),
                                    placeholder = { Text("https://…") },
                                    label = { Text("Paste a video or supported page link") },
                                    singleLine = true,
                                    enabled = !busy
                                )
                                Button(
                                    onClick = {
                                        busy = true
                                        error = null
                                        video = null
                                        progress = null
                                        status = "Reading video information…"
                                        worker.execute {
                                            runCatching { downloader.inspect(url) }
                                                .onSuccess { info ->
                                                    val heights = info.formats.orEmpty()
                                                        .filter { it.height > 0 && it.vcodec != "none" }
                                                        .map { it.height }
                                                        .distinct()
                                                        .sortedDescending()
                                                    mainHandler.post {
                                                        video = info
                                                        availableHeights = heights
                                                        selectedHeight = null
                                                        busy = false
                                                        status = "Video information loaded."
                                                    }
                                                }
                                                .onFailure { failure ->
                                                    mainHandler.post {
                                                        busy = false
                                                        error = failure.message ?: "Could not read this video."
                                                        status = "Could not read video information."
                                                    }
                                                }
                                        }
                                    },
                                    enabled = initialized && !busy && url.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (busy && video == null) {
                                        CircularProgressIndicator(modifier = Modifier.height(18.dp), strokeWidth = 2.dp)
                                    } else {
                                        Text("Analyze video")
                                    }
                                }
                            }
                        }

                        video?.let { info ->
                            Card {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(info.title ?: info.fulltitle ?: "Video found", style = MaterialTheme.typography.titleLarge)
                                    info.uploader?.takeIf { it.isNotBlank() }?.let {
                                        Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    val duration = info.duration.takeIf { it > 0 }?.let {
                                        "%d:%02d".format(it / 60, it % 60)
                                    }
                                    val details = listOfNotNull(
                                        duration,
                                        info.ext?.uppercase(),
                                        info.height.takeIf { it > 0 }?.let { "\${it}p" }
                                    ).joinToString(" • ")
                                    if (details.isNotBlank()) {
                                        Text(details, style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (availableHeights.isNotEmpty()) {
                                        Text("Download quality", style = MaterialTheme.typography.titleSmall)
                                        Box {
                                            OutlinedButton(onClick = { qualityMenu = true }) {
                                                Text(selectedHeight?.let { "\${it}p" } ?: "Best available")
                                            }
                                            DropdownMenu(
                                                expanded = qualityMenu,
                                                onDismissRequest = { qualityMenu = false }
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("Best available") },
                                                    onClick = { selectedHeight = null; qualityMenu = false }
                                                )
                                                availableHeights.forEach { height ->
                                                    DropdownMenuItem(
                                                        text = { Text("\${height}p") },
                                                        onClick = { selectedHeight = height; qualityMenu = false }
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        Text(
                                            "Quality selection is unavailable for this source; yt-dlp will choose the best available format.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            busy = true
                                            progress = 0f
                                            error = null
                                            logLine = ""
                                            status = "Starting download…"
                                            val title = info.title ?: info.fulltitle ?: "BatchGrab video"
                                            worker.execute {
                                                runCatching {
                                                    downloader.download(url, selectedHeight, title) { value, eta, line ->
                                                        mainHandler.post {
                                                            progress = value.coerceIn(0f, 100f)
                                                            logLine = line.takeLast(240)
                                                            status = if (eta > 0) {
                                                                "Downloading • about $eta seconds remaining"
                                                            } else {
                                                                "Downloading…"
                                                            }
                                                        }
                                                    }
                                                }
                                                    .onSuccess { name ->
                                                        mainHandler.post {
                                                            busy = false
                                                            progress = 100f
                                                            status = "Saved to Download/BatchGrab"
                                                            logLine = name
                                                        }
                                                    }
                                                    .onFailure { failure ->
                                                        mainHandler.post {
                                                            busy = false
                                                            error = failure.message ?: "Download failed."
                                                            status = "Download failed."
                                                        }
                                                    }
                                            }
                                        },
                                        enabled = initialized && !busy,
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("Download video") }
                                }
                            }
                        }

                        if (progress != null) {
                            Card {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Download progress", fontWeight = FontWeight.SemiBold)
                                        Text("\${progress!!.toInt()}%")
                                    }
                                    LinearProgressIndicator(
                                        progress = (progress!! / 100f).coerceIn(0f, 1f),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (logLine.isNotBlank()) {
                                        Text(logLine, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }

                        Card {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Engine status", style = MaterialTheme.typography.titleMedium)
                                Text(status, style = MaterialTheme.typography.bodyMedium)
                                ytDlpVersion?.let {
                                    Text("yt-dlp: $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        enabled = initialized && !busy,
                                        onClick = {
                                            busy = true
                                            error = null
                                            status = "Checking for a yt-dlp update…"
                                            worker.execute {
                                                runCatching { downloader.updateYtDlp() }
                                                    .onSuccess { message ->
                                                        val version = runCatching { downloader.installedYtDlpVersion() }.getOrNull()
                                                        mainHandler.post {
                                                            busy = false
                                                            status = message
                                                            ytDlpVersion = version
                                                        }
                                                    }
                                                    .onFailure { failure ->
                                                        mainHandler.post {
                                                            busy = false
                                                            error = failure.message ?: "yt-dlp update failed."
                                                            status = "Update failed."
                                                        }
                                                    }
                                            }
                                        }
                                    ) { Text("Update yt-dlp") }
                                }
                            }
                        }

                        Text(
                            "Version \${BuildConfig.VERSION_NAME} • build \${BuildConfig.BUILD_COMMIT.take(12)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                error?.let { message ->
                    AlertDialog(
                        onDismissRequest = { error = null },
                        title = { Text("Something went wrong") },
                        text = { Text(message.take(1200)) },
                        confirmButton = {
                            TextButton(onClick = { clipboard.setText(AnnotatedString(message)) }) {
                                Text("Copy error")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { error = null }) { Text("Close") }
                        }
                    )
                }

                crashReport?.let { report ->
                    AlertDialog(
                        onDismissRequest = {
                            crashFile.delete()
                            crashReport = null
                        },
                        title = { Text("The app crashed last time") },
                        text = {
                            Column {
                                Text("A diagnostic report was saved on this device.")
                                Spacer(Modifier.height(8.dp))
                                Text(report.take(900), fontSize = 12.sp)
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                clipboard.setText(AnnotatedString(report))
                            }) { Text("Copy") }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                crashFile.delete()
                                crashReport = null
                            }) { Text("Dismiss") }
                        }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }
}

@Composable
private fun BatchGrabTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = androidx.compose.ui.platform.LocalContext.current
    val colors = when {
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && dark ->
            androidx.compose.material3.dynamicDarkColorScheme(context)
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S ->
            androidx.compose.material3.dynamicLightColorScheme(context)
        dark -> androidx.compose.material3.darkColorScheme(
            primary = Color(0xFF67D7C2),
            background = Color(0xFF101318),
            surface = Color(0xFF191F27)
        )
        else -> androidx.compose.material3.lightColorScheme(
            primary = Color(0xFF006B5C)
        )
    }
    MaterialTheme(colorScheme = colors, content = content)
}
