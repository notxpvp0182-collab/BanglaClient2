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
import com.banglasmp.banglaclient.bangla.Content
import com.banglasmp.banglaclient.bangla.ContentType
import com.banglasmp.banglaclient.bangla.Installed
import com.banglasmp.banglaclient.game.version.installed.Version
import java.util.concurrent.ConcurrentHashMap

private const val API = "https://api.modrinth.com/v2"
private data class Hit(val id: String, val title: String, val author: String, val desc: String, val icon: String, val downloads: Long)
private data class Release(val id: String, val number: String, val url: String, val name: String, val size: Long, val sha1: String, val deps: List<String>)

private val releases = ConcurrentHashMap<String, Release>()

private fun size(bytes: Long) = if (bytes >= 1_048_576) "%.1f MB".format(bytes / 1_048_576f) else "${bytes / 1024} KB"

/** এই ভার্সন ও loader-এর সাথে মেলে এমন সর্বশেষ ফাইল; না থাকলে null */
private suspend fun release(id: String, type: ContentType, mc: String, loader: String?): Release? {
    val key = "$id|$mc|$loader|${type.name}"
    releases[key]?.let { return it }
    val list = JSONArray(GLOBAL_CLIENT.get("$API/project/$id/version") {
        parameter("game_versions", JSONArray(listOf(mc)).toString())
        if (type == ContentType.Mod && loader != null) parameter("loaders", JSONArray(listOf(loader)).toString())
    }.safeBodyAsText())
    val version = list.optJSONObject(0) ?: return null
    val files = version.getJSONArray("files")
    val file = (0 until files.length()).map { files.getJSONObject(it) }.let { all -> all.firstOrNull { it.optBoolean("primary") } ?: all.first() }
    val deps = version.getJSONArray("dependencies")
    return Release(
        version.getString("id"), version.getString("version_number"), file.getString("url"),
        File(file.getString("filename")).name, file.getLong("size"), file.getJSONObject("hashes").getString("sha1"),
        (0 until deps.length()).map { deps.getJSONObject(it) }
            .filter { it.optString("dependency_type") == "required" && !it.isNull("project_id") }
            .map { it.getString("project_id") }
    ).also { releases[key] = it }
}

/** যাচাই করা ডাউনলোড; একই ভার্সন দ্বিতীয়বার নামায় না, পুরোনো ফাইল ব্যাকআপে যায় */
private suspend fun install(hit: Hit, type: ContentType, mc: String, loader: String?, dir: File, seen: MutableSet<String>) {
    if (!seen.add(hit.id)) return
    val release = checkNotNull(release(hit.id, type, mc, loader)) { "No file for $mc ${loader.orEmpty()}" }
    val old = Content.entry(dir, hit.id)
    if (old?.optString("versionId") != release.id) {
        val target = File(File(dir, type.folder), release.name)
        val exists = target.exists() || File(target.path + ".disabled").exists()
        if (!exists) {
            val bytes = GLOBAL_CLIENT.get(release.url).bodyAsBytes()
            val sha = MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }
            check(sha == release.sha1) { "Download corrupted" }
            target.parentFile?.mkdirs()
            target.writeBytes(bytes)
        }
        old?.optString("path")?.let { File(dir, it) }?.takeIf { it != target }?.let { previous ->
            listOf(previous, File(previous.path + ".disabled")).filter { it.isFile }.forEach {
                val backup = File(dir, ".bangla_backup").apply { mkdirs() }
                it.renameTo(File(backup, it.name))
            }
        }
        Content.record(dir, hit.id, JSONObject().put("title", hit.title).put("author", hit.author)
            .put("versionId", release.id).put("number", release.number).put("path", target.relativeTo(dir).path))
    }
    //dependency-গুলো সব মোড
    release.deps.forEach { dep ->
        if (type == ContentType.Mod && Content.entry(dir, dep) == null) {
            val info = JSONObject(GLOBAL_CLIENT.get("$API/project/$dep").safeBodyAsText())
            install(Hit(dep, info.getString("title"), "", "", "", 0), type, mc, loader, dir, seen)
        }
    }
}

