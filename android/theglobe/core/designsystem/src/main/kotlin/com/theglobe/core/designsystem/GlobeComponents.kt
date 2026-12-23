package com.theglobe.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.theglobe.core.model.ServiceType
import com.theglobe.core.model.SpeedSample
import kotlinx.collections.immutable.ImmutableList
import kotlin.math.abs

@Composable
fun GlobeCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    accentBorder: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val border = BorderStroke(
        width = 1.dp,
        color = accentBorder?.copy(alpha = 0.36f) ?: MaterialTheme.colorScheme.outlineVariant,
    )
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = border,
        ) {
            Column(modifier = Modifier.padding(14.dp), content = content)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = border,
        ) {
            Column(modifier = Modifier.padding(14.dp), content = content)
        }
    }
}

@Composable
private fun readableAccent(color: Color): Color {
    val isLightBg = MaterialTheme.colorScheme.background.luminance() > 0.5f
    return if (isLightBg) lerp(color, Color.Black, 0.36f) else color
}

@Composable
fun ServiceBadge(
    serviceType: ServiceType,
    label: String = serviceType.displayName,
    modifier: Modifier = Modifier,
) {
    val rawAccent = GlobeColors.accentFor(serviceType)
    val fg = readableAccent(rawAccent)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(7.dp),
        color = rawAccent.copy(alpha = 0.15f),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.34f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(fg),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val fg = readableAccent(color)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.17f),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun RatingPill(
    rating: Double,
    modifier: Modifier = Modifier,
) {
    if (rating <= 0.0) return
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = Color.Black.copy(alpha = 0.72f),
        border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.18f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = null,
                tint = GlobeColors.GoldPrimary,
                modifier = Modifier.size(11.dp),
            )
            Text(
                text = "%.1f".format(rating),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
            )
        }
    }
}

