package tw.personal.cwaweather.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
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
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import tw.personal.cwaweather.MainActivity
import tw.personal.cwaweather.R
import tw.personal.cwaweather.data.BriefWeather
import tw.personal.cwaweather.data.WidgetStore
import tw.personal.cwaweather.ui.WeatherKind
import tw.personal.cwaweather.ui.briefRange
import tw.personal.cwaweather.ui.briefTemperature
import tw.personal.cwaweather.ui.isNight
import tw.personal.cwaweather.ui.weatherKind
import tw.personal.cwaweather.ui.widgetFooter

/**
 * A 2×2 widget with the current weather at the place the app last showed. It only draws what
 * [WidgetStore] holds; [WidgetUpdateWorker] and the app keep that up to date. Its colours follow
 * the system's light or dark setting, and the wallpaper's colours where Android offers them.
 */
class WeatherWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val weather = WidgetStore(context).read()
        provideContent {
            GlanceTheme { WidgetContent(weather) }
        }
    }
}

@Composable
private fun WidgetContent(weather: BriefWeather?) {
    val colors = GlanceTheme.colors
    Column(
        GlanceModifier
            .fillMaxSize()
            .background(colors.widgetBackground)
            .cornerRadius(16.dp)
            .padding(14.dp)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        if (weather == null) {
            Text(
                "打開 App 看一次天氣，這裡就會顯示那個地點",
                style = TextStyle(color = colors.onSurface, fontSize = 13.sp),
            )
            return@Column
        }
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                weather.place.town,
                modifier = GlanceModifier.defaultWeight(),
                style = TextStyle(color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            if ((weather.alerts ?: 0) > 0) {
                Image(
                    ImageProvider(R.drawable.widget_warning),
                    contentDescription = "有天氣特報",
                    modifier = GlanceModifier.size(18.dp),
                    colorFilter = ColorFilter.tint(colors.error),
                )
            }
        }
        Spacer(GlanceModifier.height(4.dp))
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                briefTemperature(weather),
                modifier = GlanceModifier.semantics {
                    contentDescription = weather.temperature?.let { "氣溫 ${"%.1f".format(it)} 度" } ?: "氣溫不明"
                },
                style = TextStyle(color = colors.onSurface, fontSize = 40.sp),
            )
            Spacer(GlanceModifier.defaultWeight())
            weatherIcon(weather)?.let { icon ->
                Image(
                    ImageProvider(icon),
                    contentDescription = weather.weather,
                    modifier = GlanceModifier.size(36.dp),
                    colorFilter = ColorFilter.tint(colors.primary),
                )
                Spacer(GlanceModifier.width(2.dp))
            }
        }
        weather.weather?.let {
            Text(it, style = TextStyle(color = colors.onSurface, fontSize = 13.sp), maxLines = 1)
        }
        briefRange(weather)?.let {
            Text(it, style = TextStyle(color = colors.onSurfaceVariant, fontSize = 12.sp), maxLines = 1)
        }
        Spacer(GlanceModifier.defaultWeight())
        Text(
            widgetFooter(weather),
            style = TextStyle(color = if ((weather.alerts ?: 0) > 0) colors.error else colors.onSurfaceVariant, fontSize = 11.sp),
            maxLines = 1,
        )
    }
}

private fun weatherIcon(weather: BriefWeather): Int? {
    val night = weather.observedAt?.let(::isNight) ?: false
    return when (weatherKind(weather.weather)) {
        WeatherKind.Clear -> if (night) R.drawable.widget_moon else R.drawable.widget_sun
        WeatherKind.PartlyCloudy -> if (night) R.drawable.widget_cloud else R.drawable.widget_partly_cloudy
        WeatherKind.Cloudy -> R.drawable.widget_cloud
        WeatherKind.Rain -> R.drawable.widget_rain
        null -> null
    }
}
