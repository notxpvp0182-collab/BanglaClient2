package com.banglasmp.banglaclient.ui.bangla

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.banglasmp.banglaclient.R
import com.banglasmp.banglaclient.setting.*
import com.banglasmp.banglaclient.setting.enums.*
import com.banglasmp.banglaclient.setting.unit.getOrMin
import com.banglasmp.banglaclient.ui.screens.NormalNavKey
import com.banglasmp.banglaclient.ui.theme.ColorThemeType
import com.banglasmp.banglaclient.utils.platform.getTotalMemory
import com.banglasmp.banglaclient.utils.platform.getMaxMemoryForSettings
import com.banglasmp.banglaclient.viewmodel.LocalBackgroundViewModel
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.launch

@Composable
private fun SettingRow(title: String, note: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().panel().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        if (note.isNotEmpty()) Text(note, color = Muted, fontSize = 12.sp)
        content()
    }
}
@Composable
private fun Toggle(title: String, note: String, value: Boolean, save: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().panel().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = Ink, fontSize = 14.sp)
            Text(note, color = Muted, fontSize = 11.sp)
        }
        Switch(value, save, colors = SwitchDefaults.colors(checkedTrackColor = Accent))
    }
}
@Composable
private fun Options(names: List<String>, current: Int, save: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        names.forEachIndexed { i, name -> Chip(name, current == i) { save(i) } }
    }
}
@Composable
fun BanglaSettings(onSettings: (NormalNavKey.Settings) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val background = LocalBackgroundViewModel.current
    var section by rememberSaveable { mutableStateOf("Appearance") }
    var picker by remember { mutableStateOf(false) }
    var ram by remember { mutableIntStateOf(GameSettings.ramAllocation.getOrMin()) }
    var resolution by remember { mutableIntStateOf(RendererSettings.resolutionRatio.getValue()) }
    val maxRam = remember { getMaxMemoryForSettings(context).toFloat().coerceAtLeast(512f) }
    val importImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch { background?.import(context, uri) }
    }
    val sections = listOf("Appearance", "Launch", "Performance", "Display", "Controls", "Storage")
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp)) {
        val compact = maxWidth < 560.dp
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!compact) Column(Modifier.width(140.dp).fillMaxHeight().panel().verticalScroll(rememberScrollState()).padding(9.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Settings", color = Ink, fontFamily = Heading, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                sections.forEach { name -> Chip(name, section == name) { section = name } }
                Spacer(Modifier.height(16.dp))
                Text("✓ Auto-save enabled", color = Accent, fontSize = 11.sp)
                Text("Android 8.0+\nSystem memory\n" + (getTotalMemory(context) / 1048576L).toString() + " MB", color = Muted, fontSize = 11.sp)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                if (compact) Options(sections, sections.indexOf(section)) { section = sections[it] }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val renderer = RendererSettings.renderer.state.ifBlank { "Auto" }
                    listOf("Memory" to "$ram MB", "Display" to "$resolution%", "Renderer" to renderer).forEach { (name, value) ->
                        Column(Modifier.weight(1f).panel().padding(10.dp)) {
                            Text(name, color = Muted, fontSize = 11.sp)
                            Text(value, color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
                        }
                    }
                }
                Text(section, color = Ink, fontFamily = Heading, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                when (section) {
                    "Appearance" -> {
                        SettingRow("Color theme", "Choose dark, light, or follow your device") {
                            Options(listOf("Dark", "Light", "System"), DarkMode.entries.indexOf(LauncherSettings.launcherDarkMode.state)) {
                                LauncherSettings.launcherDarkMode.save(DarkMode.entries[it])
                            }
                        }
                        val colors = listOf(ColorThemeType.VERDANTFIELD, ColorThemeType.GLACIER, ColorThemeType.VELVET_ROSE,
                            ColorThemeType.EMBERMIRE, ColorThemeType.MISTWAVE)
                        SettingRow("Accent color", "Used throughout the launcher") {
                            Options(listOf("Green", "Blue", "Rose", "Amber", "Violet"), colors.indexOf(LauncherSettings.launcherColorTheme.state)) {
                                LauncherSettings.launcherColorTheme.save(colors[it])
                            }
                        }
                        SettingRow("Interface shape", "Choose rounded glass or square corners") {
                            Options(listOf("BanglaGlass", "Minecraft"), if (LauncherSettings.squarePanels.state) 1 else 0) {
                                LauncherSettings.squarePanels.save(it == 1)
                            }
                        }
                        SettingRow("Background", "Forest artwork, installed game panoramas, or your own image") {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Chip("Gallery") { picker = true }
                                Chip("Import image") { importImage.launch("image/*") }
                                Chip("Use built-in") { scope.launch { background?.delete(); BackgroundChoice.set(context, "forest") } }
                            }
                        }
                        var opacity by remember { mutableIntStateOf(LauncherSettings.launcherBackgroundOpacity.getValue()) }
                        SettingRow("Panel opacity · $opacity%", "Increase for stronger text contrast") {
                            Slider(opacity.toFloat().coerceIn(55f, 100f), { opacity = it.toInt() }, valueRange = 55f..100f,
                                onValueChangeFinished = { LauncherSettings.launcherBackgroundOpacity.save(opacity) })
                        }
                        Toggle("Page animations", "Animate navigation and dialogs", LauncherSettings.launcherSwapAnimEnabled.state) { LauncherSettings.launcherSwapAnimEnabled.save(it) }
                        Toggle("Bottom navigation", "Keep Home, Browse, Accounts and More in reach", LauncherSettings.showLauncherDock.state) { LauncherSettings.showLauncherDock.save(it) }
                        Toggle("Panorama rotation", "Rotate installed game views every 15 seconds", LauncherSettings.artworkMotion.state) { LauncherSettings.artworkMotion.save(it) }
                        Toggle("Seasonal effects", "Disable for a quieter interface", LauncherSettings.launcherFestivalEffects.state) { LauncherSettings.launcherFestivalEffects.save(it) }
                        SettingRow("Language", stringResource(LauncherSettings.launcherLanguage.state.textRes)) {
                            Chip("Languages") { onSettings(NormalNavKey.Settings.Launcher) }
                        }
                    }
                    "Launch" -> {
                        Toggle("Live launch log", "Show output while the game starts", GameSettings.showLogAutomatic.state) { GameSettings.showLogAutomatic.save(it) }
                        Toggle("Check game files", "Repair missing files before launch", !GameSettings.skipGameIntegrityCheck.state) { GameSettings.skipGameIntegrityCheck.save(!it) }
                        Toggle("Isolate profiles", "Separate worlds, mods and settings for new profiles", GameSettings.versionIsolation.state) { GameSettings.versionIsolation.save(it) }
                        Toggle("Automatic Java", "Select a runtime for the game version", GameSettings.autoPickJavaRuntime.state) { GameSettings.autoPickJavaRuntime.save(it) }
                        Chip("Java runtimes") { onSettings(NormalNavKey.Settings.JavaManager) }
                        Chip("Game and plugin settings") { onSettings(NormalNavKey.Settings.Game) }
                    }
                    "Performance" -> {
                        SettingRow("Game memory · $ram MB", "Available range depends on this device and process architecture") {
                            Slider(ram.toFloat().coerceIn(256f, maxRam), { ram = (it.toInt() / 64 * 64).coerceAtLeast(256) },
                                valueRange = 256f..maxRam, onValueChangeFinished = { GameSettings.ramAllocation.save(ram) })
                        }
                        Toggle("Sustained performance", "Request steadier performance on supported devices", RendererSettings.sustainedPerformance.state) { RendererSettings.sustainedPerformance.save(it) }
                        Chip("Renderers and driver plugins") { onSettings(NormalNavKey.Settings.Renderer) }
                        Chip("Java runtimes") { onSettings(NormalNavKey.Settings.JavaManager) }
                    }
                    "Display" -> {
                        SettingRow("Game resolution · $resolution%", "Lower resolutions can improve frame rate") {
                            Slider(resolution.toFloat().coerceIn(25f, 100f), { resolution = it.toInt() }, valueRange = 25f..100f,
                                onValueChangeFinished = {
                                    RendererSettings.resolutionRule.save(ResolutionRule.PERCENTAGE)
                                    RendererSettings.resolutionRatio.save(resolution)
                                })
                        }
                        Toggle("Game fullscreen", "Use the full display", RendererSettings.gameFullScreen.state) { RendererSettings.gameFullScreen.save(it) }
                        Toggle("Maximum refresh rate", "Request the fastest supported refresh rate", RendererSettings.requestMaxRefreshRate.state) { RendererSettings.requestMaxRefreshRate.save(it) }
                        Chip("Advanced display") { onSettings(NormalNavKey.Settings.Renderer) }
                    }
                    "Controls" -> {
                        SettingRow("Mouse cursor", "Import cursor images and adjust their click position") {
                            Chip("Customize cursors") { onSettings(NormalNavKey.Settings.Control) }
                        }
                        var size by remember { mutableIntStateOf(ControlSettings.mouseSize.getValue()) }
                        SettingRow("Cursor size · $size dp", "") {
                            Slider(size.toFloat(), { size = it.toInt() }, valueRange = 5f..50f,
                                onValueChangeFinished = { ControlSettings.mouseSize.save(size) })
                        }
                        Toggle("Show cursor", "Display the virtual mouse pointer", !ControlSettings.hideMouse.state) { ControlSettings.hideMouse.save(!it) }
                        Toggle("Physical mouse", "Enable hardware mouse input", ControlSettings.physicalMouseMode.state) { ControlSettings.physicalMouseMode.save(it) }
                        SettingRow("Touch mode", "") {
                            Options(listOf("Trackpad", "Direct touch"), if (ControlSettings.mouseControlMode.state == MouseControlMode.SLIDE) 0 else 1) {
                                ControlSettings.mouseControlMode.save(if (it == 0) MouseControlMode.SLIDE else MouseControlMode.CLICK)
                            }
                        }
                        Chip("Touch layout editor") { onSettings(NormalNavKey.Settings.ControlManager) }
                        Chip("Gamepad mappings") { onSettings(NormalNavKey.Settings.Gamepad) }
                    }
                    "Storage" -> {
                        SettingRow("Profiles and files", "Manage game folders and imported packs through the existing file manager") {
                            Chip("Game storage") { onSettings(NormalNavKey.Settings.Game) }
                        }
                        Chip("Launcher maintenance") { onSettings(NormalNavKey.Settings.Launcher) }
                        Chip("About and licenses") { onSettings(NormalNavKey.Settings.AboutInfo) }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
    if (picker) BackgroundPicker { picker = false }
}
