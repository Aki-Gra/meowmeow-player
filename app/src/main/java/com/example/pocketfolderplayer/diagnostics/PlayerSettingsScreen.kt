package com.example.pocketfolderplayer.diagnostics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.pocketfolderplayer.PlayerThemeChoice
import com.example.pocketfolderplayer.swatch
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayerSettingsScreen(
    log: PlayerErrorLog, choice: PlayerThemeChoice, onThemeChange: (PlayerThemeChoice) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val enabled by log.enabled.collectAsState()
    val entries by log.entries.collectAsState()
    val report = remember(entries) { formatPlayerLog(entries) }
    var confirmClear by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var pendingExport by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val dark = isSystemInDarkTheme()
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val content = pendingExport
        pendingExport = null
        if (uri != null && content != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openOutputStream(uri, "wt")
                        ?: throw IOException("Cannot open the export destination.")
                    stream.bufferedWriter(Charsets.UTF_8).use { it.write(content) }
                }
                status = "Error log saved."
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                log.record(PlayerOperation.EXPORT, failure)
                status = "Couldn’t save the error log."
            }
        }
    }

    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(12.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("Colour theme", style = MaterialTheme.typography.titleMedium)
                    Text("Light or dark follows your phone.", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlayerThemeChoice.entries.forEach { theme ->
                            FilterChip(
                                selected = theme == choice,
                                onClick = { onThemeChange(theme) },
                                label = { Text(theme.title) },
                                leadingIcon = {
                                    Box(Modifier.size(12.dp).background(theme.swatch(dark), CircleShape))
                                }
                            )
                        }
                    }
                }
            }
        }
        item {
            Text("Error logging", style = MaterialTheme.typography.titleLarge)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Record errors on this device", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(checked = enabled, onCheckedChange = log::setEnabled)
            }
            Text("The last $ERROR_LOG_LIMIT entries stay on this device. No track names, file paths, track contents, exception messages or stack traces. Nothing is uploaded automatically.",
                style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = enabled, onClick = log::recordTest) { Text("Add test entry") }
                OutlinedButton(enabled = entries.isNotEmpty() && pendingExport == null, onClick = {
                    pendingExport = report
                    val time = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(Date())
                    export.launch("MeowMeow-player-errors-$time.txt")
                }) { Text("Export .txt") }
                TextButton(enabled = entries.isNotEmpty(), onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("MeowMeow Music Player error log", report))
                    status = "Log copied."
                }) { Text("Copy") }
                TextButton(enabled = entries.isNotEmpty(), onClick = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, report)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share error log"))
                }) { Text("Share") }
                TextButton(enabled = entries.isNotEmpty(), onClick = { confirmClear = true }) { Text("Clear") }
            }
            status?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))
            Text(if (entries.isEmpty()) "No errors recorded" else "${entries.size} recorded entries",
                style = MaterialTheme.typography.titleMedium)
        }
        items(entries.asReversed()) { entry ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${entry.code} · ${entry.operation.title}", style = MaterialTheme.typography.titleSmall)
                Text("${entry.displayTime()} · ${entry.kind.title}", style = MaterialTheme.typography.bodySmall)
                HorizontalDivider()
            }
        }
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("Clear error log?") },
        text = { Text("This removes all saved error entries from this device.") },
        confirmButton = { TextButton(onClick = {
            log.clear()
            status = "Log cleared."
            confirmClear = false
        }) { Text("Clear log") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }
    )
}
