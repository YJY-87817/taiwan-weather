package tw.personal.cwaweather.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.time.OffsetDateTime

/** What the home screen widget shows: the current weather at the place the app last showed. */
data class WidgetWeather(
    val place: Place,
    val temperature: Double?,
    val weather: String?,
    val high: Double?,
    val low: Double?,
    /** Alerts in force in the county, or null when they could not be read. */
    val alerts: Int?,
    val observedAt: OffsetDateTime?,
)

/** The widget's data from a screen the app has just loaded, or null when it has no current weather to show. */
fun widgetWeatherFrom(snapshot: WeatherSnapshot): WidgetWeather? {
    val station = snapshot.current?.station ?: return null
    return WidgetWeather(
        place = snapshot.place,
        temperature = station.temperature,
        weather = station.weather,
        high = station.dailyHigh,
        low = station.dailyLow,
        alerts = snapshot.alerts?.size,
        observedAt = station.observedAt,
    )
}

/** Keeps the widget's data, which the widget reads whenever it is drawn. */
class WidgetStore(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences("widget", Context.MODE_PRIVATE))

    fun read(): WidgetWeather? {
        val county = prefs.getString(KEY_COUNTY, null) ?: return null
        val town = prefs.getString(KEY_TOWN, null) ?: return null
        fun double(key: String) = prefs.getString(key, null)?.toDoubleOrNull()
        return WidgetWeather(
            place = Place(county, town),
            temperature = double(KEY_TEMPERATURE),
            weather = prefs.getString(KEY_WEATHER, null),
            high = double(KEY_HIGH),
            low = double(KEY_LOW),
            alerts = prefs.getInt(KEY_ALERTS, -1).takeIf { it >= 0 },
            observedAt = prefs.getString(KEY_OBSERVED_AT, null)?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() },
        )
    }

    fun save(weather: WidgetWeather) = prefs.edit {
        putString(KEY_COUNTY, weather.place.county)
        putString(KEY_TOWN, weather.place.town)
        putString(KEY_TEMPERATURE, weather.temperature?.toString())
        putString(KEY_WEATHER, weather.weather)
        putString(KEY_HIGH, weather.high?.toString())
        putString(KEY_LOW, weather.low?.toString())
        putInt(KEY_ALERTS, weather.alerts ?: -1)
        putString(KEY_OBSERVED_AT, weather.observedAt?.toString())
    }

    private companion object {
        const val KEY_COUNTY = "county"
        const val KEY_TOWN = "town"
        const val KEY_TEMPERATURE = "temperature"
        const val KEY_WEATHER = "weather"
        const val KEY_HIGH = "high"
        const val KEY_LOW = "low"
        const val KEY_ALERTS = "alerts"
        const val KEY_OBSERVED_AT = "observed_at"
    }
}
