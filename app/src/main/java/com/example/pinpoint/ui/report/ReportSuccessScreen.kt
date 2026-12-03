package com.example.pinpoint.ui.report

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.pinpoint.ui.theme.*
import com.example.pinpoint.ui.components.Motion
import com.example.pinpoint.ui.components.StatusPill
import com.example.pinpoint.ui.components.rememberReduceMotion
import com.example.pinpoint.ui.components.shortIssueCode

/** Submission confirmation styled to PDF Board 3.8 (concentric violet halo, charcoal ticket card, 3-step expectation list). */
@Composable
fun ReportSuccessScreen(
    onViewReportsClick: () -> Unit,
    onHomeClick: () -> Unit,
    pending: Boolean = false,
    reportId: String? = null
) {
    val reduceMotion = rememberReduceMotion()
    val cardEntrance = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduceMotion) { delay(200); cardEntrance.animateTo(1f, tween(Motion.Medium, easing = Motion.Decelerate)) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(White)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Concentric soft violet halo with solid violet centre checkmark (PDF 3.8). It arrives as a ripple: core, then rings, then the check draws.
        SubmissionBurst(description = "Report submitted")

        Spacer(Modifier.height(22.dp))

        Text(
            text = if (pending) "Report Saved on Device" else "Report submitted!",
            style = MaterialTheme.typography.headlineMedium,
            color = Black,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(8.dp))

        Text(
            text = if (pending)
                "Your report is saved safely on this device and will upload automatically once your connection returns."
            else "Thank you for helping your community. Your barangay will review it shortly.",
            style = MaterialTheme.typography.bodyMedium,
            color = MutedText,
            textAlign = TextAlign.Center
        )

        if (!reportId.isNullOrBlank()) {
            Spacer(Modifier.height(22.dp))
            Surface(
                modifier = Modifier.fillMaxWidth().graphicsLayer {
                    alpha = cardEntrance.value
                    translationY = (1f - cardEntrance.value) * 10.dp.toPx()
                },
                shape = RoundedCornerShape(20.dp),
                color = InkCard
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Report number", style = MaterialTheme.typography.labelSmall, color = DarkBarText)
                        StatusPill(if (pending) "Waiting to sync" else "Pending")
                    }
                    Text(
                        shortIssueCode(reportId),
                        style = MaterialTheme.typography.headlineSmall,
                        color = Amber,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        Spacer(Modifier.height(22.dp))

        // Vertical 3-step next-steps timeline (PDF 3.8)
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ConfirmationStep(
                label = if (pending) "Saved offline on this device" else "Report received",
                done = true,
                active = false
            )
            ConfirmationStep(
                label = if (pending) "Uploads automatically when back online" else "Acknowledged by barangay officials",
                done = false,
                active = true
            )
            ConfirmationStep(
                label = "You'll be notified at every status update",
                done = false,
                active = false
            )
        }

        Spacer(Modifier.height(28.dp))

        Button(
            onClick = onViewReportsClick,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Violet, contentColor = White)
        ) {
            Text("View My Reports", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(10.dp))

        Surface(
            modifier = Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)),
            shape = RoundedCornerShape(14.dp),
            color = PinPointSurface,
            onClick = onHomeClick
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("Back to Home", style = MaterialTheme.typography.titleSmall, color = Black, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ConfirmationStep(label: String, done: Boolean, active: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(if (done) Violet else if (active) White else SoftBorder)
                .then(if (active) Modifier.border(2.dp, Violet, CircleShape) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            if (done) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = White, modifier = Modifier.size(14.dp))
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (done || active) Black else MutedText,
            fontWeight = if (done) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

/**
 * The one authored moment: a submitted report "lands". The core settles first, the two halo rings follow outward and a single ripple
 * fades past the outer ring; then the check draws itself. About 0.7 s in total, no bounce, and the text below is readable immediately.
 * Reduced motion shows the finished graphic at once.
 */
@Composable
private fun SubmissionBurst(description: String) {
    val reduceMotion = rememberReduceMotion()
    val start = if (reduceMotion) 1f else 0f
    val core = remember { Animatable(start) }
    val mid = remember { Animatable(start) }
    val outer = remember { Animatable(start) }
    val check = remember { Animatable(start) }
    val ripple = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (reduceMotion) return@LaunchedEffect
        launch { core.animateTo(1f, tween(Motion.Medium, easing = Motion.Decelerate)) }
        launch { delay(70); mid.animateTo(1f, tween(Motion.Medium + 40, easing = Motion.Decelerate)) }
        launch { delay(140); outer.animateTo(1f, tween(Motion.Medium + 80, easing = Motion.Decelerate)) }
        launch { delay(140); ripple.animateTo(1f, tween(Motion.Long, easing = Motion.Decelerate)) }
        launch { delay(180); check.animateTo(1f, tween(Motion.Short + 60, easing = Motion.Standard)) }
    }
    Box(
        modifier = Modifier.size(116.dp).semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(116.dp)
                .graphicsLayer { val s = 0.7f + 0.3f * outer.value; scaleX = s; scaleY = s; alpha = outer.value }
                .clip(CircleShape).background(VioletTint.copy(alpha = 0.55f))
        )
        Box(
            Modifier.size(86.dp)
                .graphicsLayer { val s = 0.7f + 0.3f * mid.value; scaleX = s; scaleY = s; alpha = mid.value }
                .clip(CircleShape).background(VioletTint)
        )
        Box(
            Modifier.size(56.dp)
                .graphicsLayer { val s = 0.6f + 0.4f * core.value; scaleX = s; scaleY = s; alpha = core.value }
                .clip(CircleShape).background(Violet),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(30.dp)) {
                if (check.value > 0.001f) {
                    val w = size.width; val h = size.height
                    val full = Path().apply {
                        moveTo(w * 0.14f, h * 0.54f); lineTo(w * 0.40f, h * 0.80f); lineTo(w * 0.88f, h * 0.24f)
                    }
                    val shown = Path()
                    val measure = PathMeasure().apply { setPath(full, false) }
                    measure.getSegment(0f, measure.length * check.value, shown, true)
                    drawPath(shown, White, style = Stroke(width = 3.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
        Canvas(Modifier.size(116.dp)) {
            val p = ripple.value
            if (p > 0f && p < 1f) {
                drawCircle(
                    color = Violet.copy(alpha = 0.32f * (1f - p)),
                    radius = size.minDimension / 2f * (1f + 0.45f * p),
                    center = Offset(size.width / 2f, size.height / 2f),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }
    }
}
