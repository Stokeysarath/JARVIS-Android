package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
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
import com.example.R
import com.example.memory.ConversationMessageEntity
import com.example.ui.theme.JarvisAmber
import com.example.ui.theme.JarvisBorderSubtle
import com.example.ui.theme.JarvisCobalt
import com.example.ui.theme.JarvisCrimson
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.JarvisEmerald
import com.example.ui.theme.JarvisIceText
import com.example.ui.theme.JarvisMutedText
import com.example.ui.theme.JarvisSurfaceCard
import com.example.ui.theme.JarvisSurfaceElevated
import com.example.voice.AssistantActivityState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun JarvisCoreOrb(
    state: AssistantActivityState,
    onActivateMic: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColor by animateColorAsState(
        targetValue = when (state) {
            AssistantActivityState.LISTENING -> JarvisEmerald
            AssistantActivityState.THINKING -> JarvisCobalt
            AssistantActivityState.EXECUTING -> JarvisAmber
            AssistantActivityState.SPEAKING -> JarvisCyan
            AssistantActivityState.WAKE_LISTENING -> JarvisCyan.copy(alpha = 0.85f)
            AssistantActivityState.IDLE -> JarvisCyan.copy(alpha = 0.65f)
        },
        label = "coreColor"
    )

    val isActive = state != AssistantActivityState.IDLE
    val transition = rememberInfiniteTransition(label = "coreOrbit")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isActive) 4500 else 12000, easing = LinearEasing)
        ),
        label = "rotation"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isActive) 900 else 2200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val cd = stringResource(R.string.jarvis_core_cd)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(196.dp)
            .clip(CircleShape)
            .clickable(onClick = onActivateMic)
            .semantics { contentDescription = cd }
            .testTag("jarvis_core_orb")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension / 2f

            // Subtle radial glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(activeColor.copy(alpha = 0.28f), Color.Transparent),
                    center = center,
                    radius = maxR
                ),
                radius = maxR
            )

            // Outer segmented arc
            drawArc(
                color = activeColor.copy(alpha = 0.85f),
                startAngle = rotation,
                sweepAngle = 240f,
                useCenter = false,
                topLeft = Offset(center.x - maxR * 0.86f, center.y - maxR * 0.86f),
                size = Size(maxR * 1.72f, maxR * 1.72f),
                style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
            )

            // Inner counter-rotating ring
            drawArc(
                color = JarvisCobalt.copy(alpha = 0.9f),
                startAngle = -rotation * 1.3f,
                sweepAngle = 190f,
                useCenter = false,
                topLeft = Offset(center.x - maxR * 0.68f, center.y - maxR * 0.68f),
                size = Size(maxR * 1.36f, maxR * 1.36f),
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )

            // Central reactor ring
            drawCircle(
                color = activeColor.copy(alpha = 0.35f),
                radius = maxR * 0.48f * pulse,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
            drawCircle(
                color = JarvisSurfaceElevated,
                radius = maxR * 0.38f,
                center = center
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Default.Mic,
                contentDescription = stringResource(R.string.jarvis_mic_cd),
                tint = activeColor,
                modifier = Modifier.size(30.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = when (state) {
                    AssistantActivityState.IDLE -> "STANDBY"
                    AssistantActivityState.WAKE_LISTENING -> "WAKE ON"
                    AssistantActivityState.LISTENING -> "LISTENING"
                    AssistantActivityState.THINKING -> "THINKING"
                    AssistantActivityState.EXECUTING -> "EXECUTING"
                    AssistantActivityState.SPEAKING -> "SPEAKING"
                },
                style = MaterialTheme.typography.labelSmall,
                color = activeColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun AudioWaveform(
    levels: List<Float>,
    state: AssistantActivityState,
    modifier: Modifier = Modifier
) {
    val barColor = when (state) {
        AssistantActivityState.LISTENING -> JarvisEmerald
        AssistantActivityState.EXECUTING -> JarvisAmber
        AssistantActivityState.THINKING -> JarvisCobalt
        else -> JarvisCyan
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
    ) {
        if (levels.isEmpty()) return@Canvas
        val barWidth = (size.width / (levels.size * 1.65f)).coerceAtLeast(3.dp.toPx())
        val gap = (size.width - barWidth * levels.size) / (levels.size - 1).coerceAtLeast(1)
        val centerY = size.height / 2f

        levels.forEachIndexed { idx, level ->
            val h = (size.height * level.coerceIn(0.08f, 1f)).coerceAtLeast(4.dp.toPx())
            val x = idx * (barWidth + gap)
            drawRoundRect(
                color = barColor.copy(alpha = 0.35f + (level * 0.65f)),
                topLeft = Offset(x, centerY - h / 2f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun ConversationCard(
    message: ConversationMessageEntity,
    modifier: Modifier = Modifier
) {
    val isUser = message.role == "user"
    val timeText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.timestampMs))

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = if (isUser) JarvisSurfaceElevated else JarvisSurfaceCard,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            border = BorderStroke(
                width = 1.dp,
                color = if (isUser) JarvisCobalt.copy(alpha = 0.55f) else JarvisBorderSubtle
            ),
            modifier = Modifier.fillMaxWidth(0.92f)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isUser) "YOU" else "J.A.R.V.I.S.",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isUser) JarvisCobalt else JarvisCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (message.verified != null) {
                            Icon(
                                imageVector = if (message.verified) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                contentDescription = if (message.verified) "Verified action" else "Unverified or failed",
                                tint = if (message.verified) JarvisEmerald else JarvisAmber,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = JarvisMutedText
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = JarvisIceText
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Surface(
        color = accent.copy(alpha = 0.14f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(accent, CircleShape)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                maxLines = 1
            )
        }
    }
}

@Composable
fun JarvisSubScreenTopBar(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    onEmergencyStop: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(48.dp)
                .testTag("nav_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Navigate back",
                tint = JarvisIceText
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = JarvisIceText
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisMutedText
                )
            }
        }
        if (onEmergencyStop != null) {
            IconButton(
                onClick = onEmergencyStop,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("topbar_emergency_stop")
            ) {
                Icon(
                    imageVector = Icons.Default.Stop,
                    contentDescription = stringResource(R.string.jarvis_stop_cd),
                    tint = JarvisCrimson
                )
            }
        }
    }
}
