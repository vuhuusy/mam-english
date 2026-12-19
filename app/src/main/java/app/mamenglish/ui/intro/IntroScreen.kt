package app.mamenglish.ui.intro

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.mamenglish.R
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Colours of the launcher icon; the intro continues the system splash, which uses them. */
private val Leaf = Color(0xFF1B6B50)
private val LeafLight = Color(0xFFA6F2CF)
private val Soil = Color(0xFFFFB870)

/** The launcher icon's shapes, in its 108-unit viewport. */
private object Sprout {
    val stem: Path = path("M52,50 L56,50 L56,76 L52,76 Z")
    val leftLeaf: Path = path("M54,54 C46,54 36,48 34,36 C46,36 54,42 54,54 Z")
    val rightLeaf: Path = path("M54,50 C54,38 62,30 76,30 C74,44 64,50 54,50 Z")
    val soil: Path = path("M38,76 L70,76 C70,80 66,82 62,82 L46,82 C42,82 38,80 38,76 Z")
    val seed: Path = path("M54,71 C56.2,71 57.5,72.8 57.5,74.5 C57.5,75.6 56,76 54,76 C52,76 50.5,75.6 50.5,74.5 C50.5,72.8 51.8,71 54,71 Z")

    private fun path(d: String) = PathParser().parsePathString(d).toPath()
}

/**
 * About two seconds on a cold start: the seed from the splash screen sprouts into the app's
 * logo, the name appears, then the intro fades into the app. Tap anywhere to skip. Skipped
 * entirely when the system's animations are turned off.
 */
@Composable
fun IntroScreen(onFinished: () -> Unit) {
    val context = LocalContext.current
    val finish by rememberUpdatedState(onFinished)
    val animationsOff = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    if (animationsOff) {
        LaunchedEffect(Unit) { finish() }
        return
    }

    val stem = remember { Animatable(0f) }
    val right = remember { Animatable(0f) }
    val left = remember { Animatable(0f) }
    val settle = remember { Animatable(0f) } // sprout moves up and shrinks into a logo
    val title = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }
    var skipped by remember { mutableStateOf(false) }
    val springy = CubicBezierEasing(0.34f, 1.4f, 0.64f, 1f) // slight overshoot: leaves "pop" open

    LaunchedEffect(skipped) {
        if (skipped) {
            exit.animateTo(1f, tween(180))
            finish()
            return@LaunchedEffect
        }
        coroutineScope {
            launch { stem.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
            launch { delay(300); right.animateTo(1f, tween(420, easing = springy)) }
            launch { delay(440); left.animateTo(1f, tween(420, easing = springy)) }
            launch { delay(820); settle.animateTo(1f, tween(480, easing = FastOutSlowInEasing)) }
            launch { delay(980); title.animateTo(1f, tween(420, easing = LinearOutSlowInEasing)) }
        }
        delay(520)
        exit.animateTo(1f, tween(320))
        finish()
    }

    IntroFrame(
        stem = stem.value, right = right.value, left = left.value, settle = settle.value, title = title.value, exit = exit.value,
        modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { skipped = true },
    )
}

/** One frame of the intro; every argument runs 0..1. Stateless, so frames can be previewed and tested. */
@Composable
fun IntroFrame(stem: Float, right: Float, left: Float, settle: Float, title: Float, exit: Float, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val label = stringResource(R.string.app_name)
    Box(
        modifier
            .fillMaxSize()
            .alpha(1f - exit)
            .background(Leaf)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        // Same box as the Android 12+ splash icon (288dp for a 108-unit viewport), so the seed
        // stays exactly where the system splash drew it.
        val lift = with(density) { (-72).dp.toPx() } * settle
        Canvas(
            Modifier
                .size(288.dp)
                .offset { IntOffset(0, lift.roundToInt()) },
        ) {
            val unit = size.width / 108f
            val shrink = 1f - 0.28f * settle
            scale(shrink, pivot = center) {
                scale(unit, pivot = Offset.Zero) { drawSprout(stem, right, left) }
            }
        }
        Column(
            Modifier
                .offset { IntOffset(0, with(density) { (56.dp + 24.dp * (1 - title)).roundToPx() }) }
                .alpha(title),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.headlineLarge, color = Color.White)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.signin_tagline), style = MaterialTheme.typography.bodyLarge, color = LeafLight)
        }
    }
}

/** Draws in the icon's 108-unit coordinates. */
private fun DrawScope.drawSprout(stem: Float, right: Float, left: Float) {
    // Seed shrinks away as the stem takes over.
    if (stem < 1f) drawPath(Sprout.seed, Color.White.copy(alpha = 1f - stem))
    // Stem grows upward from the soil (y 76 -> 50).
    val top = 76f - 26f * stem
    clipRect(left = 0f, top = top, right = 108f, bottom = 76f) { drawPath(Sprout.stem, Color.White) }
    // Leaves unfold from where they join the stem.
    if (right > 0f) scale(right, pivot = Offset(54f, 50f)) { drawPath(Sprout.rightLeaf, Color.White) }
    if (left > 0f) scale(left, pivot = Offset(54f, 54f)) { drawPath(Sprout.leftLeaf, LeafLight) }
    drawPath(Sprout.soil, Soil)
}

