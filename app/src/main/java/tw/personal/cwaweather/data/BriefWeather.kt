package tw.personal.cwaweather.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.time.OffsetDateTime

/** A place's current weather in brief, for the home screen widget and the favorites overview. */
data class BriefWeather(
    val place: Place,
    val temperature: Double?,
    val weather: String?,
    val high: Double?,
    val low: Double?,
    /** Alerts in force in the county, or null when they could not be read. */
    val alerts: Int?,
    val observedAt: OffsetDateTime?,
    /**
     * Epoch millis of the oldest saved copy used when CWA could not be reached, or null when live.
     * [WidgetStore] does not keep it: the widget dates every reading instead.
     */
    val offlineSince: Long? = null,
)

/** The brief weather in a screen the app has just loaded, or null when it has no current weather to show. */
fun briefWeatherFrom(snapshot: WeatherSnapshot): BriefWeather? {
    val station = snapshot.current?.station ?: return null
    return BriefWeather(
        place = snapshot.place,
        temperature = station.temperature,
        weather = station.weather,
        high = station.dailyHigh,
        low = station.dailyLow,
        alerts = snapshot.alerts?.size,
        observedAt = station.observedAt,
        offlineSince = snapshot.offlineSince,
    )
}

/** Keeps the widget's data, which the widget reads whenever it is drawn. */
class WidgetStore(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences("widget", Context.MODE_PRIVATE))

    fun read(): BriefWeather? {
        val county = prefs.getString(KEY_COUNTY, null) ?: return null
        val town = prefs.getString(KEY_TOWN, null) ?: return null
        fun double(key: String) = prefs.getString(key, null)?.toDoubleOrNull()
        return BriefWeather(
            place = Place(county, town),
            temperature = double(KEY_TEMPERATURE),
            weather = prefs.getString(KEY_WEATHER, null),
            high = double(KEY_HIGH),
            low = double(KEY_LOW),
            alerts = prefs.getInt(KEY_ALERTS, -1).takeIf { it >= 0 },
            observedAt = prefs.getString(KEY_OBSERVED_AT, null)?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() },
        )
    }

    fun save(weather: BriefWeather) = prefs.edit {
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
