package tw.personal.cwaweather.widget

import java.io.IOException
import java.time.OffsetDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tw.personal.cwaweather.data.BriefWeather
import tw.personal.cwaweather.data.BriefWeatherSource
import tw.personal.cwaweather.data.FakeSharedPreferences
import tw.personal.cwaweather.data.Place
import tw.personal.cwaweather.data.PlaceStore
import tw.personal.cwaweather.data.WidgetStore
import tw.personal.cwaweather.ui.briefFooter
import tw.personal.cwaweather.ui.briefRange
import tw.personal.cwaweather.ui.briefTemperature

class WidgetTest {
    private val taipei = Place("臺北市", "中正區")
    private val weather = BriefWeather(
        place = taipei,
        temperature = 23.4,
        weather = "多雲",
        high = 25.2,
        low = 18.6,
        alerts = 2,
        observedAt = OffsetDateTime.parse("2026-12-07T06:20:00Z"),
    )

    @Test
    fun textsRoundAndShowTaiwanTime() {
        assertEquals("23°", briefTemperature(weather))
        assertEquals("最高 25°・最低 19°", briefRange(weather))
        assertEquals("特報 2 則・14:20 觀測", briefFooter(weather))
    }

    @Test
    fun textsLeaveOutWhatIsMissing() {
        val bare = weather.copy(temperature = null, high = null, low = null, alerts = 0, observedAt = null)
        assertEquals("—", briefTemperature(bare))
        assertNull(briefRange(bare))
        assertEquals("", briefFooter(bare))
        assertEquals("最高 —・最低 19°", briefRange(weather.copy(high = null)))
    }

    private val places = PlaceStore(FakeSharedPreferences())
    private val store = WidgetStore(FakeSharedPreferences())

    @Test
    fun refreshSavesTheLastShownPlace() = runBlocking {
        places.lastShown = taipei
        refreshWidgetData(BriefWeatherSource { place, _ -> weather.copy(place = place) }, places, store)
        assertEquals(weather, store.read())
    }

    @Test
    fun refreshWithoutAShownPlaceAsksForNothing() = runBlocking {
        refreshWidgetData(BriefWeatherSource { _, _ -> error("must not be asked") }, places, store)
        assertNull(store.read())
    }

    @Test
    fun aFailedRefreshKeepsWhatWasSaved() = runBlocking {
        places.lastShown = taipei
        store.save(weather)
        refreshWidgetData(BriefWeatherSource { _, _ -> throw IOException("down") }, places, store)
        assertEquals(weather, store.read())
    }
}
