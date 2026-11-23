package com.wallora.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.wallora.app.MainActivity
import com.wallora.app.R
import com.wallora.app.data.WallpaperCatalog

/**
 * Home-screen widget showing a bundled wallpaper. "Shuffle" picks another one.
 *
 * The pick is kept in the widget's Glance state: [provideGlance] runs only when the session starts, so a pick made there
 * never changed on later updates and Shuffle did nothing.
 */
class WallpaperWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val intent = Intent(context, MainActivity::class.java)
        provideContent {
            val pickedId = androidx.glance.currentState(PICK)
            val wallpaper = WallpaperCatalog.wallpaper(pickedId ?: "") ?: WallpaperCatalog.wallpapers.firstOrNull()
            WidgetContent(wallpaper?.resId, intent)
        }
    }

    @Composable
    private fun WidgetContent(resId: Int?, intent: Intent) {
        val context = LocalContext.current
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ColorProvider(Color(0xFF101014)))
                .clickable(actionStartActivity(intent)),
            contentAlignment = Alignment.BottomStart,
        ) {
            if (resId != null) {
                Image(
                    provider = ImageProvider(resId),
                    contentDescription = context.getString(R.string.wallpaper_label),
                    modifier = GlanceModifier.fillMaxSize(),
                    contentScale = androidx.glance.layout.ContentScale.Crop,
                )
            }
            Text(
                text = "Wallora",
                style = TextStyle(
                    color = ColorProvider(Color.White),
                    fontWeight = FontWeight.Bold,
                ),
                modifier = GlanceModifier.padding(10.dp),
            )
            // Bottom-right, so it no longer sits on top of the "Wallora" label.
            Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
                Text(
                    text = context.getString(R.string.create_shuffle),
                    style = TextStyle(
                        color = ColorProvider(Color.White),
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = GlanceModifier
                        .padding(10.dp)
                        .clickable(actionRunCallback<ShuffleWallpaperAction>()),
                )
            }
        }
    }

    companion object {
        val PICK = androidx.datastore.preferences.core.stringPreferencesKey("picked_wallpaper")
    }
}

/** Tapping Shuffle picks a different random wallpaper and redraws the widget. */
class ShuffleWallpaperAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        androidx.glance.appwidget.state.updateAppWidgetState(context, glanceId) { prefs ->
            val current = prefs[WallpaperWidget.PICK]
            val choices = WallpaperCatalog.wallpapers.filter { it.id != current }
            choices.randomOrNull()?.let { prefs[WallpaperWidget.PICK] = it.id }
        }
        WallpaperWidget().update(context, glanceId)
    }
}

class WallpaperWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WallpaperWidget()
}
