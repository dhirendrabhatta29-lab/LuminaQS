package dev.colorcc.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.shapes.Capsule
import dev.colorcc.app.ui.theme.Accent
import dev.colorcc.app.ui.theme.AccentCyan
import dev.colorcc.app.ui.theme.AccentViolet
import dev.colorcc.app.ui.theme.BgColor
import dev.colorcc.app.ui.theme.CardFill
import dev.colorcc.app.ui.theme.Hairline
import dev.colorcc.app.ui.theme.LocalQsPalette
import dev.colorcc.app.ui.theme.OnInk
import dev.colorcc.app.ui.theme.OnInkMuted
import dev.colorcc.app.ui.theme.onTint
import kotlin.math.abs
import kotlin.math.roundToInt

val LocalBackdrop = staticCompositionLocalOf<Backdrop> { error("Backdrop not provided") }
val CardShape = RoundedCornerShape(26.dp)

@Composable
fun AmbientBackdrop(modifier: Modifier = Modifier) {
    val dark = LocalQsPalette.current.isDark
    val wallpaper = LocalWallpaperBitmap.current
    Box(modifier) {
        if (wallpaper != null) {
            Image(bitmap = wallpaper, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().blur(26.dp))
            Box(Modifier.fillMaxSize().background(if (dark) Color(0xFF0A0D13).copy(alpha = 0.28f) else Color.White.copy(alpha = 0.16f)))
        } else {
            val topCol = if (dark) Color(0xFF1A1E27) else Color(0xFFF6F8FC)
            val botCol = if (dark) Color(0xFF0D1017) else Color(0xFFE7EDF6)
            val accent = Accent
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Brush.verticalGradient(listOf(topCol, botCol), 0f, size.height))
                drawCircle(
                    Brush.radialGradient(listOf(Color.White.copy(alpha = if (dark) 0.12f else 0.42f), Color.Transparent)),
                    radius = size.minDimension * 0.72f, center = Offset(size.width * 0.20f, size.height * 0.16f)
                )
                drawCircle(
                    Brush.radialGradient(listOf(accent.copy(alpha = if (dark) 0.14f else 0.10f), Color.Transparent)),
                    radius = size.minDimension * 0.76f, center = Offset(size.width * 0.85f, size.height * 0.82f)
                )
            }
        }
    }
}

@Composable
fun GlassContainer(shape: Shape = CardShape, modifier: Modifier = Modifier, frosted: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val dark = LocalQsPalette.current.isDark
    val fill = if (frosted) {
        if (dark) Color(0xFF1A202C).copy(alpha = 0.72f) else Color.White.copy(alpha = 0.78f)
    } else {
        if (dark) Color(0xFF141923).copy(alpha = 0.52f) else Color.White.copy(alpha = 0.60f)
    }
    val sheenBrush = remember(dark, frosted) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (dark) (if (frosted) 0.14f else 0.10f) else 0.42f),
                Color.Transparent
            )
        )
    }
    val rimBrush = remember(dark) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (dark) 0.42f else 0.90f),
                Color.White.copy(alpha = if (dark) 0.12f else 0.30f)
            )
        )
    }
    Box(
        modifier
            .clip(shape)
            .background(fill, shape)
            .background(sheenBrush, shape)
            .border(0.9.dp, rimBrush, shape)
    ) {
        Column(Modifier.fillMaxWidth()) { content() }
    }
}

@Composable
fun LiquidButton(
    onClick: () -> Unit, backdrop: Backdrop, modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified, height: Dp = 42.dp, horizontalPadding: Dp = 16.dp,
    content: @Composable RowScope.() -> Unit
) {
    val dark = LocalQsPalette.current.isDark
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.93f else 1f, spring(0.62f, Spring.StiffnessMediumLow), label = "btnScale")
    val rimBrush = Brush.verticalGradient(listOf(Color.White.copy(alpha = if (pressed) 0.92f else if (dark) 0.64f else 0.95f), Color.White.copy(alpha = if (dark) 0.18f else 0.38f)))
    Row(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .drawBackdrop(
                backdrop = backdrop, shape = { Capsule() },
                effects = {
                    vibrancy()
                    blur((if (pressed) 8.dp else 16.dp).toPx())
                    lens((if (pressed) 16.dp else 13.dp).toPx(), (if (pressed) 32.dp else 26.dp).toPx(), depthEffect = true)
                },
                highlight = { Highlight.Default.copy(alpha = if (pressed) 1.0f else 0.90f) },
                onDrawSurface = {
                    if (tint != Color.Unspecified) drawRect(tint.copy(alpha = if (pressed) 0.88f else 0.76f))
                    else drawRect(Color.White.copy(alpha = if (dark) 0.18f else 0.62f))
                }
            )
            .clip(Capsule()).border(0.95.dp, rimBrush, Capsule())
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .height(height).padding(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically, content = content
    )
}