@Composable
fun MediaSpecChip(
    label: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
) {
    if (label.isBlank()) return
    val bg = if (highlight) GlobeColors.GoldPrimary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (highlight) readableAccent(GlobeColors.GoldPrimary) else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = bg,
        border = BorderStroke(0.75.dp, fg.copy(alpha = 0.25f)),
    ) {
        Text(
            text = label.uppercase(),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (!eyebrow.isNullOrBlank()) {
                Text(
                    text = eyebrow.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

private val PosterFallbackPalettes = listOf(
    Color(0xFF1A2238) to Color(0xFF3E4E6E),
    Color(0xFF141E27) to Color(0xFF2D4356),
    Color(0xFF231934) to Color(0xFF4A3768),
    Color(0xFF1B2A22) to Color(0xFF3D5A47),
    Color(0xFF2E1824) to Color(0xFF6B364E),
    Color(0xFF101F33) to Color(0xFF2B4C7E),
    Color(0xFF2A2118) to Color(0xFF664F33),
    Color(0xFF152A30) to Color(0xFF2C5E6B),
)

/**
 * Scroll-safe poster/artwork image using Coil 3.
 * Crossfade is OFF by default for list items to guarantee zero scroll jank.
 */
@Composable
fun GlobePosterImage(
    url: String,
    title: String,
    serviceType: ServiceType,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    targetWidthPx: Int = 260,
    targetHeightPx: Int = 390,
    enableCrossfade: Boolean = false,
) {
    val (topColor, bottomColor) = remember(title, serviceType) {
        PosterFallbackPalettes[abs(title.hashCode()) % PosterFallbackPalettes.size]
    }
    val context = LocalContext.current
    val request = remember(url, targetWidthPx, targetHeightPx, enableCrossfade) {
        ImageRequest.Builder(context)
            .data(url.ifBlank { null })
            .size(targetWidthPx, targetHeightPx)
            .crossfade(enableCrossfade)
            .build()
    }
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(topColor, bottomColor)))
            .border(0.75.dp, Color.White.copy(alpha = 0.10f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title.split(" ").take(2).mapNotNull { it.firstOrNull() }.joinToString("").uppercase().ifBlank { title.take(2).uppercase() },
            style = MaterialTheme.typography.titleLarge,
            color = Color.White.copy(alpha = 0.72f),
            fontWeight = FontWeight.Bold,
        )
        if (url.isNotBlank()) {
            AsyncImage(
                model = request,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Full-bleed widescreen cinema backdrop with smooth multi-stop vertical scrim.
 */
@Composable
fun CinemaBackdropImage(
    url: String,
    title: String,
    modifier: Modifier = Modifier,
    scrimColor: Color = MaterialTheme.colorScheme.background,
) {
    val (topColor, bottomColor) = remember(title) {
        PosterFallbackPalettes[abs(title.hashCode()) % PosterFallbackPalettes.size]
    }
    val context = LocalContext.current
    val request = remember(url) {
        ImageRequest.Builder(context)
            .data(url.ifBlank { null })
            .size(1280, 720)
            .crossfade(true)
            .build()
    }
    Box(
        modifier = modifier.background(Brush.linearGradient(listOf(topColor, bottomColor))),
    ) {
        if (url.isNotBlank()) {
            AsyncImage(
                model = request,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.25f),
                        0.45f to scrimColor.copy(alpha = 0.35f),
                        0.82f to scrimColor.copy(alpha = 0.88f),
                        1.0f to scrimColor,
                    ),
                ),
        )
    }
}

/**
 * Editorial 2:3 cinema poster rail card with subtle corner rating & status pill.
 */
@Composable
fun CinemaPosterCard(
    title: String,
    subtitle: String,
    posterUrl: String,
    serviceType: ServiceType,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    rating: Double = 0.0,
    badgeText: String? = null,
    badgeColor: Color = GlobeColors.Success,
    width: Dp = 128.dp,
) {
    Column(
        modifier = modifier
            .width(width)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f),
        ) {
            GlobePosterImage(
                url = posterUrl,
                title = title,
                serviceType = serviceType,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = 14.dp,
                targetWidthPx = 300,
                targetHeightPx = 450,
            )
            if (rating > 0.0) {
                RatingPill(
                    rating = rating,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                )
            }
            if (!badgeText.isNullOrBlank()) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp),
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.78f),
                    border = BorderStroke(0.75.dp, badgeColor.copy(alpha = 0.65f)),
                ) {
                    Text(
                        text = badgeText,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        maxLines = 1,
                    )
                }
            }
        }
        Column(modifier = Modifier.padding(horizontal = 2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun SpeedSparklineChart(
    samples: ImmutableList<SpeedSample>,
    modifier: Modifier = Modifier,
    downloadColor: Color = GlobeColors.CyanSecondary,
    uploadColor: Color = GlobeColors.EmeraldTertiary,
) {
    val maxVal = remember(samples) {
        samples.maxOfOrNull { maxOf(it.downloadBytesPerSec, it.uploadBytesPerSec) }
            ?.coerceAtLeast(1_000_000L) ?: 1_000_000L
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp)
            .semantics { contentDescription = "Live download and upload speed graph" },
    ) {
        val w = size.width
        val h = size.height
        val guideColor = Color.White.copy(alpha = 0.07f)
        drawLine(guideColor, Offset(0f, h * 0.25f), Offset(w, h * 0.25f), strokeWidth = 1f)
        drawLine(guideColor, Offset(0f, h * 0.65f), Offset(w, h * 0.65f), strokeWidth = 1f)
        if (samples.size < 2) return@Canvas

        val stepX = w / (samples.size - 1).coerceAtLeast(1)
        val dlLine = Path()
        val dlFill = Path()
        val ulLine = Path()

        samples.forEachIndexed { idx, sample ->
            val x = idx * stepX
            val dlY = h - (sample.downloadBytesPerSec.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f) * (h - 8f) - 4f
            val ulY = h - (sample.uploadBytesPerSec.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f) * (h - 8f) - 4f
            if (idx == 0) {
                dlLine.moveTo(x, dlY)
                dlFill.moveTo(x, h)
                dlFill.lineTo(x, dlY)
                ulLine.moveTo(x, ulY)
            } else {
                dlLine.lineTo(x, dlY)
                dlFill.lineTo(x, dlY)
                ulLine.lineTo(x, ulY)
            }
        }
        dlFill.lineTo(w, h)
        dlFill.close()

        drawPath(
            path = dlFill,
            brush = Brush.verticalGradient(listOf(downloadColor.copy(alpha = 0.28f), Color.Transparent)),
        )
        drawPath(dlLine, color = downloadColor, style = Stroke(width = 3.5f, cap = StrokeCap.Round))
        drawPath(ulLine, color = uploadColor.copy(alpha = 0.85f), style = Stroke(width = 2.2f, cap = StrokeCap.Round))
    }
}

@Composable
fun DiskUsageBar(
    label: String,
    freeFormatted: String,
    totalFormatted: String,
    usedFraction: Float,
    modifier: Modifier = Modifier,
) {
    val barColor = when {
        usedFraction >= 0.90f -> GlobeColors.Error
        usedFraction >= 0.78f -> GlobeColors.Warning
        else -> GlobeColors.Success
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "$freeFormatted free / $totalFormatted",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LinearProgressIndicator(
            progress = { usedFraction.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
    }
}

@Composable
fun GlobeLoadingState(
    message: String = "Loading from your stack…",
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(14.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun GlobeEmptyState(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Rounded.Inbox,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(48.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun GlobeErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Rounded.CloudOff,
            contentDescription = null,
            tint = GlobeColors.Error,
            modifier = Modifier.size(48.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text("Connection Issue", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRetry) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Retry")
        }
    }
}