private val installing = mutableSetOf<String>()

@Composable
fun BanglaBrowse(onAdvanced: () -> Unit) {
    val current by VersionsManager.currentVersion.collectAsState()
    var tab by remember { mutableStateOf("Mods") }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Browse", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Heading)
            listOf("Installed", "Mods", "Resource Packs", "Shaders").forEach { Chip(it, it == tab) { tab = it } }
            Chip("Data Packs / Modpacks", onClick = onAdvanced)
        }
        val version = current
        if (version == null) Text("Create or select a profile first.", color = Color.White)
        else key(version.getVersionName(), tab) {
            if (tab == "Installed") InstalledPage(version)
            else SearchPage(version, ContentType.entries.first { it.label == tab })
        }
    }
}

@Composable
private fun ColumnScope.SearchPage(version: Version, type: ContentType) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mc = version.getVersionInfo()?.minecraftVersion
    val loader = version.getVersionInfo()?.primaryLoader?.loader?.displayName?.lowercase()
    val dir = version.getGameDir()
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf("relevance") }
    var page by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("Loading...") }
    var changes by remember { mutableIntStateOf(0) }
    val hits by produceState(emptyList<Hit>(), query, sort, page) {
        delay(400)
        status = "Loading..."
        try {
            val facets = JSONArray().put(JSONArray().put("project_type:${type.project}"))
            mc?.let { facets.put(JSONArray().put("versions:$it")) }
            if (type == ContentType.Mod) loader?.let { facets.put(JSONArray().put("categories:$it")) }
            val json = JSONObject(GLOBAL_CLIENT.get("$API/search") {
                parameter("query", query); parameter("facets", facets.toString()); parameter("index", sort)
                parameter("limit", 15); parameter("offset", page * 15)
            }.safeBodyAsText())
            total = json.getInt("total_hits")
            val array = json.getJSONArray("hits")
            value = (0 until array.length()).map { array.getJSONObject(it) }.map {
                Hit(it.getString("project_id"), it.getString("title"), it.optString("author"),
                    it.optString("description"), it.optString("icon_url"), it.optLong("downloads"))
            }
            status = "$total results for ${mc ?: "any version"} ${if (type == ContentType.Mod) loader.orEmpty() else ""}, page ${page + 1}"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            value = emptyList()
            status = "Could not load: ${e.message?.take(80)}"
        }
    }
    val sorts = listOf("relevance" to "Best match", "downloads" to "Popular", "updated" to "Updated")
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SearchBox(query, "Search ${type.label.lowercase()}...", Modifier.weight(1f)) { query = it; page = 0 }
        sorts.forEach { (id, label) -> Chip(label, sort == id) { sort = id; page = 0 } }
    }
    Text(status, color = Color.LightGray, fontSize = 12.sp)
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(hits, key = { it.id }) { hit ->
            val latest by produceState<Result<Release?>?>(null, hit.id) {
                value = try {
                    Result.success(mc?.let { release(hit.id, type, it, loader) })
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
            val file = latest?.getOrNull()
            val have = remember(changes) { Content.entry(dir, hit.id) }
            var busy by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().panel().padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AsyncImage(model = hit.icon, contentDescription = null, modifier = Modifier.size(40.dp))
                Column(Modifier.weight(1f)) {
                    Text("${hit.title}  ·  ${hit.author}", color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(hit.desc, color = Color.Gray, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${hit.downloads / 1000}K downloads" + when {
                            file != null -> "  |  ${size(file.size)}  |  ${file.number}"
                            latest == null -> "  |  checking..."
                            latest?.isFailure == true -> "  |  could not check"
                            else -> "  |  not compatible"
                        },
                        color = Color.Gray, fontSize = 11.sp, maxLines = 1
                    )
                }
                val done = have != null && file != null && have.optString("versionId") == file.id
                Chip(when { busy -> "Installing..."; done -> "Installed"; have != null -> "Update"; else -> "Install" }, done) {
                    val key = "${dir.path}|${hit.id}"
                    if (!done && !busy && file != null && mc != null && installing.add(key)) {
                        busy = true
                        scope.launch {
                            val message = try {
                                withContext(Dispatchers.IO) { install(hit, type, mc, loader, dir, mutableSetOf()) }
                                "Installed ${hit.title}"
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                "Failed: ${e.message}"
                            } finally {
                                installing.remove(key)
                            }
                            busy = false
                            changes++
                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (page > 0) Chip("Previous") { page-- }
                if ((page + 1) * 15 < total) Chip("Next") { page++ }
            }
        }
    }
}

@Composable
private fun ColumnScope.InstalledPage(version: Version) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dir = version.getGameDir()
    var type by remember { mutableStateOf<ContentType?>(null) }
    var state by remember { mutableStateOf<Boolean?>(null) }
    var query by remember { mutableStateOf("") }
    var changes by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf(emptySet<File>()) }
    var removing by remember { mutableStateOf(emptyList<Installed>()) }
    val all by produceState(emptyList<Installed>(), changes) { value = withContext(Dispatchers.IO) { Content.list(dir) } }
    val shown = all.filter { (type == null || it.type == type) && (state == null || it.enabled == state) && it.name.contains(query, true) }
    fun apply(items: List<Installed>, enabled: Boolean) {
        scope.launch {
            val failed = withContext(Dispatchers.IO) {
                //একই options.txt বারবার বদলায় বলে একটা একটা করে
                items.count { !Content.setEnabled(dir, it, enabled) }
            }
            if (failed > 0) Toast.makeText(context, "$failed item(s) could not be changed", Toast.LENGTH_LONG).show()
            selected = emptySet()
            changes++
        }
    }

    Text("Profile: ${version.getVersionName()}" + if (version.isIsolation()) "" else "  (shared folder: isolation is off)",
        color = Color.LightGray, fontSize = 12.sp)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SearchBox(query, "Search installed...", Modifier.width(170.dp)) { query = it }
        Chip("All", type == null) { type = null }
        ContentType.entries.forEach { Chip(it.label, type == it) { type = it } }
        Chip(when (state) { true -> "Enabled only"; false -> "Disabled only"; null -> "Any state" }) {
            state = when (state) { null -> true; true -> false; false -> null }
        }
    }
    val chosen = all.filter { it.file in selected }
    if (chosen.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Chip("Enable ${chosen.size}") { apply(chosen, true) }
        Chip("Disable") { apply(chosen, false) }
        Chip("Uninstall") { removing = chosen }
    }
    if (shown.isEmpty()) Text("Nothing installed here yet.", color = Color.Gray)
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(shown, key = { it.file.path }) { item ->
            Row(Modifier.fillMaxWidth().panel().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Checkbox(item.file in selected, { selected = if (it) selected + item.file else selected - item.file })
                Column(Modifier.weight(1f)) {
                    Text(item.name, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOf(item.type.label, item.version, item.author, size(item.file.length())).filter { it.isNotEmpty() }.joinToString("  |  "),
                        color = Color.Gray, fontSize = 11.sp, maxLines = 1)
                }
                Switch(item.enabled, { apply(listOf(item), it) }, colors = SwitchDefaults.colors(checkedTrackColor = Accent))
                Chip("Delete") { removing = listOf(item) }
            }
        }
    }
    if (removing.isNotEmpty()) AlertDialog(
        onDismissRequest = { removing = emptyList() },
        title = { Text("Uninstall ${removing.size} item(s)?") },
        text = { Text(removing.joinToString("\n") { it.name }.take(400)) },
        confirmButton = {
            TextButton(onClick = {
                removing.forEach { if (it.type == ContentType.ResourcePack) Content.setEnabled(dir, it, false); it.file.delete() }
                removing = emptyList(); selected = emptySet(); changes++
            }) { Text("Uninstall") }
        },
        dismissButton = { TextButton(onClick = { removing = emptyList() }) { Text("Cancel") } }
    )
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
