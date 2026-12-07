package tw.personal.cwaweather.widget

import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import tw.personal.cwaweather.data.WidgetWeather
import tw.personal.cwaweather.data.inTaiwan

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

/** 「23°」, or 「—」 when the station gave no temperature. */
internal fun widgetTemperature(weather: WidgetWeather): String =
    weather.temperature?.let { "${it.roundToInt()}°" } ?: "—"

/** 「最高 25°・最低 18°」, or null when the station gave neither. */
internal fun widgetRange(weather: WidgetWeather): String? {
    if (weather.high == null && weather.low == null) return null
    fun degrees(value: Double?) = value?.let { "${it.roundToInt()}°" } ?: "—"
    return "最高 ${degrees(weather.high)}・最低 ${degrees(weather.low)}"
}

/**
 * The bottom line: how many alerts are in force, and when the reading was taken, so an old
 * reading is not taken for a new one when the widget could not be refreshed.
 */
internal fun widgetFooter(weather: WidgetWeather): String = listOfNotNull(
    weather.alerts?.takeIf { it > 0 }?.let { "特報 $it 則" },
    weather.observedAt?.let { "${it.inTaiwan().format(timeFormat)} 觀測" },
).joinToString("・")
