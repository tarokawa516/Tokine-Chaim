package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.ChimeScheduleCalculator
import com.example.model.ChimeFrequency
import com.example.model.NextChimeSchedule
import com.example.ui.theme.DmMonoFamily
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ChimeDialCanvas(
    nowMillis: Long,
    frequency: ChimeFrequency,
    nextSchedule: NextChimeSchedule,
    isServiceRunning: Boolean,
    isQuietHours: Boolean,
    hourlyAccent: Boolean,
    rippleEventCounter: Long,
    modifier: Modifier = Modifier,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val surfaceLowest = MaterialTheme.colorScheme.surfaceContainerLowest
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    val infiniteTransition = rememberInfiniteTransition(label = "dialPulse")
    val pulseFraction by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseFraction",
    )

    val ripple1 = remember { Animatable(1f) }
    val ripple2 = remember { Animatable(1f) }

    LaunchedEffect(rippleEventCounter) {
        if (rippleEventCounter > 0L) {
            launch {
                ripple1.snapTo(0f)
                ripple1.animateTo(1f, animationSpec = tween(1600, easing = FastOutSlowInEasing))
            }
            launch {
                kotlinx.coroutines.delay(260L)
                ripple2.snapTo(0f)
                ripple2.animateTo(1f, animationSpec = tween(1750, easing = LinearEasing))
            }
        }
    }

    val minuteFraction = ChimeScheduleCalculator.getCurrentMinuteFraction(nowMillis)
    val currentTimeText = ChimeScheduleCalculator.formatClockHourMinute(nowMillis)
    val currentSecondsText = ChimeScheduleCalculator.formatClockSeconds(nowMillis)
    val nextTimeText = ChimeScheduleCalculator.formatHourMinute(
        nextSchedule.triggerHour,
        nextSchedule.triggerMinute,
    )
    val remainingMillis = (nextSchedule.triggerAtMillis - nowMillis).coerceAtLeast(0L)
    val countdownText = ChimeScheduleCalculator.formatCountdown(remainingMillis)
    val dialCd = stringResource(R.string.cd_chime_dial)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = dialCd }
            .testTag("chime_clock_dial"),
        contentAlignment = Alignment.Center,
    ) {
        val dialSize = maxWidth.coerceIn(256.dp, 328.dp)

        Box(
            modifier = Modifier
                .widthIn(max = dialSize)
                .fillMaxWidth()
                .aspectRatio(1f),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val outerRadius = size.minDimension / 2f - 10.dp.toPx()
                val ringRadius = outerRadius - 14.dp.toPx()

                // Soft atmospheric radial aura behind the dial
                val auraColor = when {
                    isServiceRunning && !isQuietHours -> primaryColor.copy(alpha = 0.13f + 0.05f * pulseFraction)
                    isServiceRunning && isQuietHours -> secondaryColor.copy(alpha = 0.10f)
                    else -> outlineVariant.copy(alpha = 0.14f)
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(auraColor, Color.Transparent),
                        center = center,
                        radius = outerRadius + 10.dp.toPx(),
                    ),
                    radius = outerRadius + 10.dp.toPx(),
                    center = center,
                )

                // Expanding acoustic ripple waves on chime playback
                if (ripple1.value < 0.99f) {
                    val r = ringRadius * (0.45f + 0.58f * ripple1.value)
                    drawCircle(
                        color = secondaryColor.copy(alpha = (1f - ripple1.value) * 0.45f),
                        radius = r,
                        center = center,
                        style = Stroke(width = (3.dp.toPx() * (1f - ripple1.value * 0.6f)).coerceAtLeast(1f)),
                    )
                }
                if (ripple2.value < 0.99f) {
                    val r = ringRadius * (0.40f + 0.64f * ripple2.value)
                    drawCircle(
                        color = primaryColor.copy(alpha = (1f - ripple2.value) * 0.35f),
                        radius = r,
                        center = center,
                        style = Stroke(width = (2.2.dp.toPx() * (1f - ripple2.value * 0.5f)).coerceAtLeast(1f)),
                    )
                }

                // Inner porcelain/washi dial face
                drawCircle(
                    color = surfaceLowest,
                    radius = ringRadius - 10.dp.toPx(),
                    center = center,
                )
                drawCircle(
                    color = outlineVariant.copy(alpha = 0.55f),
                    radius = ringRadius - 10.dp.toPx(),
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )

                // Base 60-minute ring track
                drawCircle(
                    color = outlineVariant.copy(alpha = 0.4f),
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = 4.dp.toPx()),
                )

                // Sweeping current-hour arc from :00 to current minute
                val sweepDegrees = (minuteFraction * 360f).coerceIn(0.5f, 360f)
                val arcColor = if (isServiceRunning) primaryColor else primaryColor.copy(alpha = 0.35f)
                drawArc(
                    color = arcColor,
                    startAngle = -90f,
                    sweepAngle = sweepDegrees,
                    useCenter = false,
                    topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                    size = Size(ringRadius * 2f, ringRadius * 2f),
                    style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round),
                )

                // 60 fine horological tick marks around the outer bezel
                for (minute in 0 until 60) {
                    val angleRad = ((minute * 6.0) - 90.0) * PI / 180.0
                    val isQuarter = minute % 15 == 0
                    val isFive = minute % 5 == 0
                    val tickOuter = outerRadius
                    val tickLength = when {
                        isQuarter -> 9.dp.toPx()
                        isFive -> 6.dp.toPx()
                        else -> 3.dp.toPx()
                    }
                    val tickInner = tickOuter - tickLength
                    val start = Offset(
                        center.x + (tickInner * cos(angleRad)).toFloat(),
                        center.y + (tickInner * sin(angleRad)).toFloat(),
                    )
                    val end = Offset(
                        center.x + (tickOuter * cos(angleRad)).toFloat(),
                        center.y + (tickOuter * sin(angleRad)).toFloat(),
                    )
                    drawLine(
                        color = if (isQuarter) {
                            onSurface.copy(alpha = 0.42f)
                        } else if (isFive) {
                            onSurfaceVariant.copy(alpha = 0.32f)
                        } else {
                            outlineVariant.copy(alpha = 0.45f)
                        },
                        start = start,
                        end = end,
                        strokeWidth = if (isQuarter) 1.8.dp.toPx() else 1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                // Active Chime Marks on the 60-minute ring
                val activeMarks = frequency.minuteMarks
                for (markMinute in activeMarks) {
                    val angleRad = ((markMinute * 6.0) - 90.0) * PI / 180.0
                    val nodeCenter = Offset(
                        center.x + (ringRadius * cos(angleRad)).toFloat(),
                        center.y + (ringRadius * sin(angleRad)).toFloat(),
                    )
                    val isNextTarget = markMinute == nextSchedule.triggerMinute
                    val isTopOfHour = markMinute == 0 && hourlyAccent
                    val nodeColor = when {
                        isTopOfHour -> secondaryColor
                        isNextTarget && isServiceRunning -> tertiaryColor
                        else -> primaryColor
                    }

                    // Breathing halo for the next upcoming chime node
                    if (isNextTarget && isServiceRunning) {
                        val haloRadius = (9.dp.toPx() + 5.dp.toPx() * pulseFraction)
                        drawCircle(
                            color = nodeColor.copy(alpha = 0.28f * (1f - pulseFraction * 0.45f)),
                            radius = haloRadius,
                            center = nodeCenter,
                        )
                    }

                    // Crisp outer border & inner dot
                    drawCircle(
                        color = surfaceLowest,
                        radius = if (isTopOfHour || isNextTarget) 7.2.dp.toPx() else 5.8.dp.toPx(),
                        center = nodeCenter,
                    )
                    drawCircle(
                        color = nodeColor,
                        radius = if (isTopOfHour || isNextTarget) 5.2.dp.toPx() else 3.8.dp.toPx(),
                        center = nodeCenter,
                    )
                }

                // Live minute indicator needle tip on the track
                val currentAngleRad = ((minuteFraction * 360.0) - 90.0) * PI / 180.0
                val handPos = Offset(
                    center.x + (ringRadius * cos(currentAngleRad)).toFloat(),
                    center.y + (ringRadius * sin(currentAngleRad)).toFloat(),
                )
                drawCircle(
                    color = onSurface,
                    radius = 3.2.dp.toPx(),
                    center = handPos,
                )
            }

            // Centered digital horological readout
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 28.dp),
            ) {
                // Status Pill
                val statusContainer = when {
                    isServiceRunning && isQuietHours -> MaterialTheme.colorScheme.secondaryContainer
                    isServiceRunning -> MaterialTheme.colorScheme.tertiaryContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                }
                val statusContent = when {
                    isServiceRunning && isQuietHours -> MaterialTheme.colorScheme.onSecondaryContainer
                    isServiceRunning -> MaterialTheme.colorScheme.onTertiaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val statusLabel = when {
                    isServiceRunning && isQuietHours -> stringResource(R.string.status_quiet_hours)
                    isServiceRunning -> stringResource(R.string.status_running)
                    else -> stringResource(R.string.status_stopped)
                }

                Surface(
                    color = statusContainer,
                    shape = RoundedCornerShape(50),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isServiceRunning) {
                                        statusContent.copy(alpha = 0.65f + 0.35f * pulseFraction)
                                    } else {
                                        statusContent.copy(alpha = 0.5f)
                                    },
                                ),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusContent,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Current Wall-Clock Time (HH:mm + :ss)
                Row(
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = currentTimeText,
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontFamily = DmMonoFamily,
                            fontSize = 46.sp,
                        ),
                        color = onSurface,
                    )
                    Text(
                        text = ":$currentSecondsText",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = DmMonoFamily,
                            fontWeight = FontWeight.Normal,
                        ),
                        color = onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp, start = 2.dp),
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Next Chime Time + Live Countdown
                Text(
                    text = "${stringResource(R.string.status_next_chime)} $nextTimeText",
                    style = MaterialTheme.typography.labelLarge,
                    color = primaryColor,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${stringResource(R.string.status_remaining_prefix)} $countdownText",
                    style = MaterialTheme.typography.labelMedium,
                    color = onSurfaceVariant,
                )
            }
        }
    }
}
