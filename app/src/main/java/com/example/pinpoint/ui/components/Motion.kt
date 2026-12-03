package com.example.pinpoint.ui.components

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.pinpoint.ui.theme.PinPointSurface
import com.example.pinpoint.ui.theme.SoftBorder

/**
 * PinPoint's motion language (Material motion: standard / emphasized-decelerate easing, short durations).
 * PinPoint is a task app, so motion explains feedback, state and continuity; nothing here makes a person wait.
 * Only transform, opacity and colour are animated. The system "Remove animations" setting is honoured by Compose
 * itself (every animation below ends instantly); [rememberReduceMotion] lets decorative extras skip their movement too.
 */
object Motion {
    /** Standard: things that move between states on screen. */
    val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    /** Emphasized decelerate: things that arrive (enter, expand). Confident, no overshoot. */
    val Decelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    /** Emphasized accelerate: things that leave. Exits are shorter than entrances. */
    val Accelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    const val Quick = 120      // press feedback
    const val Short = 200      // routine state change
    const val Medium = 320     // layout or overlay change
    const val Long = 560       // the one authored moment (submission confirmed)
}

/** True when the person turned animations off in system settings. */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
            .getOrDefault(false)
    }
}

/**
 * A tappable surface that gives immediate feedback: it settles to 97% while pressed. The scale is applied before the clip
 * so the rounded corners shrink with the content instead of cropping it.
 */
fun Modifier.pressable(shape: Shape, enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.97f else 1f,
        animationSpec = tween(Motion.Quick, easing = Motion.Standard),
        label = "press"
    )
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clip(shape)
        .clickable(interactionSource = source, indication = LocalIndication.current, enabled = enabled, onClick = onClick)
}

/** A calm pulse shared by every loading placeholder (one transition, only while a placeholder is on screen). */
@Composable
private fun rememberPulse(): Float {
    val transition = rememberInfiniteTransition(label = "pulse")
    val value by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = Motion.Standard), RepeatMode.Reverse),
        label = "pulse"
    )
    return value
}

@Composable
private fun SkeletonBar(widthFraction: Float, height: Int, pulse: Float) {
    Box(
        Modifier
            .fillMaxWidth(widthFraction)
            .height(height.dp)
            .alpha(pulse)
            .clip(RoundedCornerShape(8.dp))
            .background(SoftBorder)
    )
}

/** Report-card shaped placeholders shown while the first page of reports loads, instead of a bare "Loading..." line. */
@Composable
fun ReportListSkeleton(modifier: Modifier = Modifier, count: Int = 3) {
    val pulse = rememberPulse()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Loading reports" },
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(count) {
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = PinPointSurface) {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(44.dp).alpha(pulse).clip(CircleShape).background(SoftBorder))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SkeletonBar(0.55f, 14, pulse)
                        SkeletonBar(0.95f, 12, pulse)
                        SkeletonBar(0.4f, 12, pulse)
                    }
                }
            }
        }
    }
}
