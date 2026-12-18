package com.tasknote

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning

/** The three colours every gradient in the app is blended from. They follow the accent the person picks. */
@Immutable
class Brand(val start: Color, val mid: Color, val end: Color) {
    val brush: Brush get() = Brush.linearGradient(listOf(start, mid, end))
    /** The same gradient at partial opacity, for tinted surfaces and borders. */
    fun brush(alpha: Float): Brush = Brush.linearGradient(listOf(start.copy(alpha), mid.copy(alpha), end.copy(alpha)))
}

/**
 * Tonal blend of the accent: a deeper shade, the accent itself, and a warmer, lighter shade.
 * Copper becomes deep copper, copper, then amber.
 */
fun brandFor(accent: Color): Brand {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(accent.toArgb(), hsv)
    fun tone(hue: Float, sat: Float, value: Float) =
        Color.hsv(((hsv[0] + hue) % 360f + 360f) % 360f, (hsv[1] * sat).coerceIn(0.35f, 0.95f), (hsv[2] * value).coerceIn(0.35f, 0.84f))
    return Brand(tone(-4f, 1.0f, 0.80f), accent, tone(16f, 0.92f, 1.18f))
}

val LocalBrand = staticCompositionLocalOf { brandFor(Color(DefaultAccent)) }

/**
 * Warm page background: a soft cream (or deep brown) gradient with peach glows and two flowing,
 * glassy curves in opposite corners.
 */
@Composable
fun Modifier.appBackground(): Modifier {
    val c = MaterialTheme.colorScheme
    val dark = c.background.luminance() < 0.5f
    val top = if (dark) Color(0xFF1A130F) else Color(0xFFF5F1EC)
    val bottom = if (dark) Color(0xFF0E0907) else Color(0xFFE5DED6)
    val peach = if (dark) Color(0xFFB4693A) else Color(0xFFF2C4A0)
    return background(Brush.verticalGradient(listOf(top, c.background, bottom))).drawBehind {
        val w = size.width
        val h = size.height
        drawRect(Brush.radialGradient(listOf(peach.copy(alpha = if (dark) 0.20f else 0.42f), Color.Transparent), center = Offset(0f, h * 0.04f), radius = w * 0.95f))
        drawRect(Brush.radialGradient(listOf(peach.copy(alpha = if (dark) 0.16f else 0.38f), Color.Transparent), center = Offset(w, h * 0.96f), radius = w))
        // Top-left curve
        val upper = Path().apply { moveTo(0f, 0f); lineTo(w * 0.8f, 0f); cubicTo(w * 0.5f, h * 0.03f, w * 0.2f, h * 0.12f, 0f, h * 0.25f); close() }
        drawPath(upper, Brush.linearGradient(listOf(Color.White.copy(alpha = if (dark) 0.05f else 0.55f), peach.copy(alpha = if (dark) 0.06f else 0.22f)), Offset(0f, 0f), Offset(w * 0.6f, h * 0.2f)))
        val upperEdge = Path().apply { moveTo(w * 0.8f, 0f); cubicTo(w * 0.5f, h * 0.03f, w * 0.2f, h * 0.12f, 0f, h * 0.25f) }
        drawPath(upperEdge, Color.White.copy(alpha = if (dark) 0.10f else 0.65f), style = Stroke(1.5.dp.toPx()))
        // Bottom-right curve
        val lower = Path().apply { moveTo(w, h); lineTo(w * 0.25f, h); cubicTo(w * 0.55f, h * 0.97f, w * 0.85f, h * 0.89f, w, h * 0.74f); close() }
        drawPath(lower, Brush.linearGradient(listOf(peach.copy(alpha = if (dark) 0.07f else 0.26f), Color.White.copy(alpha = if (dark) 0.04f else 0.5f)), Offset(w * 0.4f, h * 0.8f), Offset(w, h)))
        val lowerEdge = Path().apply { moveTo(w * 0.25f, h); cubicTo(w * 0.55f, h * 0.97f, w * 0.85f, h * 0.89f, w, h * 0.74f) }
        drawPath(lowerEdge, Color.White.copy(alpha = if (dark) 0.10f else 0.6f), style = Stroke(1.5.dp.toPx()))
    }
}

