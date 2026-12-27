package com.banglasmp.banglaclient.ui.bangla

import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*

import com.banglasmp.banglaclient.bangla.CrashDoctor
import com.banglasmp.banglaclient.bangla.Repair
import com.banglasmp.banglaclient.utils.copyText
import com.banglasmp.banglaclient.utils.file.shareFile
import com.banglasmp.banglaclient.utils.platform.getFreeMemory
import java.io.File
import java.io.RandomAccessFile

private fun tail(file: File): List<String> = runCatching {
    RandomAccessFile(file, "r").use { f ->
        val size = minOf(f.length(), 150_000L).toInt()
        f.seek(f.length() - size)
        ByteArray(size).also { f.readFully(it) }.decodeToString().lines()
    }
}.getOrDefault(emptyList())

private fun level(line: String) = when {
    "/ERROR" in line || "/FATAL" in line || "Exception" in line || line.trimStart().startsWith("at ") -> "Errors"
    "/WARN" in line -> "Warnings"
    else -> "Info"
}

@Composable
fun BanglaConsole(path: String) {
    val context = LocalContext.current
    val file = remember(path) { File(path) }
    var filter by remember { mutableStateOf("All") }
    var query by remember { mutableStateOf("") }
    var skip by remember { mutableStateOf<String?>(null) }
    var repair by remember { mutableStateOf<String?>(null) }
    val data by produceState(emptyList<String>() to 0L, path) {
        while (true) {
            value = withContext(Dispatchers.IO) { tail(file) to getFreeMemory(context) / 1048576L }
            delay(2000)
        }
    }
    val (all, freeMb) = data
    //Clear শুধু স্ক্রিন থেকে সরায়, লগ ফাইল অক্ষত থাকে
    val lines = all.drop(skip?.let { all.lastIndexOf(it) + 1 } ?: 0)
        .filter { (filter == "All" || level(it) == filter) && it.contains(query, ignoreCase = true) }
    val java = all.any { "Loading Minecraft" in it || "Setting user" in it }
    val renderer = all.lastOrNull { "OpenGL Version:" in it }?.substringAfter("OpenGL Version:")?.trim()
    val state = when {
        all.any { "Crash Report" in it } -> "Crashed"
        all.any { "Caught error loading resourcepacks" in it } -> "Load error"
        all.any { "Stopping!" in it } -> "Closed"
        else -> "Log active"
    }
    val list = rememberLazyListState()
    LaunchedEffect(lines.size) { if (lines.isNotEmpty() && !list.canScrollForward || list.firstVisibleItemIndex == 0) list.scrollToItem((lines.size - 1).coerceAtLeast(0)) }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("$state  |  Java: ${if (java) "started" else "not seen"}  |  Renderer: ${renderer ?: "not seen"}  |  Free RAM: $freeMb MB",
            color = Accent, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SearchBox(query, "Search logs...", Modifier.width(160.dp)) { query = it }
            listOf("All", "Errors", "Warnings", "Info").forEach { Chip(it, it == filter) { filter = it } }
            Chip("Copy") { copyText("log", lines.joinToString("\n").takeLast(60_000), context) }
            Chip("Export") { if (file.isFile) shareFile(context, file) }
            Chip("Clear") { skip = all.lastOrNull { it.isNotBlank() } }
            Chip("Auto Fix", true) { repair = CrashDoctor.diagnose(context, file, 1) }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().panel().padding(8.dp), state = list) {
            items(lines) { line ->
                val color = when (level(line)) { "Errors" -> Color(0xFFFF6B6B); "Warnings" -> Color(0xFFFFC857); else -> Color(0xFFD8DEE4) }
                Text(line, color = color, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }

    repair?.let { report ->
        var result by remember(report) { mutableStateOf("") }
        val evidence = all.filter { "Caused by" in it || "/ERROR" in it }.take(3).joinToString("\n") { it.take(140) }
        AlertDialog(
            onDismissRequest = { repair = null },
            title = { Text("Auto Fix") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(report)
                    if (evidence.isNotEmpty()) Text(evidence, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    if (result.isNotEmpty()) Text(result, color = Accent)
                    Chip("Apply safe settings") { result = Repair.safeSettings(context) }
                    Repair.suspect(context)?.let { mod -> Chip("Disable ${mod.name}") { result = Repair.disableMod(context) } }
                    Chip("Undo last fix") { result = Repair.undo(context) }
                }
            },
            confirmButton = { TextButton(onClick = { repair = null }) { Text("Close") } }
        )
    }
}
