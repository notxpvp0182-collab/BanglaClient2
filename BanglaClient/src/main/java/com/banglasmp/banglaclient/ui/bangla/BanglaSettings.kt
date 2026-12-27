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

import com.banglasmp.banglaclient.R
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import com.banglasmp.banglaclient.path.PathManager
import com.banglasmp.banglaclient.setting.GameSettings
import com.banglasmp.banglaclient.setting.unit.getOrMin
import com.banglasmp.banglaclient.setting.RendererSettings
import com.banglasmp.banglaclient.utils.platform.getMaxMemoryForSettings
import com.banglasmp.banglaclient.utils.platform.getTotalMemory

@Composable
private fun SettingRow(title: String, note: String, control: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().panel().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.sp)
            Text(note, color = Color.Gray, fontSize = 12.sp)
        }
        control()
    }
}

@Composable
private fun Toggle(title: String, note: String, initial: Boolean, save: (Boolean) -> Unit) {
    var on by remember { mutableStateOf(initial) }
    SettingRow(title, note) {
        Switch(on, { on = it; save(it) }, colors = SwitchDefaults.colors(checkedTrackColor = Accent))
    }
}

@Composable
fun BanglaSettings(onAllSettings: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var section by remember { mutableStateOf("Performance") }
    var ram by remember { mutableIntStateOf(GameSettings.ramAllocation.getOrMin()) }
    var resolution by remember { mutableIntStateOf(RendererSettings.resolutionRatio.getValue()) }
    val totalMb = remember { getTotalMemory(context) / 1048576L }
    val maxRam = remember { getMaxMemoryForSettings(context).toFloat().coerceAtLeast(512f) }

    Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.width(150.dp).fillMaxHeight().panel().verticalScroll(rememberScrollState()).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                "Appearance" to R.drawable.ic_image_outlined, "Launch" to R.drawable.ic_rocket_launch_filled,
                "Performance" to R.drawable.ic_settings_filled, "Display" to R.drawable.ic_videogame_asset_outlined,
                "Storage" to R.drawable.ic_folder_outlined
            ).forEach { (name, icon) ->
                val active = name == section
                Row(
                    Modifier.fillMaxWidth().height(44.dp).clip(PanelShape)
                        .background(if (active) Color(0xFF12301F) else Color.Transparent).clickable { section = name },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(Modifier.width(3.dp).fillMaxHeight().background(if (active) Accent else Color.Transparent))
                    Icon(painterResource(icon), null, Modifier.size(18.dp), tint = if (active) Accent else Color.LightGray)
                    Text(name, color = Color.White, fontSize = 13.sp)
                }
            }
            Text("Auto-save on\nMemory: $totalMb MB", color = Color.Gray, fontSize = 11.sp)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Memory" to "$ram MB", "Resolution" to "$resolution%", "Renderer" to "Auto").forEach { (label, value) ->
                    Column(Modifier.weight(1f).panel().padding(12.dp)) {
                        Text(label, color = Color.LightGray, fontSize = 12.sp)
                        Text(value, color = Color.White, fontSize = 17.sp, fontFamily = Heading, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Text(section, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            when (section) {
                "Appearance" -> {
                    var picker by remember { mutableStateOf(false) }
                    SettingRow("Background", "Official Minecraft artwork or your game's own views") { Chip("Choose") { picker = true } }
                    SettingRow("Theme and language", "Colors, custom image and more") { Chip("Open", onClick = onAllSettings) }
                    if (picker) BackgroundPicker { picker = false }
                }
                "Launch" -> {
                    Toggle("Show log while launching", "Turn off for less lag", GameSettings.showLogAutomatic.getValue()) { GameSettings.showLogAutomatic.save(it) }
                    Toggle("Skip game file check", "Off is safer: broken files get repaired", GameSettings.skipGameIntegrityCheck.getValue()) { GameSettings.skipGameIntegrityCheck.save(it) }
                }
                "Performance" -> {
                    SettingRow("Game RAM: $ram MB", "Small phones are limited to 768 MB at launch") {
                        Slider(ram.toFloat().coerceIn(256f, maxRam), { ram = it.toInt() / 64 * 64 }, valueRange = 256f..maxRam,
                            onValueChangeFinished = { GameSettings.ramAllocation.save(ram) }, modifier = Modifier.width(180.dp))
                    }
                    Toggle("Sustained performance", "Less overheating, lower peak speed", RendererSettings.sustainedPerformance.getValue()) { RendererSettings.sustainedPerformance.save(it) }
                    SettingRow("Renderer and Java", "Automatic by default") { Chip("Open", onClick = onAllSettings) }
                }
                "Display" -> {
                    SettingRow("Game resolution: $resolution%", "Lower gives more FPS") {
                        Slider(resolution.toFloat().coerceIn(25f, 100f), { resolution = it.toInt() }, valueRange = 25f..100f,
                            onValueChangeFinished = { RendererSettings.resolutionRatio.save(resolution) }, modifier = Modifier.width(180.dp))
                    }
                    Toggle("Full screen", "Use the whole display", RendererSettings.gameFullScreen.getValue()) { RendererSettings.gameFullScreen.save(it) }
                }
                else -> SettingRow("Launcher cache", "Downloaded artwork and temporary files. Worlds are not touched") {
                    Chip("Clear") {
                        scope.launch {
                            withContext(Dispatchers.IO) { PathManager.DIR_CACHE.listFiles()?.forEach { it.deleteRecursively() } }
                            Toast.makeText(context, "Cache cleared", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            Chip("All settings", onClick = onAllSettings)
        }
    }
}
