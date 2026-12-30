package dev.colorcc.app

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.shapes.Capsule
import dev.colorcc.Palette
import dev.colorcc.app.ui.components.AmbientBackdrop
import dev.colorcc.app.ui.components.CardShape
import dev.colorcc.app.ui.components.ChoiceDialog
import dev.colorcc.app.ui.components.ChoiceOption
import dev.colorcc.app.ui.components.ChoiceRow
import dev.colorcc.app.ui.components.ColorSwatchRow
import dev.colorcc.app.ui.components.CustomColorPickerDialog
import dev.colorcc.app.ui.components.FloatSliderRow
import dev.colorcc.app.ui.components.GlassContainer
import dev.colorcc.app.ui.components.IntSliderRow
import dev.colorcc.app.ui.components.LiquidButton
import dev.colorcc.app.ui.components.LocalBackdrop
import dev.colorcc.app.ui.components.LocalHasWallpaperAccess
import dev.colorcc.app.ui.components.RowDivider
import dev.colorcc.app.ui.components.SectionLabel
import dev.colorcc.app.ui.components.ToggleRow
import dev.colorcc.app.ui.components.WallpaperBackdropProvider
import dev.colorcc.app.ui.components.openAllFilesAccessSettings
import dev.colorcc.app.ui.theme.Accent
import dev.colorcc.app.ui.theme.OnInk
import dev.colorcc.app.ui.theme.OnInkMuted
import dev.colorcc.app.ui.theme.Positive
import dev.colorcc.app.ui.theme.QsGlassTheme
import dev.colorcc.app.ui.theme.Warning
import dev.colorcc.app.ui.theme.onTint
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import dev.luminaqs.R
import dev.colorcc.settings.ControlSettings
import kotlinx.coroutines.launch

private enum class QsTab(val label: String, val icon: ImageVector) {
    STUDIO("Studio", Icons.Rounded.AutoAwesome),
    LAYOUT("Layout", Icons.Rounded.Dashboard),
    NOTIFS("Notifs", Icons.Rounded.Notifications),
    ICONS("Icons", Icons.Rounded.SignalCellularAlt),
    SYSTEM("System", Icons.Rounded.Settings)
}

private val ICON_SWATCHES = intArrayOf(
    Palette.BLUE, 0xFF34C759.toInt(), 0xFFFF9500.toInt(), 0xFFFF2D55.toInt(),
    0xFFAF52DE.toInt(), 0xFF5AC8FA.toInt(), 0xFF00C7BE.toInt(), 0xFFFFCC00.toInt()
)
private val TUNE_TITLES = arrayOf("Glass Tint", "Edge Shine", "Rim Width", "Edge Glow", "Frost / Diffusion", "Colour Strength", "Thickness / Depth")
private val VISIBLE_TUNE_INDICES = intArrayOf(0, 1, 3, 5, 6)
private val TUNE_MIN = floatArrayOf(0.0f, 0.0f, 0.4f, 0.0f, 0.0f, 0.3f, 0.0f)
private val TUNE_MAX = floatArrayOf(2.5f, 2.0f, 2.2f, 2.0f, 1.6f, 1.7f, 2.5f)
private val SmoothEnterEasing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)

class LiquidQsActivity : ComponentActivity() {
    private var resumeTick by mutableIntStateOf(0)
    override fun onResume() { super.onResume(); resumeTick++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        window.isNavigationBarContrastEnforced = false
        setContent {
            val store = remember { QsStoreBridge(applicationContext) }
            DisposableEffect(store) { store.start(); onDispose { store.stop() } }
            val dark = isSystemInDarkTheme()
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            QsGlassTheme(accentColor = Color(store.accentArgb() or 0xFF000000.toInt()), dark = dark) {
                WallpaperBackdropProvider(resumeTick = resumeTick) {
                    QsStudioRoot(store)
                }
            }
        }
    }
}