@Composable
fun BentoGlassCard(icon: ImageVector, title: String, subtitle: String, badgeTint: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dark = LocalQsPalette.current.isDark
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, spring(0.64f, Spring.StiffnessMediumLow), label = "bentoScale")
    GlassContainer(
        shape = RoundedCornerShape(24.dp),
        modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale }.clickable(interactionSource = interaction, indication = null, onClick = onClick)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(38.dp).clip(CircleShape)
                    .background(badgeTint.copy(alpha = if (dark) 0.28f else 0.18f))
                    .border(0.8.dp, Color.White.copy(alpha = if (dark) 0.42f else 0.75f), CircleShape),
                contentAlignment = Alignment.Center
            ) { Icon(icon, contentDescription = null, tint = if (dark) Color.White else badgeTint, modifier = Modifier.size(20.dp)) }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = OnInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = OnInkMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun LiquidSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val palette = LocalQsPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val trackColor by animateColorAsState(
        targetValue = if (checked) palette.toggleOn.copy(alpha = 0.88f) else palette.trackOff,
        animationSpec = tween(200, easing = FastOutSlowInEasing),
        label = "swTrack"
    )
    val thumbW by animateDpAsState(
        targetValue = if (pressed) 36.dp else 31.dp,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "swW"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) (58.dp - thumbW - 3.dp) else 3.dp,
        animationSpec = spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMediumLow),
        label = "swX"
    )
    val rimBrush = Brush.verticalGradient(
        listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.08f))
    )
    val switchBackdrop = rememberLayerBackdrop()

    Box(
        Modifier
            .size(58.dp, 32.dp)
            .clip(Capsule())
            .clickable(interactionSource = interaction, indication = null) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart
    ) {
        // Track exported to backdrop so the thumb refracts the live track color
        Box(
            Modifier
                .fillMaxSize()
                .layerBackdrop(switchBackdrop)
                .background(trackColor)
                .border(0.85.dp, rimBrush, Capsule())
        )
        // Liquid Glass pill thumb
        Box(
            Modifier
                .offset(x = thumbOffset)
                .size(thumbW, 25.dp)
                .drawBackdrop(
                    backdrop = switchBackdrop,
                    shape = { Capsule() },
                    effects = {
                        vibrancy()
                        blur((if (pressed) 1.5.dp else 3.dp).toPx())
                        lens((if (pressed) 12.dp else 7.dp).toPx(), (if (pressed) 22.dp else 14.dp).toPx(), depthEffect = true)
                    },
                    highlight = { Highlight.Default.copy(alpha = if (pressed) 0.96f else 0.80f) },
                    onDrawSurface = {
                        drawRect(Color.White.copy(alpha = if (pressed) 0.34f else 0.86f))
                    }
                )
                .clip(Capsule())
                .border(0.8.dp, Color.White.copy(alpha = if (pressed) 0.72f else 0.90f), Capsule())
        )
    }
}

