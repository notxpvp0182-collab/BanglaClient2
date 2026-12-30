package com.banglasmp.banglaclient.ui.bangla

import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.banglasmp.banglaclient.bangla.banglaPrefs
import com.banglasmp.banglaclient.path.GLOBAL_CLIENT
import com.banglasmp.banglaclient.utils.network.safeBodyAsText
import io.ktor.client.request.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val HOST = "https://launchercontent.mojang.com"

/** "auto", "face:N" (নিজের গেম ফাইল) বা "art:<version>" (Mojang-এর অফিসিয়াল ছবি) */
object BackgroundChoice {
    var value by mutableStateOf("forest")
        private set
    private var loaded = false
    fun load(context: Context) {
        if (!loaded) value = banglaPrefs(context).getString("background", "forest") ?: "forest"
        loaded = true
    }
    fun set(context: Context, choice: String) {
        value = choice
        banglaPrefs(context).edit().putString("background", choice).apply()
    }
}

@Composable
fun BackgroundPicker(onClose: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Loading official artwork...") }
    val art by produceState(emptyList<Pair<String, String>>()) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val entries = JSONObject(GLOBAL_CLIENT.get("$HOST/v2/javaPatchNotes.json").safeBodyAsText()).getJSONArray("entries")
                (0 until entries.length()).map { entries.getJSONObject(it) }
                    .filter { it.optString("type") == "release" }
                    .map { it.getString("version") to HOST + it.getJSONObject("image").getString("url") }
                    .take(30)
            }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it; emptyList() }
        }
        status = if (value.isEmpty()) "Could not load online artwork. Check your internet." else "Official Minecraft artwork"
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Backgrounds", fontFamily = Heading) },
        text = {
            LazyVerticalGrid(GridCells.Adaptive(120.dp), Modifier.heightIn(max = 260.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Chip("Forest", BackgroundChoice.value == "forest") { BackgroundChoice.set(context, "forest") }
                            Chip("Auto", BackgroundChoice.value == "auto") { BackgroundChoice.set(context, "auto") }
                            (0..3).forEach { face ->
                                Chip("View ${face + 1}", BackgroundChoice.value == "face:$face") { BackgroundChoice.set(context, "face:$face") }
                            }
                        }
                        Text(status, fontSize = 12.sp)
                    }
                }
                items(art, key = { it.first }) { (version, url) ->
                    val chosen = BackgroundChoice.value == "art:$version"
                    Box(Modifier.aspectRatio(1.5f).clip(PanelShape).background(Color(0xFF12151B))
                        .border(if (chosen) 2.dp else 1.dp, if (chosen) Accent else Color(0xFF262C36), PanelShape)
                        .clickable { BackgroundChoice.set(context, "art:$version") }) {
                        AsyncImage(url, version, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        Text(version, color = Color.White, fontSize = 11.sp,
                            modifier = Modifier.align(Alignment.BottomStart).background(Color(0xCC000000)).padding(horizontal = 6.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } }
    )
}