@Composable
private fun QsStudioRoot(store: QsStoreBridge) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(QsTab.STUDIO) }
    var showDevSettings by remember { mutableStateOf(false) }
    val floatDrafts = remember { mutableStateMapOf<String, Float>() }
    val intDrafts = remember { mutableStateMapOf<String, Int>() }
    var dialogTag by remember { mutableStateOf<String?>(null) }

    var checkingUpdate by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<UpdateCheckResult?>(null) }
    var generatingLogs by remember { mutableStateOf(false) }
    var logReport by remember { mutableStateOf<LogReport?>(null) }

    val running = store.isRunning()
    val hasWallpaper = LocalHasWallpaperAccess.current
    val accent = Accent
    val look = store.number("look")
    val mat = store.tunesMatrix()
    val safeLook = look.coerceIn(0, 2)

    val lookLabels = listOf("Liquid", "Frosted", "Opaque", "Plain", "Pure Outline")
    val plainLabels = listOf("Auto (Follow Theme)", "White", "Black")
    val blurLabels = listOf("Light", "Normal", "Strong", "Custom")
    val iconColorLabels = listOf("Default Blue", "System Accent", "Custom Colour")
    val rowLabels = listOf("1 Row", "2 Rows", "3 Rows", "4 Rows")
    val landDensityLabels = listOf("Compact", "Balanced", "Cozy")
    val hapticStyleLabels = listOf("Crisp Tick", "Glass Tap", "Soft Thud", "Double Pulse")

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bgBackdrop = rememberLayerBackdrop()
    val listState = rememberLazyListState()

    LaunchedEffect(activeTab) { listState.scrollToItem(0) }

    Box(Modifier.fillMaxSize()) {
        AmbientBackdrop(Modifier.fillMaxSize().layerBackdrop(bgBackdrop))
        CompositionLocalProvider(LocalBackdrop provides bgBackdrop) {
            Column(Modifier.fillMaxSize()) {
                // Sleek Top Bar (tapping app version opens Developer Settings)
                Row(
                    Modifier.fillMaxWidth().padding(top = statusTop + 10.dp, start = 18.dp, end = 18.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("LuminaQS", style = MaterialTheme.typography.headlineMedium, color = OnInk, fontWeight = FontWeight.Bold)
                        Row(
                            Modifier
                                .clip(Capsule())
                                .clickable { showDevSettings = true }
                                .padding(vertical = 2.dp, horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(Modifier.size(7.dp).background(if (running) Positive else Warning, CircleShape))
                            Text(
                                if (running) "Live sync · v${SystemTools.CURRENT_VERSION} · Dev" else "Enable in Vector/LSPosed · v${SystemTools.CURRENT_VERSION}",
                                style = MaterialTheme.typography.bodySmall,
                                color = OnInkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        LiquidButton(
                            { store.openLiveQs { Toast.makeText(context, "Swipe down from top-right to open real QS", Toast.LENGTH_SHORT).show() } },
                            LocalBackdrop.current, Modifier.size(40.dp), height = 40.dp, horizontalPadding = 0.dp
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Open Live QS", tint = OnInk, modifier = Modifier.size(18.dp))
                        }
                        LiquidButton({
                            AlertDialog.Builder(context)
                                .setTitle("Restart System UI")
                                .setMessage("Reload status bar, Quick Settings, and notifications.")
                                .setPositiveButton("Restart") { _, _ ->
                                    store.restartSystemUi { ok ->
                                        Toast.makeText(context, if (ok) "System UI restarted" else "Root access denied", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .setNegativeButton("Cancel", null)
                                .show()
                        }, LocalBackdrop.current, Modifier.size(40.dp), tint = accent, height = 40.dp, horizontalPadding = 0.dp) {
                            Icon(Icons.Rounded.Refresh, "Restart System UI", tint = onTint(accent), modifier = Modifier.size(19.dp))
                        }
                    }
                }

                // Smooth Scrolling Tab Content
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = {
                        fadeIn(tween(220, easing = SmoothEnterEasing)) togetherWith
                            fadeOut(tween(140, easing = SmoothEnterEasing))
                    },
                    label = "tabBody",
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) { tab ->
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = navBottom + 86.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!hasWallpaper && tab == QsTab.STUDIO) {
                            item(key = "wallpaper_access") {
                                GlassContainer(CardShape, Modifier.fillMaxWidth()) {
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(36.dp).clip(CircleShape).background(accent.copy(alpha = 0.24f)), contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.Wallpaper, null, tint = OnInk, modifier = Modifier.size(18.dp))
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text("Live Wallpaper Backdrop", style = MaterialTheme.typography.titleSmall, color = OnInk)
                                            Text("Allow All Files Access to render your real wallpaper behind settings", style = MaterialTheme.typography.bodySmall, color = OnInkMuted)
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        LiquidButton({ openAllFilesAccessSettings(context) }, LocalBackdrop.current, tint = accent, height = 34.dp, horizontalPadding = 12.dp) {
                                            Text("Allow", style = MaterialTheme.typography.labelLarge, color = onTint(accent))
                                        }
                                    }
                                }
                            }
                        }

                        when (tab) {
                            QsTab.STUDIO -> {
                                item(key = "presets_lbl") { SectionLabel("One-Tap Presets", Icons.Rounded.AutoAwesome) }
                                item(key = "presets_row") {
                                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        GLASS_PRESETS.forEach { preset ->
                                            LiquidButton({ floatDrafts.clear(); store.applyPreset(preset) }, LocalBackdrop.current, height = 36.dp, horizontalPadding = 14.dp) {
                                                Text(preset.name, style = MaterialTheme.typography.labelLarge, color = OnInk)
                                            }
                                        }
                                    }
                                }
                                item(key = "mat_lbl") { SectionLabel("Material & Background Blur", Icons.Rounded.AutoAwesome) }
                                item(key = "mat_card") {
                                    GlassContainer {
                                        ChoiceRow("Glass Style", lookLabels[look.coerceIn(0, 4)]) { dialogTag = "look" }
                                        if (look == 3) {
                                            RowDivider()
                                            ChoiceRow("Plain Colour", plainLabels[store.number(ControlSettings.KEY_PLAIN).coerceIn(0, 2)]) { dialogTag = "plain" }
                                        }
                                        RowDivider()
                                        val blurMode = store.number("blur").coerceIn(0, 3)
                                        ChoiceRow("Background Blur", blurLabels[blurMode]) { dialogTag = "blur" }
                                        if (blurMode == 3) {
                                            RowDivider()
                                            FloatSliderRow("Custom Blur Strength", "", store.decimal("blurCustom", 1.0f), 1.0f, 0.0f, 2.5f, { "${(it * 100).toInt()}%" }, { floatDrafts["blurCustom"] = it }, { floatDrafts.remove("blurCustom"); store.putFloat("blurCustom", it) }, { floatDrafts.remove("blurCustom"); store.putFloat("blurCustom", 1.0f) })
                                        }
                                    }
                                }
                                if (look == 4) {
                                    item(key = "outline_lbl") { SectionLabel("Pure Outline Tuning", Icons.Rounded.Tune) }
                                    item(key = "outline_card") {
                                        GlassContainer {
                                            FloatSliderRow("Outline Border Brightness", "Crisp hairline border brightness", store.decimal(ControlSettings.OUTLINE_BORDER_ALPHA, 0.36f), 0.36f, 0.05f, 0.90f, { "${(it * 100).toInt()}%" }, { floatDrafts[ControlSettings.OUTLINE_BORDER_ALPHA] = it }, { floatDrafts.remove(ControlSettings.OUTLINE_BORDER_ALPHA); store.putFloat(ControlSettings.OUTLINE_BORDER_ALPHA, it) }, { floatDrafts.remove(ControlSettings.OUTLINE_BORDER_ALPHA); store.putFloat(ControlSettings.OUTLINE_BORDER_ALPHA, 0.36f) })
                                            RowDivider()
                                            FloatSliderRow("Glass Interior Tint Opacity", "Translucent dark fill inside outline", store.decimal(ControlSettings.OUTLINE_FILL_ALPHA, 0.22f), 0.22f, 0.00f, 0.60f, { "${(it * 100).toInt()}%" }, { floatDrafts[ControlSettings.OUTLINE_FILL_ALPHA] = it }, { floatDrafts.remove(ControlSettings.OUTLINE_FILL_ALPHA); store.putFloat(ControlSettings.OUTLINE_FILL_ALPHA, it) }, { floatDrafts.remove(ControlSettings.OUTLINE_FILL_ALPHA); store.putFloat(ControlSettings.OUTLINE_FILL_ALPHA, 0.22f) })
                                        }
                                    }
                                    item(key = "outline_reset") {
                                        LiquidButton({ floatDrafts.clear(); store.resetTunesForLook(4) }, LocalBackdrop.current, Modifier.fillMaxWidth(), tint = accent, height = 44.dp) {
                                            Text("Reset Pure Outline Defaults", style = MaterialTheme.typography.titleSmall, color = onTint(accent))
                                        }
                                    }
                                } else if (look != 3) {
                                    item(key = "optical_lbl") { SectionLabel("Optical Shader Fine Tuning", Icons.Rounded.Tune) }
                                    item(key = "optical_card") {
                                        GlassContainer {
                                            FloatSliderRow("Lens Refraction", "Optical bending & inner edge prism halo", store.decimal(ControlSettings.GLASS_REFRACTION, 1.0f), 1.0f, 0.0f, 2.0f, { "${(it * 100).toInt()}%" }, { floatDrafts[ControlSettings.GLASS_REFRACTION] = it }, { floatDrafts.remove(ControlSettings.GLASS_REFRACTION); store.putFloat(ControlSettings.GLASS_REFRACTION, it) }, { floatDrafts.remove(ControlSettings.GLASS_REFRACTION); store.putFloat(ControlSettings.GLASS_REFRACTION, 1.0f) })
                                            for (i in VISIBLE_TUNE_INDICES) {
                                                RowDivider()
                                                FloatSliderRow(TUNE_TITLES[i], "", mat[safeLook][i], 1.0f, TUNE_MIN[i], TUNE_MAX[i], { "${(it * 100).toInt()}%" }, { floatDrafts["tune_$i"] = it }, { floatDrafts.remove("tune_$i"); store.setTune(safeLook, i, it) }, { floatDrafts.remove("tune_$i"); store.setTune(safeLook, i, 1.0f) })
                                            }
                                        }
                                    }
                                    item(key = "optical_reset") {
                                        LiquidButton({ floatDrafts.clear(); store.resetTunesForLook(safeLook) }, LocalBackdrop.current, Modifier.fillMaxWidth(), tint = accent, height = 44.dp) {
                                            Text("Reset ${lookLabels[safeLook]} Tuning", style = MaterialTheme.typography.titleSmall, color = onTint(accent))
                                        }
                                    }
                                }
                            }

                            QsTab.LAYOUT -> {
                                item(key = "layout_accent_lbl") { SectionLabel("Accent, Split Gesture & Tile Rows", Icons.Rounded.Dashboard) }
                                item(key = "layout_accent_card") {
                                    GlassContainer {
                                        val colorMode = store.number("iconColours").coerceIn(0, 2)
                                        ChoiceRow("Icon Colours", iconColorLabels[colorMode]) { dialogTag = "iconColours" }
                                        if (colorMode == 2) {
                                            RowDivider()
                                            ColorSwatchRow(ICON_SWATCHES, store.number("customColour"), onOpenCustomPicker = { dialogTag = "customColorPicker" }) { store.putInt("customColour", it) }
                                        }
                                        RowDivider()
                                        IntSliderRow("Pull Split Position", "Top bar split: Left = Notifs · Right = QS", store.number("pullSplit"), 50, 20, 80, "%", { intDrafts["pullSplit"] = it }, { intDrafts.remove("pullSplit"); store.putInt("pullSplit", it) }, { intDrafts.remove("pullSplit"); store.putInt("pullSplit", 50) })
                                        RowDivider()
                                        ChoiceRow("Tile Rows Per Page", rowLabels[(store.number("tileRows") - 1).coerceIn(0, 3)]) { dialogTag = "tileRows" }
                                        RowDivider()
                                        ToggleRow("Media Cover Colors", "Adapts media card tint to album art", store.flag("mediaCoverColors")) { store.putBool("mediaCoverColors", it) }
                                    }
                                }
                                item(key = "port_lbl") { SectionLabel("Portrait Layout Profile", Icons.Rounded.Tune) }
                                item(key = "port_card") {
                                    GlassContainer {
                                        ToggleRow("Portrait Tile Names", "", store.flag("tileNames")) { store.putBool("tileNames", it) }
                                        RowDivider(); ToggleRow("Wide Wi-Fi Pill (Portrait)", "", store.flag(ControlSettings.WIDE_WIFI)) { store.putBool(ControlSettings.WIDE_WIFI, it) }
                                        RowDivider(); ToggleRow("Wide Bluetooth Pill (Portrait)", "", store.flag(ControlSettings.WIDE_BLUETOOTH)) { store.putBool(ControlSettings.WIDE_BLUETOOTH, it) }
                                        RowDivider(); ToggleRow("Wide Mobile Data Pill (Portrait)", "", store.flag(ControlSettings.WIDE_MOBILE_DATA)) { store.putBool(ControlSettings.WIDE_MOBILE_DATA, it) }
                                    }
                                }
                                item(key = "land_lbl") { SectionLabel("Landscape 2-Pane Profile", Icons.Rounded.ScreenRotation) }
                                item(key = "land_card") {
                                    GlassContainer {
                                        ToggleRow("Separate Landscape Arrangement", "Uses independent layout & pills in landscape", store.flag(ControlSettings.LAND_SEPARATE)) { store.putBool(ControlSettings.LAND_SEPARATE, it) }
                                        RowDivider()
                                        ChoiceRow("Landscape 2-Pane Sizing", landDensityLabels[store.number(ControlSettings.LAND_DENSITY).coerceIn(0, 2)]) { dialogTag = "landDensity" }
                                        if (store.flag(ControlSettings.LAND_SEPARATE)) {
                                            RowDivider(); ChoiceRow("Landscape Tile Rows", rowLabels[(store.number(ControlSettings.LAND_TILE_ROWS) - 1).coerceIn(0, 3)]) { dialogTag = "landTileRows" }
                                            RowDivider(); ToggleRow("Landscape Tile Names", "", store.flag(ControlSettings.LAND_TILE_NAMES)) { store.putBool(ControlSettings.LAND_TILE_NAMES, it) }
                                            RowDivider(); ToggleRow("Wide Wi-Fi Pill (Landscape)", "", store.flag(ControlSettings.LAND_WIDE_WIFI)) { store.putBool(ControlSettings.LAND_WIDE_WIFI, it) }
                                            RowDivider(); ToggleRow("Wide Bluetooth Pill (Landscape)", "", store.flag(ControlSettings.LAND_WIDE_BLUETOOTH)) { store.putBool(ControlSettings.LAND_WIDE_BLUETOOTH, it) }
                                            RowDivider(); ToggleRow("Wide Mobile Data Pill (Landscape)", "", store.flag(ControlSettings.LAND_WIDE_MOBILE_DATA)) { store.putBool(ControlSettings.LAND_WIDE_MOBILE_DATA, it) }
                                        }
                                    }
                                }
                            }

                            QsTab.NOTIFS -> {
                                item(key = "notif_lbl") { SectionLabel("Notification Cards & Now Bar", Icons.Rounded.Notifications) }
                                item(key = "notif_card") {
                                    GlassContainer {
                                        ToggleRow("Glass Notifications", "Applies glass material to notification cards", store.flag("notifGlass")) { store.putBool("notifGlass", it) }
                                        RowDivider(); IntSliderRow("Notification Corner Radius", "", store.number("notifRadius"), 34, 0, 48, " dp", { intDrafts["notifRadius"] = it }, { intDrafts.remove("notifRadius"); store.putInt("notifRadius", it) }, { intDrafts.remove("notifRadius"); store.putInt("notifRadius", 34) })
                                        RowDivider(); ToggleRow("Now Bar & Music Player Glass", "Applies glass to One UI media player & Now Bar", store.flag(ControlSettings.NOW_BAR_MEDIA_GLASS)) { store.putBool(ControlSettings.NOW_BAR_MEDIA_GLASS, it) }
                                        RowDivider(); ToggleRow("Footer Glass", "Themes Notification settings & Clear pills", store.flag("footerGlass")) { store.putBool("footerGlass", it) }
                                        RowDivider(); ToggleRow("Independent Notification Glass", "Customize notification glass separately from QS", store.flag(ControlSettings.NOTIF_GLASS_SEPARATE)) { store.putBool(ControlSettings.NOTIF_GLASS_SEPARATE, it) }
                                        if (store.flag(ControlSettings.NOTIF_GLASS_SEPARATE)) {
                                            val nLook = store.number(ControlSettings.NOTIF_GLASS_LOOK).coerceIn(0, 4)
                                            RowDivider(); ChoiceRow("Notification Glass Style", lookLabels[nLook]) { dialogTag = "notifGlassLook" }
                                            if (nLook == 3) {
                                                RowDivider(); ChoiceRow("Notification Plain Colour", plainLabels[store.number(ControlSettings.NOTIF_GLASS_PLAIN).coerceIn(0, 2)]) { dialogTag = "notifGlassPlain" }
                                            } else if (nLook != 4) {
                                                RowDivider(); FloatSliderRow("Notif Glass Tint", "", store.decimal(ControlSettings.NOTIF_GLASS_TINT, 1.0f), 1.0f, 0.0f, 2.5f, { "${(it * 100).toInt()}%" }, { floatDrafts[ControlSettings.NOTIF_GLASS_TINT] = it }, { floatDrafts.remove(ControlSettings.NOTIF_GLASS_TINT); store.putFloat(ControlSettings.NOTIF_GLASS_TINT, it) }, { floatDrafts.remove(ControlSettings.NOTIF_GLASS_TINT); store.putFloat(ControlSettings.NOTIF_GLASS_TINT, 1.0f) })
                                                RowDivider(); FloatSliderRow("Notif Edge Shine", "", store.decimal(ControlSettings.NOTIF_GLASS_SHINE, 1.0f), 1.0f, 0.0f, 2.0f, { "${(it * 100).toInt()}%" }, { floatDrafts[ControlSettings.NOTIF_GLASS_SHINE] = it }, { floatDrafts.remove(ControlSettings.NOTIF_GLASS_SHINE); store.putFloat(ControlSettings.NOTIF_GLASS_SHINE, it) }, { floatDrafts.remove(ControlSettings.NOTIF_GLASS_SHINE); store.putFloat(ControlSettings.NOTIF_GLASS_SHINE, 1.0f) })
                                                RowDivider(); FloatSliderRow("Notif Refraction", "", store.decimal(ControlSettings.NOTIF_GLASS_REFRACTION, 1.0f), 1.0f, 0.0f, 2.0f, { "${(it * 100).toInt()}%" }, { floatDrafts[ControlSettings.NOTIF_GLASS_REFRACTION] = it }, { floatDrafts.remove(ControlSettings.NOTIF_GLASS_REFRACTION); store.putFloat(ControlSettings.NOTIF_GLASS_REFRACTION, it) }, { floatDrafts.remove(ControlSettings.NOTIF_GLASS_REFRACTION); store.putFloat(ControlSettings.NOTIF_GLASS_REFRACTION, 1.0f) })
                                            }
                                        }
                                    }
                                }
                            }

                            QsTab.ICONS -> {
                                item(key = "gb_master_lbl") { SectionLabel("Status Bar Icons (Glyphbar)", Icons.Rounded.SignalCellularAlt) }
                                item(key = "gb_master_card") {
                                    GlassContainer {
                                        ToggleRow(
                                            "Custom Status Bar Icons",
                                            "Restyle Signal, Wi-Fi, 5G, 4G/LTE & System icons",
                                            store.flag(ControlSettings.GB_ENABLED)
                                        ) { store.putBool(ControlSettings.GB_ENABLED, it) }
                                    }
                                }

                                if (store.flag(ControlSettings.GB_ENABLED)) {
                                    item(key = "gb_styles_lbl") { SectionLabel("Icon Packs & Sizing", Icons.Rounded.Palette) }
                                    item(key = "gb_styles_card") {
                                        val signalNames = stringArrayResource(R.array.styles_signal)
                                        val wifiNames = stringArrayResource(R.array.styles_wifi)
                                        val dataNames = stringArrayResource(R.array.styles_data)
                                        val statusNames = stringArrayResource(R.array.styles_status)
                                        GlassContainer {
                                            val sigStyle = store.number(ControlSettings.GB_STYLE_SIGNAL).coerceIn(0, signalNames.lastIndex)
                                            GlyphStyleRow(
                                                title = "Signal Bars",
                                                styleName = signalNames[sigStyle],
                                                previewRes = glyphPreviewRes(context, "gb_ic_mobile_4", sigStyle)
                                            ) { dialogTag = "gb_signal" }
                                            FloatSliderRow(
                                                "Signal Size", "",
                                                floatDrafts[ControlSettings.GB_SIZE_SIGNAL] ?: store.number(ControlSettings.GB_SIZE_SIGNAL).toFloat(),
                                                100f, 70f, 130f, { "${it.toInt()}%" },
                                                { floatDrafts[ControlSettings.GB_SIZE_SIGNAL] = it },
                                                { floatDrafts.remove(ControlSettings.GB_SIZE_SIGNAL); store.putInt(ControlSettings.GB_SIZE_SIGNAL, it.toInt().coerceIn(70, 130)) },
                                                { floatDrafts.remove(ControlSettings.GB_SIZE_SIGNAL); store.putInt(ControlSettings.GB_SIZE_SIGNAL, 100) }
                                            )
                                            RowDivider()

                                            val wifiStyle = store.number(ControlSettings.GB_STYLE_WIFI).coerceIn(0, wifiNames.lastIndex)
                                            GlyphStyleRow(
                                                title = "Wi-Fi Icon",
                                                styleName = wifiNames[wifiStyle],
                                                previewRes = glyphPreviewRes(context, "gb_ic_wifi_4", wifiStyle)
                                            ) { dialogTag = "gb_wifi" }
                                            FloatSliderRow(
                                                "Wi-Fi Size", "",
                                                floatDrafts[ControlSettings.GB_SIZE_WIFI] ?: store.number(ControlSettings.GB_SIZE_WIFI).toFloat(),
                                                100f, 70f, 130f, { "${it.toInt()}%" },
                                                { floatDrafts[ControlSettings.GB_SIZE_WIFI] = it },
                                                { floatDrafts.remove(ControlSettings.GB_SIZE_WIFI); store.putInt(ControlSettings.GB_SIZE_WIFI, it.toInt().coerceIn(70, 130)) },
                                                { floatDrafts.remove(ControlSettings.GB_SIZE_WIFI); store.putInt(ControlSettings.GB_SIZE_WIFI, 100) }
                                            )
                                            RowDivider()

                                            val g5Style = store.number(ControlSettings.GB_STYLE_5G).coerceIn(0, dataNames.lastIndex)
                                            GlyphStyleRow(
                                                title = "5G Badge",
                                                styleName = dataNames[g5Style],
                                                previewRes = glyphPreviewRes(context, "gb_ic_5g_mobiledata_updated", g5Style)
                                            ) { dialogTag = "gb_5g" }
                                            FloatSliderRow(
                                                "5G Size", "",
                                                floatDrafts[ControlSettings.GB_SIZE_5G] ?: store.number(ControlSettings.GB_SIZE_5G).toFloat(),
                                                100f, 70f, 130f, { "${it.toInt()}%" },
                                                { floatDrafts[ControlSettings.GB_SIZE_5G] = it },
                                                { floatDrafts.remove(ControlSettings.GB_SIZE_5G); store.putInt(ControlSettings.GB_SIZE_5G, it.toInt().coerceIn(70, 130)) },
                                                { floatDrafts.remove(ControlSettings.GB_SIZE_5G); store.putInt(ControlSettings.GB_SIZE_5G, 100) }
                                            )
                                            RowDivider()

                                            val g4Style = store.number(ControlSettings.GB_STYLE_4G).coerceIn(0, dataNames.lastIndex)
                                            GlyphStyleRow(
                                                title = "4G / LTE Badge",
                                                styleName = dataNames[g4Style],
                                                previewRes = glyphPreviewRes(context, "gb_ic_4g_mobiledata_updated", g4Style)
                                            ) { dialogTag = "gb_4g" }
                                            FloatSliderRow(
                                                "4G / LTE Size", "",
                                                floatDrafts[ControlSettings.GB_SIZE_4G] ?: store.number(ControlSettings.GB_SIZE_4G).toFloat(),
                                                100f, 70f, 130f, { "${it.toInt()}%" },
                                                { floatDrafts[ControlSettings.GB_SIZE_4G] = it },
                                                { floatDrafts.remove(ControlSettings.GB_SIZE_4G); store.putInt(ControlSettings.GB_SIZE_4G, it.toInt().coerceIn(70, 130)) },
                                                { floatDrafts.remove(ControlSettings.GB_SIZE_4G); store.putInt(ControlSettings.GB_SIZE_4G, 100) }
                                            )
                                            RowDivider()

                                            val statusStyle = store.number(ControlSettings.GB_STYLE_STATUS).coerceIn(0, statusNames.lastIndex)
                                            GlyphStyleRow(
                                                title = "System Status Icons",
                                                styleName = statusNames[statusStyle],
                                                previewRes = glyphPreviewRes(context, "gb_ic_alarm", statusStyle)
                                            ) { dialogTag = "gb_status" }
                                            FloatSliderRow(
                                                "System Icons Size", "",
                                                floatDrafts[ControlSettings.GB_SIZE_STATUS] ?: store.number(ControlSettings.GB_SIZE_STATUS).toFloat(),
                                                100f, 70f, 130f, { "${it.toInt()}%" },
                                                { floatDrafts[ControlSettings.GB_SIZE_STATUS] = it },
                                                { floatDrafts.remove(ControlSettings.GB_SIZE_STATUS); store.putInt(ControlSettings.GB_SIZE_STATUS, it.toInt().coerceIn(70, 130)) },
                                                { floatDrafts.remove(ControlSettings.GB_SIZE_STATUS); store.putInt(ControlSettings.GB_SIZE_STATUS, 100) }
                                            )
                                        }
                                    }
                                }

                                item(key = "gb_battery_lbl") { SectionLabel("Battery & Charging FX", Icons.Rounded.BatteryChargingFull) }
                                item(key = "gb_battery_card") {
                                    GlassContainer {
                                        ToggleRow(
                                            "Custom Glyph Battery",
                                            "Restyle status bar battery pill (restart SystemUI)",
                                            store.flag(ControlSettings.GB_BATTERY_ENABLED)
                                        ) { store.putBool(ControlSettings.GB_BATTERY_ENABLED, it) }
                                        RowDivider()
                                        ToggleRow(
                                            "Battery % Inside Icon",
                                            "Render percentage inside the custom battery pill",
                                            store.flag(ControlSettings.GB_BATTERY_PERCENT_INSIDE)
                                        ) { store.putBool(ControlSettings.GB_BATTERY_PERCENT_INSIDE, it) }
                                        RowDivider()
                                        ToggleRow(
                                            "Charging Status Chip",
                                            "Themed charging pill in status bar",
                                            store.flag(ControlSettings.GB_CHARGING_CHIP)
                                        ) { store.putBool(ControlSettings.GB_CHARGING_CHIP, it) }
                                        RowDivider()
                                        ToggleRow(
                                            "Charging Ripple Shader",
                                            "Edge glow ripple when plugging in charger",
                                            store.flag(ControlSettings.GB_CHARGING_RIPPLE)
                                        ) { store.putBool(ControlSettings.GB_CHARGING_RIPPLE, it) }
                                    }
                                }

                                item(key = "gb_apply_btn") {
                                    LiquidButton(
                                        {
                                            store.restartSystemUi { ok ->
                                                Toast.makeText(context, if (ok) "SystemUI restarted" else "Root access denied", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        LocalBackdrop.current,
                                        Modifier.fillMaxWidth().padding(top = 4.dp),
                                        tint = accent,
                                        height = 46.dp
                                    ) {
                                        Icon(Icons.Rounded.Refresh, null, tint = onTint(accent), modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Apply & Restart SystemUI", style = MaterialTheme.typography.titleSmall, color = onTint(accent))
                                    }
                                }
                            }

                            QsTab.SYSTEM -> {
                                item(key = "haptics_lbl") { SectionLabel("Haptics & MetroTaptic Dismissal", Icons.Rounded.Vibration) }
                                item(key = "haptics_card") {
                                    GlassContainer {
                                        ToggleRow("Notification Swipe Rattle", "Progressive MetroTaptic ticks & detent snap on dismissal", store.flag(ControlSettings.NOTIF_SWIPE_HAPTICS)) { store.putBool(ControlSettings.NOTIF_SWIPE_HAPTICS, it) }
                                        RowDivider(); ToggleRow("Swipe-Between-Panels Haptics", "Tactile pulse when switching QS & Notifications", store.flag(ControlSettings.SWIPE_HAPTICS)) { store.putBool(ControlSettings.SWIPE_HAPTICS, it); if (it) store.playSwipeHapticSample() }
                                        if (store.flag(ControlSettings.SWIPE_HAPTICS)) {
                                            RowDivider(); ChoiceRow("Swipe Haptic Style", hapticStyleLabels[store.number(ControlSettings.SWIPE_HAPTIC_STYLE).coerceIn(0, 3)]) { dialogTag = "hapticStyle" }
                                            RowDivider(); IntSliderRow("Swipe Haptic Strength", "", store.number(ControlSettings.SWIPE_HAPTIC_STRENGTH), 65, 10, 100, "%", { intDrafts[ControlSettings.SWIPE_HAPTIC_STRENGTH] = it }, { intDrafts.remove(ControlSettings.SWIPE_HAPTIC_STRENGTH); store.putInt(ControlSettings.SWIPE_HAPTIC_STRENGTH, it); store.playSwipeHapticSample(strength = it) }, { intDrafts.remove(ControlSettings.SWIPE_HAPTIC_STRENGTH); store.putInt(ControlSettings.SWIPE_HAPTIC_STRENGTH, 65); store.playSwipeHapticSample(strength = 65) })
                                        }
                                        RowDivider(); ToggleRow("Rich Tile & Button Haptics", "Enhanced tactile click on QS buttons & sliders", store.flag(ControlSettings.RICH_HAPTICS)) { store.putBool(ControlSettings.RICH_HAPTICS, it) }
                                    }
                                }

                                item(key = "update_lbl") { SectionLabel("Updates & Diagnostics", Icons.Rounded.SystemUpdate) }
                                item(key = "update_card") {
                                    GlassContainer {
                                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                                Column(Modifier.weight(1f)) {
                                                    Text("LuminaQS v${SystemTools.CURRENT_VERSION}", style = MaterialTheme.typography.titleSmall, color = OnInk)
                                                    val statusMsg = when {
                                                        checkingUpdate -> "Checking GitHub releases..."
                                                        updateResult?.error != null -> "Check failed: ${updateResult?.error}"
                                                        updateResult?.isUpdateAvailable == true -> "Update available: ${updateResult?.latestTag}"
                                                        updateResult != null -> "Up to date (${updateResult?.latestTag})"
                                                        else -> "Check GitHub for newer releases"
                                                    }
                                                    Text(statusMsg, style = MaterialTheme.typography.bodySmall, color = OnInkMuted)
                                                }
                                                LiquidButton(
                                                    onClick = {
                                                        if (!checkingUpdate) {
                                                            checkingUpdate = true
                                                            scope.launch {
                                                                updateResult = SystemTools.checkLatestRelease()
                                                                checkingUpdate = false
                                                            }
                                                        }
                                                    },
                                                    backdrop = LocalBackdrop.current,
                                                    tint = accent,
                                                    height = 36.dp,
                                                    horizontalPadding = 14.dp
                                                ) {
                                                    Text(if (checkingUpdate) "..." else "Check", style = MaterialTheme.typography.labelLarge, color = onTint(accent))
                                                }
                                            }
                                            if (updateResult?.isUpdateAvailable == true) {
                                                LiquidButton(
                                                    onClick = {
                                                        val url = updateResult?.releaseUrl ?: return@LiquidButton
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                                    },
                                                    backdrop = LocalBackdrop.current,
                                                    modifier = Modifier.fillMaxWidth(),
                                                    height = 40.dp
                                                ) {
                                                    Text("Open Release ${updateResult?.latestTag}", style = MaterialTheme.typography.labelLarge, color = OnInk)
                                                }
                                            }
                                            RowDivider()
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                                Column(Modifier.weight(1f)) {
                                                    Text("Crash & Module Logs", style = MaterialTheme.typography.titleSmall, color = OnInk)
                                                    Text(
                                                        if (logReport != null) "Saved ${logReport?.lineCount} lines to Downloads" else "Generate SystemUI & LuminaQS logs",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = OnInkMuted
                                                    )
                                                }
                                                LiquidButton(
                                                    onClick = {
                                                        if (!generatingLogs) {
                                                            generatingLogs = true
                                                            scope.launch {
                                                                logReport = SystemTools.generateDiagnosticLogs(context, store)
                                                                generatingLogs = false
                                                                Toast.makeText(context, "Logs saved", Toast.LENGTH_SHORT).show()
                                                            }
                                                        }
                                                    },
                                                    backdrop = LocalBackdrop.current,
                                                    height = 36.dp,
                                                    horizontalPadding = 14.dp
                                                ) {
                                                    Icon(Icons.Rounded.BugReport, null, tint = OnInk, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(if (generatingLogs) "..." else "Generate", style = MaterialTheme.typography.labelLarge, color = OnInk)
                                                }
                                            }
                                            logReport?.let { report ->
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    LiquidButton({ SystemTools.copyToClipboard(context, report.content) }, LocalBackdrop.current, Modifier.weight(1f), height = 38.dp) {
                                                        Text("Copy", style = MaterialTheme.typography.labelLarge, color = OnInk)
                                                    }
                                                    LiquidButton({ SystemTools.shareText(context, report) }, LocalBackdrop.current, Modifier.weight(1f), tint = accent, height = 38.dp) {
                                                        Text("Share", style = MaterialTheme.typography.labelLarge, color = onTint(accent))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                item(key = "header_shortcuts_lbl") { SectionLabel("Shade Header Shortcuts & Tools", Icons.Rounded.TouchApp) }
                                item(key = "header_shortcuts_card") {
                                    GlassContainer {
                                        Text(
                                            "Tap Clock → Alarms  ·  Long-press Clock → Timers\nTap Date → Calendar  ·  Tap Carrier → Open Glass QS\nLong-press Carrier → System Settings\nTap App Version above → Developer Settings",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = OnInkMuted,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                                        )
                                        RowDivider()
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    store.playSwipeHapticSample(style = 1)
                                                    Thread {
                                                        try {
                                                            Runtime.getRuntime().exec(arrayOf("su", "-c", "killall com.android.systemui"))
                                                        } catch (_: Throwable) {
                                                        }
                                                    }.start()
                                                }
                                                .padding(horizontal = 16.dp, vertical = 14.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text("Restart SystemUI (Root)", style = MaterialTheme.typography.titleSmall, color = OnInk)
                                                Text("Apply hook changes immediately without rebooting", style = MaterialTheme.typography.bodySmall, color = OnInkMuted)
                                            }
                                            Icon(Icons.Rounded.Refresh, contentDescription = "Restart SystemUI", tint = accent, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Floating Glass Bottom Navigation Bar
            val dark = isSystemInDarkTheme()
            val barFill = if (dark) Color(0xFF141923).copy(alpha = 0.86f) else Color.White.copy(alpha = 0.88f)
            val barBorder = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.12f)))
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 16.dp, end = 16.dp, bottom = navBottom + 12.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(barFill, RoundedCornerShape(26.dp))
                    .border(0.9.dp, barBorder, RoundedCornerShape(26.dp))
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                QsTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    val pillColor by animateColorAsState(if (selected) accent.copy(alpha = 0.24f) else Color.Transparent, label = "tabPill")
                    Row(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(pillColor)
                            .clickable { activeTab = tab }
                            .padding(vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(tab.icon, tab.label, tint = if (selected) OnInk else OnInkMuted, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(tab.label, style = MaterialTheme.typography.labelMedium, color = if (selected) OnInk else OnInkMuted, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
                    }
                }
            }

            // Developer Settings Overlay (opened by tapping the app version in top bar)
            AnimatedVisibility(
                visible = showDevSettings,
                enter = fadeIn(tween(200, easing = SmoothEnterEasing)) + slideInVertically(tween(240, easing = SmoothEnterEasing)) { it / 6 },
                exit = fadeOut(tween(160, easing = SmoothEnterEasing)) + slideOutVertically(tween(180, easing = SmoothEnterEasing)) { it / 6 }
            ) {
                BackHandler { showDevSettings = false }
                DeveloperSettingsScreen(
                    store = store,
                    floatDrafts = floatDrafts,
                    intDrafts = intDrafts,
                    onClose = { showDevSettings = false }
                )
            }

            // Choice Dialogs & Color Picker
            ChoiceDialog(dialogTag == "look", "Glass Material Style", listOf(ChoiceOption("Liquid", "Clear refractive glass with specular edge"), ChoiceOption("Frosted", "Milky diffused backdrop blur"), ChoiceOption("Opaque", "High-contrast solid glass card"), ChoiceOption("Plain", "Minimal flat surface without blur"), ChoiceOption("Pure Outline", "Clear dark tint with crisp hairline glass outline")), look.coerceIn(0, 4), { store.putInt("look", it) }) { dialogTag = null }
            ChoiceDialog(dialogTag == "plain", "Plain Surface Colour", plainLabels.map { ChoiceOption(it, "") }, store.number(ControlSettings.KEY_PLAIN).coerceIn(0, 2), { store.putInt(ControlSettings.KEY_PLAIN, it) }) { dialogTag = null }
            ChoiceDialog(dialogTag == "blur", "Background Blur Preset", blurLabels.map { ChoiceOption(it, "") }, store.number("blur").coerceIn(0, 3), { store.putInt("blur", it) }) { dialogTag = null }
            ChoiceDialog(dialogTag == "iconColours", "Tile Icon Accent", iconColorLabels.map { ChoiceOption(it, "") }, store.number("iconColours").coerceIn(0, 2), { store.putInt("iconColours", it) }) { dialogTag = null }
            ChoiceDialog(dialogTag == "tileRows", "Portrait Tile Rows Per Page", rowLabels.map { ChoiceOption(it, "") }, (store.number("tileRows") - 1).coerceIn(0, 3), { store.putInt("tileRows", it + 1) }) { dialogTag = null }
            ChoiceDialog(dialogTag == "landTileRows", "Landscape Tile Rows Per Page", rowLabels.map { ChoiceOption(it, "") }, (store.number(ControlSettings.LAND_TILE_ROWS) - 1).coerceIn(0, 3), { store.putInt(ControlSettings.LAND_TILE_ROWS, it + 1) }) { dialogTag = null }
            ChoiceDialog(dialogTag == "landDensity", "Landscape 2-Pane Sizing", listOf(ChoiceOption("Compact", "Extra breathing room on smaller screens"), ChoiceOption("Balanced", "Clean 2-pane proportions"), ChoiceOption("Cozy", "Slightly larger tiles")), store.number(ControlSettings.LAND_DENSITY).coerceIn(0, 2), { store.putInt(ControlSettings.LAND_DENSITY, it) }) { dialogTag = null }
            ChoiceDialog(dialogTag == "hapticStyle", "Panel-Switch Haptic Style", listOf(ChoiceOption("Crisp Tick", "Ultra-short sharp 11 ms tick"), ChoiceOption("Glass Tap", "Balanced 17 ms tactile click"), ChoiceOption("Soft Thud", "Gentle deeper 26 ms pulse"), ChoiceOption("Double Pulse", "Two-beat tactile glass feedback")), store.number(ControlSettings.SWIPE_HAPTIC_STYLE).coerceIn(0, 3), { store.putInt(ControlSettings.SWIPE_HAPTIC_STYLE, it); store.playSwipeHapticSample(style = it) }) { dialogTag = null }
            ChoiceDialog(dialogTag == "notifGlassLook", "Notification Glass Style", listOf(ChoiceOption("Liquid", "Clear refractive notification glass"), ChoiceOption("Frosted", "Milky diffused notification glass"), ChoiceOption("Opaque", "High-contrast solid notification card"), ChoiceOption("Plain", "Flat minimal notification surface"), ChoiceOption("Pure Outline", "Clear dark tint with crisp hairline glass outline")), store.number(ControlSettings.NOTIF_GLASS_LOOK).coerceIn(0, 4), { store.putInt(ControlSettings.NOTIF_GLASS_LOOK, it) }) { dialogTag = null }
            ChoiceDialog(dialogTag == "notifGlassPlain", "Notification Plain Colour", plainLabels.map { ChoiceOption(it, "") }, store.number(ControlSettings.NOTIF_GLASS_PLAIN).coerceIn(0, 2), { store.putInt(ControlSettings.NOTIF_GLASS_PLAIN, it) }) { dialogTag = null }
            CustomColorPickerDialog(visible = dialogTag == "customColorPicker", initialArgb = store.number("customColour"), onSelect = { store.putInt("customColour", it) }, onDismiss = { dialogTag = null })

            val signalNamesD = stringArrayResource(R.array.styles_signal)
            val wifiNamesD = stringArrayResource(R.array.styles_wifi)
            val dataNamesD = stringArrayResource(R.array.styles_data)
            val statusNamesD = stringArrayResource(R.array.styles_status)
            GlyphStyleDialog(dialogTag == "gb_signal", "Signal Bar Style", signalNamesD, "gb_ic_mobile_4", store.number(ControlSettings.GB_STYLE_SIGNAL).coerceIn(0, signalNamesD.lastIndex), { store.putInt(ControlSettings.GB_STYLE_SIGNAL, it) }) { dialogTag = null }
            GlyphStyleDialog(dialogTag == "gb_wifi", "Wi-Fi Icon Style", wifiNamesD, "gb_ic_wifi_4", store.number(ControlSettings.GB_STYLE_WIFI).coerceIn(0, wifiNamesD.lastIndex), { store.putInt(ControlSettings.GB_STYLE_WIFI, it) }) { dialogTag = null }
            GlyphStyleDialog(dialogTag == "gb_5g", "5G Badge Style", dataNamesD, "gb_ic_5g_mobiledata_updated", store.number(ControlSettings.GB_STYLE_5G).coerceIn(0, dataNamesD.lastIndex), { store.putInt(ControlSettings.GB_STYLE_5G, it) }) { dialogTag = null }
            GlyphStyleDialog(dialogTag == "gb_4g", "4G / LTE Badge Style", dataNamesD, "gb_ic_4g_mobiledata_updated", store.number(ControlSettings.GB_STYLE_4G).coerceIn(0, dataNamesD.lastIndex), { store.putInt(ControlSettings.GB_STYLE_4G, it) }) { dialogTag = null }
            GlyphStyleDialog(dialogTag == "gb_status", "System Status Style", statusNamesD, "gb_ic_alarm", store.number(ControlSettings.GB_STYLE_STATUS).coerceIn(0, statusNamesD.lastIndex), { store.putInt(ControlSettings.GB_STYLE_STATUS, it) }) { dialogTag = null }
        }
    }
}

private fun glyphPreviewRes(context: android.content.Context, baseName: String, styleIndex: Int): Int {
    val name = if (styleIndex <= 0) baseName else "${baseName}_s$styleIndex"
    val id = context.resources.getIdentifier(name, "drawable", context.packageName)
    return if (id != 0) id else context.resources.getIdentifier(baseName, "drawable", context.packageName)
}

@Composable
private fun GlyphStyleRow(title: String, styleName: String, previewRes: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = OnInk)
            Text(styleName, style = MaterialTheme.typography.bodySmall, color = OnInkMuted)
        }
        if (previewRes != 0) {
            Icon(
                painter = painterResource(previewRes),
                contentDescription = styleName,
                tint = OnInk,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(8.dp))
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = OnInkMuted, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun GlyphStyleDialog(
    visible: Boolean,
    title: String,
    names: Array<String>,
    baseDrawable: String,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    if (!visible) return
    val context = LocalContext.current
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(names.size) { index ->
                    val resId = glyphPreviewRes(context, baseDrawable, index)
                    val isSel = index == selectedIndex
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSel) Accent.copy(alpha = 0.16f) else Color.Transparent)
                            .clickable {
                                onSelect(index)
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (resId != 0) {
                            Icon(
                                painter = painterResource(resId),
                                contentDescription = names[index],
                                tint = OnInk,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Text(
                            names[index],
                            style = MaterialTheme.typography.bodyMedium,
                            color = OnInk,
                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                        if (isSel) {
                            Icon(Icons.Rounded.Check, null, tint = Accent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun DeveloperSettingsScreen(
    store: QsStoreBridge,
    floatDrafts: MutableMap<String, Float>,
    intDrafts: MutableMap<String, Int>,
    onClose: () -> Unit
) {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(Modifier.fillMaxSize()) {
        AmbientBackdrop(Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(top = statusTop + 10.dp, start = 16.dp, end = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidButton(onClose, LocalBackdrop.current, Modifier.size(40.dp), height = 40.dp, horizontalPadding = 0.dp) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = OnInk, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Developer Settings", style = MaterialTheme.typography.titleLarge, color = OnInk, fontWeight = FontWeight.Bold)
                    Text("Animations & Panel Swipe Controls · v${SystemTools.CURRENT_VERSION}", style = MaterialTheme.typography.bodySmall, color = OnInkMuted)
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = navBottom + 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "dev_swipe_lbl") { SectionLabel("Panel Swipe Behaviour", Icons.Rounded.Code) }
                item(key = "dev_swipe_card") {
                    GlassContainer {
                        ToggleRow("Disable Panel Swiping", "Prevent swiping horizontally between Notifications & QS", store.flag(ControlSettings.DISABLE_PANEL_SWIPE)) {
                            store.putBool(ControlSettings.DISABLE_PANEL_SWIPE, it)
                        }
                        RowDivider()
                        ToggleRow("Panel-Switch Slide Animation", "Smooth spring slide between QS & Notifications", store.flag(ControlSettings.PANEL_SWIPE_ANIM)) {
                            store.putBool(ControlSettings.PANEL_SWIPE_ANIM, it)
                        }
                        if (store.flag(ControlSettings.PANEL_SWIPE_ANIM)) {
                            RowDivider()
                            IntSliderRow("Panel-Switch Speed", "Lower = faster snap", store.number(ControlSettings.PANEL_SWIPE_SPEED), 320, 120, 600, " ms", { intDrafts[ControlSettings.PANEL_SWIPE_SPEED] = it }, { intDrafts.remove(ControlSettings.PANEL_SWIPE_SPEED); store.putInt(ControlSettings.PANEL_SWIPE_SPEED, it) }, { intDrafts.remove(ControlSettings.PANEL_SWIPE_SPEED); store.putInt(ControlSettings.PANEL_SWIPE_SPEED, 320) })
                        }
                        RowDivider()
                        ToggleRow("Notification Row Swipe Follow", "Notification cards glide with sideways swipe", store.flag("notifSwipe")) {
                            store.putBool("notifSwipe", it)
                        }
                    }
                }
                item(key = "dev_anim_lbl") { SectionLabel("Shade & Popup Animations", Icons.Rounded.Waves) }
                item(key = "dev_anim_card") {
                    GlassContainer {
                        ToggleRow("Layered Overscroll", "Parallax spring depth when pulling past open", store.flag(ControlSettings.LAYERED_OVERSCROLL)) {
                            store.putBool(ControlSettings.LAYERED_OVERSCROLL, it)
                        }
                        RowDivider()
                        ToggleRow("Smooth FLIP Tile Popups", "Origin-anchored tile sheet open & close", store.flag(ControlSettings.SMOOTH_POPUP_ANIM)) {
                            store.putBool(ControlSettings.SMOOTH_POPUP_ANIM, it)
                        }
                    }
                }
                item(key = "dev_fx_lbl") { SectionLabel("Touch & Surface Motion FX", Icons.Rounded.AutoAwesome) }
                item(key = "dev_fx_card") {
                    GlassContainer {
                        FloatSliderRow("Slider Jelly Elasticity", "", store.decimal("jelly", 1.0f), 1.0f, 0.0f, 1.5f, { "${(it * 100).toInt()}%" }, { floatDrafts["jelly"] = it }, { floatDrafts.remove("jelly"); store.putFloat("jelly", it) }, { floatDrafts.remove("jelly"); store.putFloat("jelly", 1.0f) })
                        RowDivider()
                        ToggleRow("Living Flow", "Finger-following fluid light on glass surfaces", store.flag("livingFlow")) { store.putBool("livingFlow", it) }
                        RowDivider()
                        ToggleRow("Prisma Brisa", "Chromatic light sweep along active sliders", store.flag(ControlSettings.PRISMA_BRISA)) { store.putBool(ControlSettings.PRISMA_BRISA, it) }
                        RowDivider()
                        ToggleRow("Arrival Stroke", "Luminous rim highlight as panels settle", store.flag("arrivalStroke")) { store.putBool("arrivalStroke", it) }
                        RowDivider()
                        ToggleRow("Action Splash", "Tactile glass ring burst on tile taps", store.flag(ControlSettings.ACTION_SPLASH)) { store.putBool(ControlSettings.ACTION_SPLASH, it) }
                    }
                }
            }
        }
    }
}
