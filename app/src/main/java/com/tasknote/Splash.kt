package com.tasknote

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private val SplashBrown = Color(0xFF24130A)

/**
 * Continues the system splash (the orb on dark brown) with the full logo: it springs in over a golden
 * glow, holds for a moment, then grows slightly and fades into the app.
 */
@Composable
fun SplashOverlay(onFinished: () -> Unit) {
    val appear = remember { Animatable(0f) }
    val glow = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        glow.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        appear.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 120f))
        delay(700)
        exit.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        onFinished()
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = 1f - exit.value }.background(SplashBrown).pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(420.dp).graphicsLayer { alpha = glow.value; val s = 0.7f + 0.3f * glow.value + 0.25f * exit.value; scaleX = s; scaleY = s }
                .background(Brush.radialGradient(listOf(Color(0xFFFFB300).copy(alpha = 0.38f), Color.Transparent)))
        )
        Image(
            painterResource(R.drawable.logo_full), "TaskNote",
            Modifier.size(230.dp).graphicsLayer {
                val s = (0.7f + 0.3f * appear.value) * (1f + 0.08f * exit.value)
                scaleX = s; scaleY = s; alpha = appear.value.coerceIn(0f, 1f)
            },
            contentScale = ContentScale.Fit
        )
    }
}
