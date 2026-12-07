package tw.personal.cwaweather.ui

import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tw.personal.cwaweather.data.Coordinates
import tw.personal.cwaweather.data.CountyIntensity
import tw.personal.cwaweather.data.CyclonePoint
import tw.personal.cwaweather.data.Earthquake
import tw.personal.cwaweather.data.Place
import tw.personal.cwaweather.data.RainAmount
import tw.personal.cwaweather.data.Station
import tw.personal.cwaweather.data.SunTimes
import tw.personal.cwaweather.data.TropicalCyclone

class DisplayTest {
    private fun station(precipitation: Double? = null, trace: Boolean = false) = Station(
        id = "S", name = "S", county = "臺北市", town = "中正區", latitude = 25.0, longitude = 121.5,
        observedAt = null, temperature = 20.0, humidity = null, weather = null, windSpeed = null,
        windDirection = null, pressure = null, uvIndex = null, precipitation = precipitation,
        dailyHigh = null, dailyLow = null, precipitationTrace = trace,
    )

    @Test
    fun favoriteWithAUniqueTownShowsOnlyTheTown() {
        val favorites = listOf(Place("臺北市", "中正區"), Place("高雄市", "左營區"))
        assertEquals("中正區", favoriteLabel(favorites[0], favorites))
    }

    @Test
    fun favoritesSharingATownNameShowTheirCounty() {
        val favorites = listOf(Place("臺南市", "東區"), Place("新竹市", "東區"), Place("高雄市", "左營區"))
        assertEquals("臺南市東區", favoriteLabel(favorites[0], favorites))
        assertEquals("新竹市東區", favoriteLabel(favorites[1], favorites))
        assertEquals("左營區", favoriteLabel(favorites[2], favorites))
    }

    @Test
    fun windDirectionIsNamedByCompassPoint() {
        assertEquals("北", windDirectionText(3.0, 360.0))
        assertEquals("北", windDirectionText(3.0, 10.0))
        assertEquals("東", windDirectionText(3.0, 90.0))
        assertEquals("西北", windDirectionText(null, 315.0))
        assertEquals("—", windDirectionText(3.0, null))
    }

    @Test
    fun noWindIsCalmWhateverTheDirectionValue() {
        assertEquals("靜風", windDirectionText(0.0, 0.0))
        assertEquals("靜風", windDirectionText(0.0, 180.0))
        assertEquals("靜風", windDirectionText(0.0, null))
    }

    @Test
    fun directionCode990MeansTheWindKeepsChanging() {
        assertEquals("風向不定", windDirectionText(0.6, 990.0))
        // No wind still wins, whatever the direction value.
        assertEquals("靜風", windDirectionText(0.0, 990.0))
    }

    @Test
    fun directionOutsideACircleIsUnknown() {
        assertEquals("—", windDirectionText(3.0, 400.0))
    }

    @Test
    fun rainIsAnAmountATraceOrUnknown() {
        assertEquals("1.5 mm", rainText(station(precipitation = 1.5)))
        assertEquals("0.0 mm", rainText(station(precipitation = 0.0)))
        assertEquals("微量", rainText(station(trace = true)))
        assertEquals("—", rainText(station()))
    }

    private fun time(text: String) = OffsetDateTime.parse(text)

    @Test
    fun forecastStripMarksEachTaiwanMidnight() {
        val times = listOf(
            time("2026-11-05T22:00+08:00"),
            time("2026-11-05T23:00+08:00"),
            time("2026-11-06T00:00+08:00"),
            time("2026-11-06T21:00+08:00"),
            time("2026-11-07T00:00+08:00"),
        )
        assertEquals(listOf(2, 4), dayBreaks(times))
    }

    @Test
    fun forecastStripDaysFollowTaiwanTimeWhateverOffsetTheTimesCarry() {
        // 15:00 UTC is 23:00 in Taiwan and 16:00 UTC is midnight, though both fall on one UTC day.
        assertEquals(listOf(1), dayBreaks(listOf(time("2026-11-05T15:00Z"), time("2026-11-05T16:00Z"))))
    }

    @Test
    fun nightFollowsTaiwanTime() {
        assertTrue(isNight(time("2026-11-05T12:00Z"))) // 20:00 in Taiwan
        assertFalse(isNight(time("2026-11-05T01:00Z"))) // 09:00 in Taiwan
    }

