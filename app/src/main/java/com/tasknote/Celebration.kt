package com.tasknote

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val Gold = Color(0xFFFFB300)

private class Piece(
    val angle: Float, val speed: Float, val w: Float, val h: Float,
    val color: Color, val spin: Float, val phase: Float
)

private const val SECONDS = 2.8f

/**
 * Shown when a match is finished: a confetti burst and a gold ring pulse behind a winner card that
 * springs into place. It blocks touches until the person taps the button (or presses Back).
 */
@Composable
fun CelebrationOverlay(headline: String, lines: List<String>, onDismiss: () -> Unit) {
    val brand = LocalBrand.current
    val time = remember { Animatable(0f) }
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { time.animateTo(1f, tween((SECONDS * 1000).toInt(), easing = LinearEasing)) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 170f)) }

    val palette = remember(brand) { listOf(Gold, Color(0xFFFFD54F), Color(0xFFFF8F00), Color.White, brand.start, brand.mid, brand.end) }
    val pieces = remember(palette) {
        val rnd = Random(11)
        List(110) {
            Piece(
                angle = (-Math.PI.toFloat()) + rnd.nextFloat() * Math.PI.toFloat() * 2f,
                speed = 0.35f + rnd.nextFloat() * 0.95f,
                w = 5f + rnd.nextFloat() * 6f, h = 9f + rnd.nextFloat() * 9f,
                color = palette[rnd.nextInt(palette.size)],
                spin = (rnd.nextFloat() - 0.5f) * 900f, phase = rnd.nextFloat() * 360f
            )
        }
    }
    val glow by rememberInfiniteTransition(label = "badgeGlow").animateFloat(
        0.92f, 1.08f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "badge"
    )

    Box(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f * pop.value.coerceIn(0f, 1f)))
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val t = time.value * SECONDS
            val w = size.width
            val origin = Offset(w / 2f, size.height * 0.42f)
            // Ring pulse
            val ring = (time.value * 3.2f).coerceIn(0f, 1f)
            if (ring < 1f) drawCircle(Gold.copy(alpha = 0.7f * (1f - ring)), radius = w * 0.15f + w * 0.75f * ring, center = origin, style = Stroke(width = 6.dp.toPx() * (1f - ring) + 1f))
            // Confetti: thrown outward from the card, then pulled down by gravity, fading at the end
            val fade = (1f - (time.value - 0.7f) / 0.3f).coerceIn(0f, 1f)
            pieces.forEach { p ->
                val x = origin.x + cos(p.angle) * p.speed * w * t
                val y = origin.y + sin(p.angle) * p.speed * w * t + 0.5f * 1.5f * w * t * t
                rotate(p.phase + p.spin * t, pivot = Offset(x, y)) {
                    drawRect(p.color.copy(alpha = fade), topLeft = Offset(x - p.w / 2, y - p.h / 2), size = Size(p.w.dp.toPx() * 0.5f, p.h.dp.toPx() * 0.5f))
                }
            }
        }
        Surface(
            Modifier.padding(28.dp).widthIn(max = 380.dp).fillMaxWidth()
                .graphicsLayer { val s = 0.6f + 0.4f * pop.value; scaleX = s; scaleY = s; alpha = pop.value.coerceIn(0f, 1f) }
                .shadow(28.dp, MaterialTheme.shapes.large, ambientColor = Gold, spotColor = Gold),
            shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                Modifier.border(1.5.dp, brand.brush(0.7f), MaterialTheme.shapes.large).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    Modifier.size(72.dp).graphicsLayer { scaleX = glow; scaleY = glow }.clip(CircleShape)
                        .background(Color(0xFFFFE082).copy(alpha = 0.35f)).border(2.dp, Gold, CircleShape),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Filled.Star, null, Modifier.size(40.dp), tint = Gold) }
                Text("MATCH COMPLETE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                GradientText(headline, MaterialTheme.typography.headlineMedium.copy(textAlign = TextAlign.Center), Modifier.fillMaxWidth())
                lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline, textAlign = TextAlign.Center) }
                Spacer(Modifier.height(4.dp))
                GradientButton("View scorecard", onDismiss, Modifier.fillMaxWidth(), shimmer = true)
            }
        }
    }
}