/** Text filled with the brand gradient. */
@Composable
fun GradientText(text: String, style: TextStyle, modifier: Modifier = Modifier) =
    Text(text, modifier, style = style.copy(brush = LocalBrand.current.brush))

/**
 * The one card used everywhere: frosted glass. A translucent white surface over the warm page,
 * a bright hairline that fades toward the bottom edge, and a soft warm shadow. Colour is kept for
 * meaning: [stripe] paints an accent bar down the left edge, [tint] fills the card with a note colour.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    tint: Color? = null,
    contentColor: Color? = null,
    stripe: Brush? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val dark = c.background.luminance() < 0.5f
    val glass = Brush.linearGradient(if (dark) listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.05f)) else listOf(Color.White.copy(alpha = 0.90f), Color.White.copy(alpha = 0.68f)))
    val rim = Brush.linearGradient(if (dark) listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.05f)) else listOf(Color.White, Color(0xFFD8C6B6).copy(alpha = 0.6f)))
    var m = modifier
        .shadow(if (dark) 0.dp else 4.dp, shape, ambientColor = Color(0xFF7A4A2A).copy(alpha = 0.10f), spotColor = Color(0xFF7A4A2A).copy(alpha = 0.18f))
        .clip(shape)
        .let { if (tint != null) it.background(tint) else it.background(glass) }
        .border(1.dp, rim, shape)
    if (stripe != null) m = m.drawBehind { drawRect(stripe, size = Size(4.dp.toPx(), size.height)) }
    if (onClick != null || onLongClick != null) m = m.combinedClickable(onClick = onClick ?: {}, onLongClick = onLongClick)
    CompositionLocalProvider(LocalContentColor provides (contentColor ?: c.onSurface)) {
        Column(m, content = content)
    }
}

/** Small rounded label: a tinted background with coloured text and an optional icon. */
@Composable
fun MetaChip(text: String, color: Color, icon: ImageVector? = null) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(12.dp), tint = color)
        Text(text, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
    }
}

/** Round checkbox with a coloured ring. Fills and pops a tick when checked. The tap target is 48dp. */
@Composable
fun RoundCheck(checked: Boolean, onChange: (Boolean) -> Unit, ring: Color, modifier: Modifier = Modifier) {
    val fill by animateColorAsState(if (checked) ring else Color.Transparent, tween(200), label = "checkFill")
    val tick by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 500f), label = "checkTick")
    Box(
        modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Checkbox) { onChange(!checked) },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(fill).border(2.dp, ring, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Check, null, Modifier.size(16.dp).graphicsLayer { scaleX = tick; scaleY = tick }, tint = Color.White)
        }
    }
}

/** A circular progress ring that animates to its value; [content] sits in the middle. */
@Composable
fun ProgressRing(
    progress: Float, diameter: Dp, track: Color, fill: Brush, modifier: Modifier = Modifier,
    strokeWidth: Dp = 8.dp, content: @Composable BoxScope.() -> Unit = {}
) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(800), label = "ring")
    Box(modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = strokeWidth.toPx()
            val topLeft = Offset(sw / 2, sw / 2)
            val arc = Size(this.size.width - sw, this.size.height - sw)
            drawArc(track, 0f, 360f, false, topLeft = topLeft, size = arc, style = Stroke(sw))
            if (p > 0f) drawArc(fill, -90f, 360f * p, false, topLeft = topLeft, size = arc, style = Stroke(sw, cap = StrokeCap.Round))
        }
        content()
    }
}

/**
 * Primary action: brand gradient, white label, coloured glow. It bounces when pressed, and with
 * [shimmer] a band of light keeps sweeping across it to draw attention to the final action.
 */
