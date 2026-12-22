package tw.personal.cwaweather.data

import java.io.IOException
import java.time.OffsetDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundCheckTest {
    private val taipei = Place("臺北市", "中正區")
    private val settings = NotificationSettings(FakeSharedPreferences())
    private val places = PlaceStore(FakeSharedPreferences()).apply { lastShown = taipei }

    private class FakeWarnings : WarningSource {
        var alerts: () -> List<WeatherAlert> = { emptyList() }
        var quakes: () -> List<Earthquake> = { emptyList() }
        override suspend fun alerts(county: String) = alerts()
        override suspend fun earthquakes(county: String) = quakes()
    }

    private val source = FakeWarnings()
    private var now = time("2026-12-07T15:00:00+08:00")
    private fun check() = runBlocking { BackgroundCheck(source, settings, places) { now.toInstant().toEpochMilli() }.run() }

    private fun time(text: String) = OffsetDateTime.parse(text)

    private fun alert(end: String = "2026-12-07T20:00:00+08:00", detail: String = "大雨") = WeatherAlert(
        title = "大雨特報",
        start = time("2026-12-07T08:00:00+08:00"),
        end = time(end),
        detail = detail,
    )

    private fun quake(at: String, intensity: String, county: String = "臺北市") = Earthquake(
        time = time(at),
        area = "臺灣東部海域",
        epicenter = "",
        magnitude = 5.1,
        depthKm = 20.0,
        intensities = listOf(CountyIntensity(county, intensity)),
        reportUrl = null,
    )

    @Test
    fun nothingIsCheckedWhileEverythingIsOff() {
        source.alerts = { error("must not be asked") }
        source.quakes = { error("must not be asked") }
        assertEquals(emptyList<Notice>(), check())
    }

    @Test
    fun nothingIsCheckedBeforeAnyPlaceWasShown() {
        settings.alertsEnabled = true
        places.lastShown = null
        source.alerts = { listOf(alert()) }
        assertEquals(emptyList<Notice>(), check())
    }

    @Test
    fun anAlertIsNotifiedOnce() {
        settings.alertsEnabled = true
        source.alerts = { listOf(alert()) }

        val first = check().single()
        assertEquals("臺北市大雨特報", first.title)
        assertEquals("有效至 12/7 20:00", first.text)
        assertEquals(NoticeChannel.Alerts, first.channel)
        assertEquals(emptyList<Notice>(), check())
    }

    @Test
    fun anExtendedOrRewordedAlertIsNotifiedAgainInPlaceOfTheFirst() {
        settings.alertsEnabled = true
        source.alerts = { listOf(alert()) }
        val first = check().single()

        source.alerts = { listOf(alert(end = "2026-12-08T08:00:00+08:00")) }
        val extended = check().single()
        assertEquals("臺北市大雨特報（更新）", extended.title)
        assertEquals("有效至 12/8 08:00", extended.text)
        // The same key, so the new notification replaces the old one instead of piling up.
        assertEquals(first.key, extended.key)

        source.alerts = { listOf(alert(end = "2026-12-08T08:00:00+08:00", detail = "豪雨")) }
        assertEquals("臺北市大雨特報（更新）", check().single().title)
    }

    @Test
    fun anAlertIssuedAgainAfterItEndedIsNew() {
        settings.alertsEnabled = true
        source.alerts = { listOf(alert()) }
        check()
        source.alerts = { emptyList() }
        check()
        source.alerts = { listOf(alert()) }
        assertEquals("臺北市大雨特報", check().single().title)
    }

    @Test
    fun alertsThatCannotBeReadAreTriedAgainNextTime() {
        settings.alertsEnabled = true
        source.alerts = { throw IOException("down") }
        assertEquals(emptyList<Notice>(), check())
        source.alerts = { listOf(alert()) }
        assertEquals(1, check().size)
    }

    @Test
    fun earthquakesBeforeTheNotificationWasTurnedOnAreNotNotified() {
        settings.setQuakeThreshold("3級", time("2026-12-07T12:00:00+08:00").toInstant().toEpochMilli())
        source.quakes = {
            listOf(quake("2026-12-07T13:00:00+08:00", "4級"), quake("2026-12-07T11:00:00+08:00", "4級"))
        }

        val notice = check().single()
        assertEquals("地震：臺北市 震度 4級", notice.title)
        assertEquals("12/7 13:00・臺灣東部海域・規模 5.1", notice.text)
        assertEquals(NoticeChannel.Earthquakes, notice.channel)
        assertEquals(emptyList<Notice>(), check())
    }

    @Test
    fun earthquakesBelowTheThresholdAreNotNotified() {
        settings.setQuakeThreshold("4級", 0)
        source.quakes = {
            listOf(quake("2026-12-07T13:00:00+08:00", "3級"), quake("2026-12-07T14:00:00+08:00", "5弱"))
        }
        assertEquals(listOf("地震：臺北市 震度 5弱"), check().map { it.title })
    }

    @Test
    fun changingTheThresholdKeepsTheStartingPoint() {
        settings.setQuakeThreshold("4級", 5_000)
        settings.setQuakeThreshold("3級", 9_000)
        assertEquals(5_000, settings.quakesSinceMillis)

        settings.setQuakeThreshold(null, 10_000)
        settings.setQuakeThreshold("3級", 20_000)
        assertEquals(20_000, settings.quakesSinceMillis)
        assertTrue(settings.anyEnabled)
    }

    @Test
    fun aReportThatComesOutAfterALaterEarthquakesIsStillNotified() {
        settings.setQuakeThreshold("3級", 0)
        val later = quake("2026-12-07T14:03:00+08:00", "3級")
        val earlier = quake("2026-12-07T14:00:00+08:00", "4級")
        source.quakes = { listOf(later) }
        assertEquals(1, check().size)

        source.quakes = { listOf(later, earlier) }
        assertEquals(listOf("地震：臺北市 震度 4級"), check().map { it.title })
        assertEquals(emptyList<Notice>(), check())
    }

    @Test
    fun oldEarthquakesInANewlyShownCountyAreNotNotified() {
        settings.setQuakeThreshold("3級", time("2026-12-01T00:00:00+08:00").toInstant().toEpochMilli())
        source.quakes = {
            listOf(quake("2026-12-07T13:00:00+08:00", "4級", "宜蘭縣"), quake("2026-12-02T12:32:00+08:00", "4級", "宜蘭縣"))
        }
        assertEquals(emptyList<Notice>(), check())

        places.lastShown = Place("宜蘭縣", "南澳鄉")
        assertEquals(listOf("12/7 13:00・臺灣東部海域・規模 5.1"), check().map { it.text })
    }

    @Test
    fun onlyRecentEarthquakesAreRemembered() {
        settings.setQuakeThreshold("3級", 0)
        source.quakes = { listOf(quake("2026-12-07T13:00:00+08:00", "4級")) }
        check()
        assertEquals(1, settings.notifiedQuakes.size)

        now = time("2026-12-08T13:30:00+08:00")
        assertEquals(emptyList<Notice>(), check())
        assertEquals(emptySet<String>(), settings.notifiedQuakes)
    }

    @Test
    fun goingBackToACountyDoesNotRepeatItsAlert() {
        settings.alertsEnabled = true
        source.alerts = { listOf(alert()) }
        check()
        places.lastShown = Place("宜蘭縣", "南澳鄉")
        assertEquals("宜蘭縣大雨特報", check().single().title)

        places.lastShown = taipei
        assertEquals(emptyList<Notice>(), check())
    }

    @Test
    fun anotherCountysAlertIsForgottenOnceItEnds() {
        settings.alertsEnabled = true
        source.alerts = { listOf(alert()) }
        check()
        places.lastShown = Place("宜蘭縣", "南澳鄉")
        source.alerts = { emptyList() }
        check()
        assertEquals(1, settings.notifiedAlerts.size)

        now = time("2026-12-07T20:00:00+08:00")
        check()
        assertEquals(emptySet<String>(), settings.notifiedAlerts)
    }
}