@Composable
fun LiquidSlider(
    value: Float,
    min: Float,
    max: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalQsPalette.current
    val accent = Accent
    val range = (max - min).coerceAtLeast(0.0001f)
    val fraction = ((value - min) / range).coerceIn(0f, 1f)
    var dragging by remember { mutableStateOf(false) }

    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnFinish by rememberUpdatedState(onValueChangeFinished)
    val latestValue by rememberUpdatedState(value)

    val thumbW by animateDpAsState(
        targetValue = if (dragging) 48.dp else 34.dp,
        animationSpec = spring(dampingRatio = 0.66f, stiffness = Spring.StiffnessMediumLow),
        label = "slThumbW"
    )
    val thumbH by animateDpAsState(
        targetValue = if (dragging) 29.dp else 22.dp,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessMediumLow),
        label = "slThumbH"
    )
    val trackH by animateDpAsState(
        targetValue = if (dragging) 10.dp else 7.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "slTrackH"
    )

    val trackBackdrop = rememberLayerBackdrop()
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .pointerInput(min, max) {
                detectTapGestures { offset ->
                    val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    latestOnChange(min + f * range)
                    latestOnFinish()
                }
            }
            .pointerInput(min, max) {
                var currentFrac = 0f
                detectHorizontalDragGestures(
                    onDragStart = { startOffset ->
                        dragging = true
                        currentFrac = (startOffset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        latestOnChange(min + currentFrac * range)
                    },
                    onDragEnd = {
                        dragging = false
                        latestOnFinish()
                    },
                    onDragCancel = {
                        dragging = false
                        latestOnFinish()
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        currentFrac = (currentFrac + dragAmount / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        latestOnChange(min + currentFrac * range)
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val totalW = maxWidth
        val travel = (totalW - thumbW).coerceAtLeast(0.dp)
        val thumbX = travel * fraction

        // Recessed glass track exported for thumb refraction
        Box(
            Modifier
                .fillMaxWidth()
                .height(trackH)
                .layerBackdrop(trackBackdrop)
                .clip(Capsule())
                .background(palette.trackOff)
                .border(0.75.dp, Color.White.copy(alpha = 0.16f), Capsule())
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction.coerceAtLeast(0.01f))
                    .fillMaxHeight()
                    .clip(Capsule())
                    .background(
                        Brush.horizontalGradient(
                            listOf(accent.copy(alpha = 0.78f), accent)
                        )
                    )
            )
        }

        // Magnifying Liquid Glass capsule thumb
        Box(
            Modifier
                .offset(x = thumbX)
                .size(thumbW, thumbH)
                .drawBackdrop(
                    backdrop = trackBackdrop,
                    shape = { Capsule() },
                    effects = {
                        vibrancy()
                        blur((if (dragging) 1.2.dp else 3.dp).toPx())
                        lens(
                            (if (dragging) 14.dp else 7.dp).toPx(),
                            (if (dragging) 28.dp else 14.dp).toPx(),
                            depthEffect = true
                        )
                    },
                    highlight = { Highlight.Default.copy(alpha = if (dragging) 0.98f else 0.78f) },
                    onDrawSurface = {
                        drawRect(Color.White.copy(alpha = if (dragging) 0.22f else 0.84f))
                    }
                )
                .clip(Capsule())
                .border(
                    width = if (dragging) 1.2.dp else 0.9.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (dragging) 0.90f else 0.95f),
                            Color.White.copy(alpha = if (dragging) 0.35f else 0.45f)
                        )
                    ),
                    shape = Capsule()
                )
        )
    }
}

@Composable
fun PageScaffold(
    title: String, subtitle: String? = null, statusDotColor: Color? = null,
    onBack: (() -> Unit)? = null, headerActions: (@Composable RowScope.() -> Unit)? = null,
    pinned: (@Composable () -> Unit)? = null, overlay: @Composable BoxScope.() -> Unit = {},
    content: LazyListScope.() -> Unit
) {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bgBackdrop = rememberLayerBackdrop()

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    Box(Modifier.fillMaxSize()) {
        AmbientBackdrop(Modifier.fillMaxSize().graphicsLayer { }.layerBackdrop(bgBackdrop))
        CompositionLocalProvider(LocalBackdrop provides bgBackdrop) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(top = statusTop + 10.dp, start = 16.dp, end = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) {
                        LiquidButton(onBack, LocalBackdrop.current, Modifier.size(40.dp), height = 40.dp, horizontalPadding = 0.dp) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = OnInk, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(title, style = if (onBack == null) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.titleLarge, color = OnInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (subtitle != null) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (statusDotColor != null) Box(Modifier.size(8.dp).background(statusDotColor, CircleShape))
                                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = OnInkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    if (headerActions != null) {
                        Spacer(Modifier.width(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { headerActions() }
                    }
                }
                if (pinned != null) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) { pinned() }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = navBottom + 28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp), content = content
                )
            }
            overlay()
        }
    }
}

