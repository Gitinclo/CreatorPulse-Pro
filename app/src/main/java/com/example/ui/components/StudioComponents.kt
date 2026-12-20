package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.PhosphorMint
import com.example.ui.theme.StudioCarbonSlate
import com.example.ui.theme.StudioHairlineBorder
import com.example.ui.theme.StudioMagenta
import com.example.ui.theme.StudioMidnightGraphite

@Composable
fun StudioSectionHeader(
    title: String,
    subtitle: String? = null,
    badge: String? = null,
    badgeColor: Color = ElectricCyan,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (!badge.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            StudioBadgeChip(text = badge, tint = badgeColor)
        }
    }
}

@Composable
fun StudioBadgeChip(
    text: String,
    tint: Color = ElectricCyan,
    modifier: Modifier = Modifier
) {
    Surface(
        color = tint.copy(alpha = 0.14f),
        shape = CircleShape,
        modifier = modifier.border(1.dp, tint.copy(alpha = 0.45f), CircleShape)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun MetricReadoutCard(
    label: String,
    value: String,
    accent: Color = ElectricCyan,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = StudioMidnightGraphite),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.border(1.dp, StudioHairlineBorder, MaterialTheme.shapes.medium)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StatusBanner(
    message: String,
    isError: Boolean = false,
    isSuccess: Boolean = false,
    modifier: Modifier = Modifier
) {
    val accent = when {
        isError -> StudioMagenta
        isSuccess -> PhosphorMint
        else -> AmberWarning
    }
    Surface(
        color = accent.copy(alpha = 0.14f),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = 0.5f), MaterialTheme.shapes.medium)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(12.dp)
        )
    }
}

@Composable
fun ThumbnailSafeZoneOverlay(
    isVerticalShorts: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
        val marginX = size.width * 0.06f
        val marginY = size.height * 0.08f
        drawRect(
            color = ElectricCyan.copy(alpha = 0.65f),
            topLeft = Offset(marginX, marginY),
            size = Size(size.width - marginX * 2f, size.height - marginY * 2f),
            style = Stroke(width = 2.5f, pathEffect = dash)
        )
        if (!isVerticalShorts) {
            // YouTube bottom-right duration timestamp pill mask
            val pillW = size.width * 0.18f
            val pillH = size.height * 0.14f
            drawRect(
                color = StudioMagenta.copy(alpha = 0.35f),
                topLeft = Offset(size.width - pillW - 14f, size.height - pillH - 14f),
                size = Size(pillW, pillH)
            )
        } else {
            // Shorts right-rail & bottom caption safe mask
            drawRect(
                color = StudioMagenta.copy(alpha = 0.25f),
                topLeft = Offset(size.width * 0.80f, size.height * 0.42f),
                size = Size(size.width * 0.18f, size.height * 0.46f)
            )
        }
    }
}

@Composable
fun LiveVoiceOrb(
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "live_orb")
    val pulse by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )
    val scale = if (isActive) pulse else 0.95f

    Box(
        modifier = modifier.size(148.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = (size.minDimension / 2f) * 0.72f * scale
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        (if (isActive) ElectricCyan else StudioCarbonSlate).copy(alpha = 0.55f),
                        (if (isActive) StudioMagenta else StudioMidnightGraphite).copy(alpha = 0.18f),
                        Color.Transparent
                    )
                ),
                radius = radius * 1.32f
            )
            drawCircle(
                color = if (isActive) ElectricCyan else StudioHairlineBorder,
                radius = radius,
                style = Stroke(width = 4f)
            )
        }
        Surface(
            color = if (isActive) ElectricCyan.copy(alpha = 0.2f) else StudioMidnightGraphite,
            shape = CircleShape,
            modifier = Modifier
                .size(84.dp)
                .border(1.dp, if (isActive) ElectricCyan else StudioHairlineBorder, CircleShape)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = if (isActive) "LIVE" else "STANDBY",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isActive) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
