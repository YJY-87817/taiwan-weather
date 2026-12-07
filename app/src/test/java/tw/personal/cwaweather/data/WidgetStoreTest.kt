package tw.personal.cwaweather.data

import java.time.OffsetDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetStoreTest {
    private val prefs = FakeSharedPreferences()
    private val weather = WidgetWeather(
        place = Place("臺北市", "中正區"),
        temperature = 23.4,
        weather = "多雲",
        high = 25.0,
        low = null,
        alerts = 0,
        observedAt = OffsetDateTime.parse("2026-12-07T14:20:00+08:00"),
    )

    @Test
    fun nothingSavedReadsAsNull() {
        assertNull(WidgetStore(prefs).read())
    }

    @Test
    fun savedWeatherSurvivesANewStore() {
        WidgetStore(prefs).save(weather)
        assertEquals(weather, WidgetStore(prefs).read())
    }

    @Test
    fun unknownAlertsStayUnknown() {
        WidgetStore(prefs).save(weather.copy(alerts = null, temperature = null))
        val read = WidgetStore(prefs).read()
        assertNull(read?.alerts)
        assertNull(read?.temperature)
    }

    @Test
    fun aScreenWithoutCurrentWeatherIsNotForTheWidget() {
        val snapshot = WeatherSnapshot(Place("臺北市", "中正區"), null, emptyList(), emptyList(), null, null)
        assertNull(widgetWeatherFrom(snapshot))
    }
}