@Composable
fun GradientButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, icon: ImageVector? = null, danger: Boolean = false, height: Dp = 52.dp, shimmer: Boolean = false
) {
    val brand = LocalBrand.current
    val shape = RoundedCornerShape(18.dp)
    val fill = if (danger) Brush.linearGradient(listOf(Color(0xFFE53935), Color(0xFFD81B60))) else brand.brush
    val glow = if (danger) Color(0xFFE53935) else brand.start
    val fade by animateFloatAsState(if (enabled) 1f else 0.38f, label = "buttonFade")
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed && enabled) 0.94f else 1f, spring(dampingRatio = 0.45f, stiffness = 520f), label = "buttonPress")
    val sweep = if (shimmer && enabled) rememberInfiniteTransition(label = "shimmer").animateFloat(
        0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "sweep"
    ) else null
    Row(
        modifier.height(height).graphicsLayer { scaleX = press; scaleY = press }.alpha(fade)
            .shadow(if (enabled) 8.dp else 0.dp, shape, ambientColor = glow, spotColor = glow)
            .clip(shape).background(fill)
            .drawBehind {
                val p = sweep?.value
                if (p != null) {
                    val x = -0.5f * size.width + p * 2f * size.width
                    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.32f), Color.Transparent), startX = x, endX = x + 0.5f * size.width))
                }
            }
            .clickable(interactionSource = source, indication = LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp), tint = Color.White); Spacer(Modifier.width(8.dp)) }
        Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge, fontSize = 16.sp, maxLines = 1)
    }
}

/** Secondary action: a tinted pill with a coloured hairline. */
@Composable
fun SoftButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    icon: ImageVector? = null, enabled: Boolean = true
) {
    val brand = LocalBrand.current
    val primary = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier.heightIn(min = 44.dp).alpha(if (enabled) 1f else 0.4f)
            .clip(shape).background(brand.brush(0.14f)).border(1.dp, brand.start.copy(alpha = 0.30f), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = primary); Spacer(Modifier.width(6.dp)) }
        Text(text, color = primary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

/** Filter or choice pill. Selected fills smoothly with the brand gradient. */
@Composable
fun AppChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, leading: (@Composable () -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    val brand = LocalBrand.current
    val on by animateFloatAsState(if (selected) 1f else 0f, tween(220), label = "chip")
    Row(
        modifier.heightIn(min = 36.dp).clip(CircleShape)
            .background(c.surface).background(brand.brush(on))
            .border(1.dp, c.outlineVariant.copy(alpha = 1f - on), CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        leading?.invoke()
        Text(
            label, style = MaterialTheme.typography.labelLarge, maxLines = 1,
            color = lerp(c.onSurface, Color.White, on)
        )
    }
}

/** Popup frame: rounded, gradient hairline, brand-coloured top edge, and a short scale-in. */
@Composable
fun AppDialog(onDismiss: () -> Unit, danger: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val brand = LocalBrand.current
    val c = MaterialTheme.colorScheme
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        AnimatedVisibility(shown, enter = fadeIn(tween(160)) + scaleIn(tween(220), initialScale = 0.88f)) {
            Surface(
                Modifier.padding(24.dp).widthIn(max = 420.dp).fillMaxWidth(),
                shape = RoundedCornerShape(28.dp), color = c.surface, contentColor = c.onSurface,
                shadowElevation = 20.dp, border = BorderStroke(1.dp, brand.brush(0.45f))
            ) {
                Column {
                    Box(
                        Modifier.fillMaxWidth().height(6.dp)
                            .background(if (danger) Brush.linearGradient(listOf(Color(0xFFE53935), Color(0xFFD81B60))) else brand.brush)
                    )
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
                }
            }
        }
    }
}

/** Round icon badge used at the top of dialogs and empty states. */
@Composable
fun IconBadge(icon: ImageVector, color: Color, size: Dp = 48.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(size / 2), tint = color)
    }
}

@Composable
fun Confirm(title: String, body: String, action: String, close: () -> Unit, danger: Boolean = true, run: () -> Unit) =
    AppDialog(close, danger) {
        IconBadge(if (danger) Icons.Filled.Warning else Icons.Filled.Info, if (danger) Color(0xFFE53935) else MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            TextButton(close) { Text("Cancel") }
            GradientButton(action, { close(); run() }, danger = danger, height = 44.dp)
        }
    }
