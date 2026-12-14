package fr.perso.kanape

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val LOGO_RATIO = 2093f / 3308f

/**
 * Écran d'ouverture : le logo tombe en place, un anneau de feu s'élargit, des braises montent,
 * le blason s'illumine de rouge, un reflet doré le traverse, puis « Kanapé » apparaît.
 * Environ 3,5 s ; un appui (OK, toucher) le passe.
 */
@Composable
fun SplashScreen(onDone: () -> Unit) {
    var finished by remember { mutableStateOf(false) }
    val finish = { if (!finished) { finished = true; onDone() } }

    val appear = remember { Animatable(0f) }
    val scale = remember { Animatable(0.55f) }
    val ring = remember { Animatable(0f) }
    val glow = remember { Animatable(0f) }
    val shine = remember { Animatable(-0.4f) }
    val word = remember { Animatable(0f) }
    val embers = remember { Animatable(0f) }
    val exit = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        launch { appear.animateTo(1f, tween(500)) }
        launch { scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 170f)) }
        launch { delay(400); embers.animateTo(1f, tween(2600, easing = LinearEasing)) }
        launch { delay(550); ring.animateTo(1f, tween(1100, easing = LinearOutSlowInEasing)) }
        launch {
            delay(700)
            glow.animateTo(1f, tween(800))
            glow.animateTo(0.45f, tween(800))
        }
        launch { delay(1100); shine.animateTo(1.4f, tween(1000, easing = FastOutSlowInEasing)) }
        launch { delay(1700); word.animateTo(1f, tween(600)) }
        delay(3100)
        exit.animateTo(0f, tween(450))
        finish()
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                alpha = exit.value
                val s = 1f + (1f - exit.value) * 0.08f
                scaleX = s; scaleY = s
            }
            .background(Brush.radialGradient(listOf(Color(0xFF2A0A06), Night)))
            .focusRequester(focus)
            .onPreviewKeyEvent { if (it.type == KeyEventType.KeyDown) finish(); true }
            .focusable()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { finish() },
        contentAlignment = Alignment.Center,
    ) {
        // Anneau de feu et braises
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height * 0.44f)
            val base = size.minDimension * 0.12f
            val r = ring.value
            if (r > 0f && r < 1f) {
                drawCircle(
                    color = Color(0xFFFF3B1F).copy(alpha = (1f - r) * 0.9f),
                    radius = base * (0.3f + 3.2f * r), center = c, style = Stroke(width = 3.dp.toPx()),
                )
            }
            val p = embers.value
            if (p > 0f) {
                for (i in 0 until 14) {
                    val start = (i * 0.13f) % 1.3f / 2.6f
                    val t = ((p - start) / 0.85f).coerceIn(0f, 1f)
                    if (t <= 0f || t >= 1f) continue
                    val x = size.width * (0.08f + i * 0.063f) + (if (i % 2 == 0) -1 else 1) * (10 + i * 3) * t
                    val y = size.height * (1.04f - 0.85f * t)
                    val a = if (t < 0.15f) t / 0.15f else 1f - t
                    drawCircle(Color(0xFFFF3B1F).copy(alpha = a * 0.5f), radius = 7.dp.toPx(), center = Offset(x, y))
                    drawCircle(Color(0xFFFF6A2A).copy(alpha = a), radius = 3.dp.toPx(), center = Offset(x, y))
                }
            }
        }

        Column(
            Modifier.fillMaxHeight(0.8f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier.fillMaxHeight(0.78f).aspectRatio(LOGO_RATIO)
                    .graphicsLayer {
                        alpha = appear.value
                        scaleX = scale.value; scaleY = scale.value
                        translationY = (1f - appear.value) * -60f
                    },
            ) {
                // Halo rouge derrière le blason
                Box(
                    Modifier.matchParentSize()
                        .graphicsLayer { alpha = glow.value; scaleX = 1.35f; scaleY = 1.25f }
                        .background(Brush.radialGradient(listOf(Color(0xAAFF2A00), Color.Transparent))),
                )
                // Blason + reflet doré limité à sa forme
                Box(
                    Modifier.matchParentSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            val x0 = size.width * shine.value
                            drawRect(
                                brush = Brush.linearGradient(
                                    listOf(Color.Transparent, Color(0x55FFFFFF), Color(0xCCFFE9A8), Color(0x55FFFFFF), Color.Transparent),
                                    start = Offset(x0 - size.width * 0.35f, 0f),
                                    end = Offset(x0 + size.width * 0.35f, size.height * 0.35f),
                                ),
                                blendMode = BlendMode.SrcAtop,
                            )
                        },
                ) {
                    Image(
                        painter = painterResource(R.drawable.logo_splash),
                        contentDescription = "Logo Corneille, Le Central Lyon",
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                "Kanapé", color = Accent, fontWeight = FontWeight.Black,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.graphicsLayer {
                    alpha = word.value
                    translationY = (1f - word.value) * 24f
                },
            )
        }
    }
}