data class ChoiceOption(val title: String, val summary: String)

@Composable
fun BoxScope.ChoiceDialog(
    visible: Boolean,
    title: String,
    options: List<ChoiceOption>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(visible, onDismiss)
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.48f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            GlassContainer(
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.padding(horizontal = 24.dp).fillMaxWidth(),
                frosted = true
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = OnInk, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp))
                options.forEachIndexed { idx, opt ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(idx); onDismiss() }
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(opt.title, style = MaterialTheme.typography.titleSmall, color = if (idx == selected) Accent else OnInk)
                            if (opt.summary.isNotEmpty()) Text(opt.summary, style = MaterialTheme.typography.bodySmall, color = OnInkMuted)
                        }
                        if (idx == selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = Accent, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
fun SectionLabel(text: String, icon: ImageVector? = null) {
    Row(Modifier.padding(start = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (icon != null) Icon(icon, contentDescription = null, tint = OnInkMuted, modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = OnInkMuted)
    }
}

@Composable
fun RowDivider() {
    Box(Modifier.padding(horizontal = 18.dp).fillMaxWidth().height(1.dp).background(Hairline))
}

@Composable
fun ToggleRow(title: String, summary: String = "", checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }.padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = OnInk)
            if (summary.isNotEmpty()) Text(summary, style = MaterialTheme.typography.bodySmall, color = OnInkMuted)
        }
        Spacer(Modifier.width(12.dp))
        LiquidSwitch(checked, onCheckedChange)
    }
}

@Composable
fun NavRow(title: String, summary: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = OnInk)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = OnInkMuted)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = OnInkMuted, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun ChoiceRow(title: String, valueLabel: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = OnInk)
            Text(valueLabel, style = MaterialTheme.typography.bodySmall, color = Accent)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = OnInkMuted, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun FloatSliderRow(
    label: String,
    subtitle: String = "",
    value: Float,
    defaultValue: Float,
    min: Float,
    max: Float,
    formatValue: (Float) -> String,
    onDraft: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    onReset: () -> Unit
) {
    var draft by remember(value) { mutableFloatStateOf(value.coerceIn(min, max)) }
    val modified = abs(value - defaultValue) > (max - min) * 0.008f
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleSmall, color = OnInk)
                if (subtitle.isNotEmpty()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = OnInkMuted)
            }
            if (modified) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = "Reset",
                    tint = OnInkMuted,
                    modifier = Modifier.size(20.dp).clickable { draft = defaultValue; onDraft(defaultValue); onReset() }
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(formatValue(draft), style = MaterialTheme.typography.labelLarge, color = Accent)
        }
        Spacer(Modifier.height(6.dp))
        LiquidSlider(
            value = draft,
            min = min,
            max = max,
            onValueChange = { draft = it; onDraft(it) },
            onValueChangeFinished = { onCommit(draft.coerceIn(min, max)) }
        )
    }
}

@Composable
fun IntSliderRow(
    label: String,
    subtitle: String = "",
    value: Int,
    defaultValue: Int,
    min: Int,
    max: Int,
    unit: String,
    onDraft: (Int) -> Unit,
    onCommit: (Int) -> Unit,
    onReset: () -> Unit
) {
    FloatSliderRow(
        label = label,
        subtitle = subtitle,
        value = value.toFloat(),
        defaultValue = defaultValue.toFloat(),
        min = min.toFloat(),
        max = max.toFloat(),
        formatValue = { "${it.roundToInt()}$unit" },
        onDraft = { onDraft(it.roundToInt().coerceIn(min, max)) },
        onCommit = { onCommit(it.roundToInt().coerceIn(min, max)) },
        onReset = onReset
    )
}

