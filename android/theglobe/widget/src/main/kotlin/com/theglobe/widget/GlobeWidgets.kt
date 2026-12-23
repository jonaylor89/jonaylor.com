package com.theglobe.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.theglobe.core.database.GlobeDatabase
import com.theglobe.core.domain.GlobeFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val WidgetBg = Color(0xFF090B10)
private val WidgetAccent = Color(0xFFE5B85C)
private val WidgetCyan = Color(0xFF35C5F4)
private val WidgetText = Color(0xFFF3F4F6)
private val WidgetMuted = Color(0xFF94A3B8)

class GlobeQueueWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val items = withContext(Dispatchers.IO) {
            runCatching { GlobeDatabase.create(context).queueDao().getAllSnapshot() }.getOrDefault(emptyList())
        }
        val dlSpeed = items.sumOf { it.downloadSpeedBytesPerSec }
        provideContent {
            WidgetSurface(title = "The Globe · Queue", badge = "${items.size} active") {
                Text(
                    text = "↓ ${GlobeFormatters.formatSpeed(dlSpeed)}",
                    style = TextStyle(color = ColorProvider(WidgetCyan), fontSize = 16.sp, fontWeight = FontWeight.Bold),
                )
                Spacer(GlanceModifier.height(6.dp))
                if (items.isEmpty()) {
                    Text("Queue is idle", style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 12.sp))
                } else {
                    items.take(3).forEach { q ->
                        Text(
                            text = "${(q.progress * 100).toInt()}% · ${q.title}",
                            maxLines = 1,
                            style = TextStyle(color = ColorProvider(WidgetText), fontSize = 12.sp),
                        )
                    }
                }
            }
        }
    }
}

class GlobeNowPlayingWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val sessions = withContext(Dispatchers.IO) {
            runCatching { GlobeDatabase.create(context).dashboardDao().getMediaSessionsSnapshot() }.getOrDefault(emptyList())
        }
        provideContent {
            WidgetSurface(title = "The Globe · Now Playing", badge = "${sessions.size} live") {
                if (sessions.isEmpty()) {
                    Text("No active streams", style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 12.sp))
                } else {
                    sessions.take(3).forEach { s ->
                        Text(
                            text = "${s.userName} · ${s.title}",
                            maxLines = 1,
                            style = TextStyle(color = ColorProvider(WidgetText), fontSize = 12.sp),
                        )
                    }
                }
            }
        }
    }
}

class GlobeSpeedsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val items = withContext(Dispatchers.IO) {
            runCatching { GlobeDatabase.create(context).queueDao().getAllSnapshot() }.getOrDefault(emptyList())
        }
        val dl = items.sumOf { it.downloadSpeedBytesPerSec }
        val ul = items.sumOf { it.uploadSpeedBytesPerSec }
        provideContent {
            WidgetSurface(title = "The Globe · Speeds", badge = "LIVE") {
                Text(
                    text = "↓ ${GlobeFormatters.formatSpeed(dl)}",
                    style = TextStyle(color = ColorProvider(WidgetCyan), fontSize = 18.sp, fontWeight = FontWeight.Bold),
                )
                Text(
                    text = "↑ ${GlobeFormatters.formatSpeed(ul)}",
                    style = TextStyle(color = ColorProvider(Color(0xFF34D399)), fontSize = 14.sp, fontWeight = FontWeight.Medium),
                )
            }
        }
    }
}

@Composable
private fun WidgetSurface(
    title: String,
    badge: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(WidgetBg)
            .padding(12.dp),
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = TextStyle(color = ColorProvider(WidgetAccent), fontSize = 13.sp, fontWeight = FontWeight.Bold),
            )
            Spacer(GlanceModifier.defaultWeight())
            Text(
                text = badge,
                style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 11.sp),
            )
        }
        Spacer(GlanceModifier.height(6.dp))
        content()
    }
}

class GlobeQueueWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlobeQueueWidget()
}

class GlobeNowPlayingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlobeNowPlayingWidget()
}

class GlobeSpeedsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlobeSpeedsWidget()
}
