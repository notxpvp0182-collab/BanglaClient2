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
import coil3.compose.AsyncImage
import com.banglasmp.banglaclient.game.version.installed.VersionsManager
import com.banglasmp.banglaclient.path.GLOBAL_CLIENT
import com.banglasmp.banglaclient.utils.network.safeBodyAsText
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsBytes
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

private const val API = "https://api.modrinth.com/v2"
private data class Hit(val id: String, val title: String, val author: String, val desc: String, val icon: String, val downloads: Long)

/** মোড ও তার দরকারি dependency নামায়; SHA-1 না মিললে ফাইল রাখে না */
private suspend fun install(id: String, mc: String, loader: String, mods: File, seen: MutableSet<String>) {
    if (!seen.add(id)) return
    val list = JSONArray(GLOBAL_CLIENT.get("$API/project/$id/version") {
        parameter("loaders", JSONArray(listOf(loader)).toString())
        parameter("game_versions", JSONArray(listOf(mc)).toString())
    }.safeBodyAsText())
    check(list.length() > 0) { "No file for $mc $loader" }
    val version = list.getJSONObject(0)
    val files = version.getJSONArray("files")
    val file = (0 until files.length()).map { files.getJSONObject(it) }.let { all -> all.firstOrNull { it.optBoolean("primary") } ?: all.first() }
    val target = File(mods, File(file.getString("filename")).name)
    if (!target.exists()) {
        val bytes = GLOBAL_CLIENT.get(file.getString("url")).bodyAsBytes()
        val sha = MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }
        check(sha == file.getJSONObject("hashes").getString("sha1")) { "Download corrupted" }
        mods.mkdirs()
        target.writeBytes(bytes)
    }
    val deps = version.getJSONArray("dependencies")
    for (i in 0 until deps.length()) {
        val dep = deps.getJSONObject(i)
        if (dep.optString("dependency_type") == "required" && !dep.isNull("project_id")) {
            install(dep.getString("project_id"), mc, loader, mods, seen)
        }
    }
}

@Composable
fun BanglaBrowse(onAdvanced: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current by VersionsManager.currentVersion.collectAsState()
    val mc = current?.getVersionInfo()?.minecraftVersion
    val loader = current?.getVersionInfo()?.primaryLoader?.loader?.displayName?.lowercase()
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("All") }
    var sort by remember { mutableStateOf("relevance") }
    var page by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("Loading...") }
    var busy by remember { mutableStateOf<String?>(null) }
    val hits by produceState(emptyList<Hit>(), query, category, sort, page, mc, loader) {
        delay(400)
        status = "Loading..."
        try {
            val facets = JSONArray().put(JSONArray().put("project_type:mod"))
            mc?.let { facets.put(JSONArray().put("versions:$it")) }
            loader?.let { facets.put(JSONArray().put("categories:$it")) }
            if (category != "All") facets.put(JSONArray().put("categories:${category.lowercase()}"))
            val json = JSONObject(GLOBAL_CLIENT.get("$API/search") {
                parameter("query", query); parameter("facets", facets.toString()); parameter("index", sort)
                parameter("limit", 20); parameter("offset", page * 20)
            }.safeBodyAsText())
            total = json.getInt("total_hits")
            val array = json.getJSONArray("hits")
            value = (0 until array.length()).map { array.getJSONObject(it) }.map {
                Hit(it.getString("project_id"), it.getString("title"), it.optString("author"),
                    it.optString("description"), it.optString("icon_url"), it.optLong("downloads"))
            }
            status = "$total mods for ${mc ?: "any version"}, page ${page + 1}"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            value = emptyList()
            status = "Could not load: ${e.message?.take(80)}"
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column {
                Text("Browse", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Heading)
                Text("Install mods for your game", color = Color.LightGray, fontSize = 11.sp)
            }
            SearchBox(query, "Search mods...", Modifier.weight(1f)) { query = it; page = 0 }
            Chip(if (sort == "relevance") "Best match" else "Downloads") { sort = if (sort == "relevance") "downloads" else "relevance"; page = 0 }
            Chip("Advanced", onClick = onAdvanced)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("All", "Optimization", "Utility", "Adventure", "Decoration", "Library", "Worldgen", "Technology", "Magic", "Mobs")
                .forEach { Chip(it, it == category) { category = it; page = 0 } }
        }
        Text(status, color = Color.LightGray, fontSize = 12.sp)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(hits, key = { it.id }) { hit ->
                Row(Modifier.fillMaxWidth().panel().padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AsyncImage(model = hit.icon, contentDescription = null, modifier = Modifier.size(40.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${hit.title}  ·  ${hit.author}", color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(hit.desc, color = Color.Gray, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(if (hit.downloads >= 1_000_000) "${hit.downloads / 1_000_000}M" else "${hit.downloads / 1000}K", color = Color.Gray, fontSize = 12.sp)
                    Chip(if (busy == hit.id) "Installing..." else "Install") {
                        val version = current
                        if (version == null || mc == null || loader == null) {
                            Toast.makeText(context, "Select a profile with a mod loader first", Toast.LENGTH_LONG).show()
                        } else if (busy == null) {
                            busy = hit.id
                            scope.launch {
                                val message = try {
                                    withContext(Dispatchers.IO) { install(hit.id, mc, loader, File(version.getGameDir(), "mods"), mutableSetOf()) }
                                    "Installed ${hit.title}"
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    "Failed: ${e.message}"
                                }
                                busy = null
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (page > 0) Chip("Previous") { page-- }
                    if ((page + 1) * 20 < total) Chip("Next") { page++ }
                }
            }
        }
    }
}

@Composable
fun Chip(text: String, active: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.panel().background(if (active) Accent else Color.Transparent).clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 7.dp)) {
        Text(text, color = if (active) Color.Black else Color.White, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
fun SearchBox(value: String, hint: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    Box(modifier.panel().padding(horizontal = 14.dp, vertical = 10.dp)) {
        if (value.isEmpty()) Text(hint, color = Color.Gray, fontSize = 14.sp)
        BasicTextField(value, onChange, singleLine = true, cursorBrush = SolidColor(Accent),
            textStyle = TextStyle(color = Color.White, fontSize = 14.sp), modifier = Modifier.fillMaxWidth())
    }
}