@Composable
fun ColorSwatchRow(
    colors: IntArray,
    selectedArgb: Int,
    onOpenCustomPicker: (() -> Unit)? = null,
    onSelect: (Int) -> Unit
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        colors.forEach { argb ->
            val selected = (argb and 0x00FFFFFF) == (selectedArgb and 0x00FFFFFF)
            Box(
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(argb or 0xFF000000.toInt()))
                    .border(if (selected) 2.5.dp else 1.dp, if (selected) Color.White else Color.White.copy(alpha = 0.35f), CircleShape)
                    .clickable { onSelect(argb) },
                contentAlignment = Alignment.Center
            ) {
                if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
        }
        if (onOpenCustomPicker != null) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.sweepGradient(
                            listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
                        )
                    )
                    .border(2.dp, Color.White, CircleShape)
                    .clickable(onClick = onOpenCustomPicker),
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.size(14.dp).clip(CircleShape).background(Color(selectedArgb or 0xFF000000.toInt())))
            }
        }
    }
}

@Composable
fun CustomColorPickerDialog(
    visible: Boolean,
    initialArgb: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    if (!visible) return
    val initHsv = remember(initialArgb) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initialArgb or 0xFF000000.toInt(), it) }
    }
    var hue by remember(initialArgb) { mutableFloatStateOf(initHsv[0]) }
    var sat by remember(initialArgb) { mutableFloatStateOf(initHsv[1]) }
    var value by remember(initialArgb) { mutableFloatStateOf(initHsv[2]) }
    var hexText by remember(initialArgb) {
        mutableStateOf(String.format("%06X", initialArgb and 0x00FFFFFF))
    }

    val currentArgb = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value))

    Dialog(onDismissRequest = onDismiss) {
        GlassContainer(CardShape, Modifier.fillMaxWidth(), frosted = true) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Pick Any Tile Color", style = MaterialTheme.typography.titleMedium, color = OnInk)

                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(164.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                        .pointerInput(Unit) {
                            detectTapGestures { off ->
                                sat = (off.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                value = 1f - (off.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val c = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value))
                                hexText = String.format("%06X", c and 0x00FFFFFF)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                sat = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                value = 1f - (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val c = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value))
                                hexText = String.format("%06X", c and 0x00FFFFFF)
                            }
                        }
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        val pureHue = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                        drawRect(Brush.horizontalGradient(listOf(Color.White, pureHue)))
                        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                        val cx = sat * size.width
                        val cy = (1f - value) * size.height
                        drawCircle(Color.White, 10.dp.toPx(), Offset(cx, cy), style = Stroke(2.5.dp.toPx()))
                        drawCircle(Color.Black.copy(alpha = 0.5f), 8.dp.toPx(), Offset(cx, cy), style = Stroke(1.2.dp.toPx()))
                    }
                }

                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .clip(Capsule())
                        .border(1.dp, Color.White.copy(alpha = 0.25f), Capsule())
                        .pointerInput(Unit) {
                            detectTapGestures { off ->
                                hue = ((off.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) * 360f
                                val c = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value))
                                hexText = String.format("%06X", c and 0x00FFFFFF)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                hue = ((change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) * 360f
                                val c = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value))
                                hexText = String.format("%06X", c and 0x00FFFFFF)
                            }
                        }
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawRect(
                            Brush.horizontalGradient(
                                listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
                            )
                        )
                        val hx = (hue / 360f) * size.width
                        drawCircle(Color.White, 11.dp.toPx(), Offset(hx, size.height / 2f), style = Stroke(2.5.dp.toPx()))
                    }
                }

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(Color(currentArgb)).border(1.5.dp, Color.White, CircleShape))
                    OutlinedTextField(
                        value = hexText,
                        onValueChange = { raw ->
                            val clean = raw.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }.take(6)
                            hexText = clean
                            if (clean.length == 6) {
                                val parsed = (0xFF000000.toInt() or clean.toInt(16))
                                val hsv = FloatArray(3)
                                android.graphics.Color.colorToHSV(parsed, hsv)
                                hue = hsv[0]; sat = hsv[1]; value = hsv[2]
                            }
                        },
                        prefix = { Text("#", color = OnInkMuted) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    LiquidButton(onClick = onDismiss, backdrop = LocalBackdrop.current, height = 38.dp, horizontalPadding = 14.dp) {
                        Text("Cancel", color = OnInk, style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.width(8.dp))
                    LiquidButton(
                        onClick = { onSelect(currentArgb); onDismiss() },
                        backdrop = LocalBackdrop.current,
                        tint = Color(currentArgb),
                        height = 38.dp,
                        horizontalPadding = 16.dp
                    ) {
                        Text("Apply", color = onTint(Color(currentArgb)), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
