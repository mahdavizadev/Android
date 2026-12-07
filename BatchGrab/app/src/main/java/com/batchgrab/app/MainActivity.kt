package com.batchgrab.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val crashFile = File(filesDir, BatchGrabApplication.CRASH_REPORT_FILE)
        val previousCrash = runCatching { crashFile.takeIf { it.exists() }?.readText() }.getOrNull()

        setContent {
            BatchGrabTheme {
                val clipboard = LocalClipboardManager.current
                var crashReport by remember { mutableStateOf(previousCrash) }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("BatchGrab", style = MaterialTheme.typography.headlineLarge)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Your personal batch video downloader",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(28.dp))
                        Card {
                            Column(Modifier.padding(20.dp)) {
                                Text("Foundation is ready", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(8.dp))
                                Text("The download engine and batch grabbing features will arrive in the next phases.")
                            }
                        }
                        Spacer(Modifier.height(32.dp))
                        Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Build ${BuildConfig.BUILD_COMMIT.take(12)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
                            Button(onClick = {
                                crashFile.delete()
                                crashReport = null
                            }) { Text("Dismiss") }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun BatchGrabTheme(content: @Composable () -> Unit) {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val colors = when {
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && dark ->
            androidx.compose.material3.dynamicDarkColorScheme(androidx.compose.ui.platform.LocalContext.current)
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S ->
            androidx.compose.material3.dynamicLightColorScheme(androidx.compose.ui.platform.LocalContext.current)
        dark -> androidx.compose.material3.darkColorScheme(
            primary = androidx.compose.ui.graphics.Color(0xFF67D7C2),
            background = androidx.compose.ui.graphics.Color(0xFF101318),
            surface = androidx.compose.ui.graphics.Color(0xFF191F27)
        )
        else -> androidx.compose.material3.lightColorScheme(
            primary = androidx.compose.ui.graphics.Color(0xFF006B5C)
        )
    }
    MaterialTheme(colorScheme = colors, content = content)
}