    @Test
    fun weatherTextPicksAPicture() {
        assertEquals(WeatherKind.Clear, weatherKind("晴"))
        assertEquals(WeatherKind.PartlyCloudy, weatherKind("晴時多雲"))
        assertEquals(WeatherKind.PartlyCloudy, weatherKind("多雲時晴"))
        assertEquals(WeatherKind.Cloudy, weatherKind("多雲"))
        assertEquals(WeatherKind.Cloudy, weatherKind("陰"))
        assertEquals(WeatherKind.Rain, weatherKind("陰短暫雨"))
        assertEquals(WeatherKind.Rain, weatherKind("多雲午後短暫雷陣雨"))
        assertNull(weatherKind(null))
        assertNull(weatherKind(" "))
    }

    @Test
    fun uvIndexIsNamedByCwaLevel() {
        assertEquals("低量級", uvLevel(2.0))
        assertEquals("中量級", uvLevel(3.0))
        assertEquals("高量級", uvLevel(6.0))
        assertEquals("過量級", uvLevel(8.0))
        assertEquals("危險級", uvLevel(11.0))
    }

    @Test
    fun windArrowPointsWhereTheWindGoes() {
        assertEquals(225f, windArrowBearing(3.0, 45.0)!!, 0f) // from the northeast, towards the southwest
        assertEquals(180f, windArrowBearing(3.0, 360.0)!!, 0f)
        assertNull(windArrowBearing(0.0, 45.0))
        assertNull(windArrowBearing(3.0, 990.0))
        assertNull(windArrowBearing(null, 45.0))
    }

    @Test
    fun daysAreNamedFromToday() {
        val today = LocalDate.of(2026, 12, 1) // a Tuesday
        assertEquals("今天", dayName(today, today))
        assertEquals("明天", dayName(today.plusDays(1), today))
        assertEquals("週四", dayName(today.plusDays(2), today))
        assertEquals("週日", dayName(today.plusDays(5), today))
    }

    @Test
    fun sunTextLeavesOutAMissingTime() {
        assertEquals("日出 06:26・日落 17:04", sunText(SunTimes(LocalTime.of(6, 26), LocalTime.of(17, 4))))
        assertEquals("日落 17:04", sunText(SunTimes(null, LocalTime.of(17, 4))))
    }

    private fun quake(magnitude: Double?, depth: Double?) = Earthquake(
        time = OffsetDateTime.parse("2026-12-02T12:32:19+08:00"),
        area = "臺灣東部海域",
        epicenter = "",
        magnitude = magnitude,
        depthKm = depth,
        intensities = listOf(CountyIntensity("宜蘭縣", "4級"), CountyIntensity("花蓮縣", "3級")),
        reportUrl = null,
    )

    @Test
    fun earthquakeTextsLeaveOutWhatIsMissing() {
        assertEquals("規模 4.5・深度 15.9 公里", earthquakeSizeText(quake(4.5, 15.9)))
        assertEquals("規模 4.5", earthquakeSizeText(quake(4.5, null)))
        assertEquals("宜蘭縣 4級、花蓮縣 3級", intensitiesText(quake(4.5, 15.9)))
    }

    @Test
    fun rainAmountShowsTraceAndMissingReadings() {
        assertEquals("1.5 mm", rainAmountText(RainAmount(1.5)))
        assertEquals("微量", rainAmountText(RainAmount(null, trace = true)))
        assertEquals("—", rainAmountText(RainAmount(null)))
    }

    @Test
    fun cycloneStrengthFollowsCwaWindClasses() {
        assertEquals("熱帶性低氣壓", cycloneStrength(17.1))
        assertEquals("輕度颱風", cycloneStrength(17.2))
        assertEquals("中度颱風", cycloneStrength(32.7))
        assertEquals("強烈颱風", cycloneStrength(51.0))
        assertNull(cycloneStrength(null))
    }

    @Test
    fun cycloneNameUsesTheChineseNameOrTheDepressionNumber() {
        val point = CyclonePoint(
            OffsetDateTime.parse("2026-11-11T14:00:00+08:00"), Coordinates(28.9, 149.9),
            null, null, null, null, null, null, null,
        )
        val named = TropicalCyclone("查帕卡", "CEMPAKA", "35", point, null, emptyList())
        assertEquals("查帕卡（CEMPAKA）", cycloneName(named))
        assertEquals("熱帶性低氣壓 TD36", cycloneName(named.copy(name = null, internationalName = null, depressionNumber = "36")))
    }

    @Test
    fun compassAndPositionReadInChinese() {
        assertEquals("東北東", compassName("ENE"))
        assertEquals("北北西", compassName("nnw"))
        assertEquals("XYZ", compassName("XYZ"))
        assertEquals("北緯 28.9°、東經 149.9°", positionText(Coordinates(28.9, 149.9)))
    }
}
