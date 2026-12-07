package tw.personal.cwaweather.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fixtures are real CWA responses captured with the same queries the app sends. */
class CwaParsersTest {
    private fun fixture(name: String): JsonObject {
        val text = checkNotNull(javaClass.classLoader?.getResource(name)).readText()
        return Json.parseToJsonElement(text).jsonObject
    }

    private val capturedAt = OffsetDateTime.parse("2026-11-05T13:30:00+08:00")

    @Test
    fun stationsReadCoordinatesAndObservations() {
        val stations = parseStations(fixture("stations.json"))
        assertEquals(3, stations.size)
        val station = stations.first()
        assertTrue(station.name.isNotBlank())
        assertTrue(station.county.isNotBlank())
        assertTrue(station.latitude in 21.0..27.0)
        assertTrue(station.longitude in 117.0..123.0)
        assertNotNull(station.observedAt)
        assertNotNull(station.temperature)
        assertEquals(26.7, station.altitude!!, 0.01)
    }

    @Test
    fun traceRainIsReadAsATraceNotAnAmount() {
        fun stations(rain: String) = Json.parseToJsonElement(
            """{"records":{"Station":[{"StationId":"S","StationName":"測站","GeoInfo":{"Coordinates":[
               {"CoordinateName":"WGS84","StationLatitude":"25.0","StationLongitude":"121.5"}]},
               "WeatherElement":{"AirTemperature":"24.5","Now":{"Precipitation":"$rain"}}}]}}""",
        ).jsonObject

        val trace = parseStations(stations("T")).single()
        assertTrue(trace.precipitationTrace)
        assertNull(trace.precipitation)

        val measured = parseStations(stations("1.5")).single()
        assertEquals(false, measured.precipitationTrace)
        assertEquals(1.5, measured.precipitation!!, 0.0)
    }

    @Test
    fun townPositionComesFromTheForecast() {
        val position = parseTownCoordinates(fixture("hourly.json"), "中正區")
        assertEquals(25.046058, position!!.latitude, 1e-6)
        assertEquals(121.516565, position.longitude, 1e-6)
        assertNull(parseTownCoordinates(fixture("hourly.json"), "不存在區"))
    }

    @Test
    fun hourlyMergesTemperatureWeatherAndRain() {
        val hourly = parseHourly(fixture("hourly.json"), "中正區", capturedAt)
        assertTrue(hourly.size > 20)
        assertTrue(hourly.all { it.temperature in -20.0..50.0 })
        assertTrue(hourly.count { it.weather != null } > 20)
        assertTrue(hourly.count { it.rainChance != null } > 5)
        assertEquals(hourly.sortedBy { it.time }, hourly)
    }

    @Test
    fun dailyGroupsPeriodsByDate() {
        val daily = parseDaily(fixture("daily.json"), "中正區", capturedAt)
        assertTrue(daily.size in 6..8)
        assertEquals(capturedAt.toLocalDate(), daily.first().date)
        assertEquals(daily.map { it.date }.distinct(), daily.map { it.date })
        assertTrue(daily.all { it.weather != null })
        daily.forEach { day ->
            val high = day.high
            val low = day.low
            if (high != null && low != null) assertTrue(high >= low)
        }
        assertTrue(daily.count { it.high != null && it.low != null } >= 6)
    }

    @Test
    fun dailyTodayFollowsTaiwanCalendarWhateverThePhoneTimeZone() {
        // 2026-11-05 23:30 in Taiwan is already 11-06 on a phone set to UTC+9.
        val tokyoPhone = OffsetDateTime.parse("2026-11-06T00:30:00+09:00")
        val daily = parseDaily(fixture("daily.json"), "中正區", tokyoPhone)
        assertEquals(LocalDate.of(2026, 11, 5), daily.first().date)
    }

    @Test
    fun alertsJoinCountyListWithFullText() {
        val alerts = parseAlerts(fixture("alerts_by_county.json"), fixture("alerts_detail.json"), "新北市", capturedAt)
        val alert = alerts.single()
        assertEquals("陸上強風特報", alert.title)
        assertEquals(OffsetDateTime.parse("2026-11-05T23:00:00+08:00"), alert.start)
        assertEquals(OffsetDateTime.parse("2026-11-06T23:00:00+08:00"), alert.end)
        assertTrue(alert.detail.orEmpty().startsWith("一、概述"))
    }

    @Test
    fun alertTextComesFromTheBulletinThatNamesTheCounty() {
        fun bulletin(text: String, area: String) = """{"contents":{"content":{"contentText":"$text"}},
            "hazardConditions":{"hazards":{"hazard":[{"info":{"phenomena":"大雨","significance":"特報",
            "affectedAreas":{"location":[{"locationName":"$area"}]}}}]}}}"""
        val details = Json.parseToJsonElement(
            """{"records":{"record":[${bulletin("北部", "基隆市")},${bulletin("南部", "高雄市")}]}}""",
        ).jsonObject
        fun byCounty(county: String) = Json.parseToJsonElement(
            """{"records":{"location":[{"locationName":"$county","hazardConditions":{"hazards":[
               {"info":{"phenomena":"大雨","significance":"特報"},"validTime":{}}]}}]}}""",
        ).jsonObject

        assertEquals("南部", parseAlerts(byCounty("高雄市"), details, "高雄市", capturedAt).single().detail)
        // 屏東縣 is named by neither bulletin; areas are not always counties, so one is still shown.
        assertEquals("北部", parseAlerts(byCounty("屏東縣"), details, "屏東縣", capturedAt).single().detail)
    }

    @Test
    fun endedAlertsAreDropped() {
        val afterEnd = OffsetDateTime.parse("2026-11-06T23:00:00+08:00")
        assertTrue(
            parseAlerts(fixture("alerts_by_county.json"), fixture("alerts_detail.json"), "新北市", afterEnd).isEmpty(),
        )
    }

    @Test
    fun countyWithoutHazardsHasNoAlerts() {
        val noHazards = Json.parseToJsonElement(
            """{"records":{"location":[{"locationName":"臺北市","hazardConditions":{"hazards":[]}}]}}""",
        ).jsonObject
        assertTrue(parseAlerts(noHazards, fixture("alerts_detail.json"), "臺北市", capturedAt).isEmpty())
    }

    @Test
    fun unknownTownGivesNoForecast() {
        assertTrue(parseHourly(fixture("hourly.json"), "不存在區", capturedAt).isEmpty())
    }

    @Test
    fun missingValueSentinelsBecomeNull() {
        val root = Json.parseToJsonElement(
            """{"records":{"Station":[{"StationId":"X","StationName":"測","GeoInfo":{"Coordinates":[
               {"CoordinateName":"WGS84","StationLatitude":"25.0","StationLongitude":"121.5"}],
               "CountyName":"臺北市","TownName":"中正區"},"ObsTime":{"DateTime":"-99"},
               "WeatherElement":{"AirTemperature":"-99","Weather":"-99","RelativeHumidity":"-99.0"}}]}}""",
        ).jsonObject
        val station = parseStations(root).single()
        assertNull(station.temperature)
        assertNull(station.weather)
        assertNull(station.humidity)
        assertNull(station.observedAt)
    }

    @Test
    fun everyCountyMapsToTheDocumentedDatasets() {
        assertEquals(22, Counties.names.size)
        assertEquals("F-D0047-061", Counties.threeDayDataset("臺北市"))
        assertEquals("F-D0047-063", Counties.weeklyDataset("臺北市"))
        assertEquals("F-D0047-087", Counties.weeklyDataset("金門縣"))
    }

    @Test
    fun sunTimesAreReadForTheCountyAndDate() {
        val root = fixture("sunrise.json")
        val sun = parseSunTimes(root, "臺北市", LocalDate.of(2026, 12, 7))
        assertEquals(SunTimes(LocalTime.of(6, 26), LocalTime.of(17, 4)), sun)
        assertNull(parseSunTimes(root, "臺北市", LocalDate.of(2026, 12, 8)))
        assertNull(parseSunTimes(root, "新北市", LocalDate.of(2026, 12, 7)))
    }

    @Test
    fun earthquakeReportsReadTheirPlaceSizeAndCounties() {
        val quakes = parseEarthquakes(fixture("earthquakes_significant.json"))
        assertEquals(6, quakes.size)

        val quake = quakes.first()
        assertEquals(OffsetDateTime.parse("2026-12-02T12:32:19+08:00"), quake.time)
        assertEquals("臺灣東部海域", quake.area)
        assertEquals("宜蘭縣政府南南東方 38.8 公里（位於臺灣東部海域）", quake.epicenter)
        assertEquals(4.5, quake.magnitude!!, 0.01)
        assertEquals(15.9, quake.depthKm!!, 0.01)
        assertEquals("https://scweb.cwa.gov.tw/zh-tw/earthquake/details/2026082", quake.reportUrl)
        // One entry per county, strongest first; the 「最大震度…地區」 summaries are left out.
        assertEquals(CountyIntensity("宜蘭縣", "4級"), quake.intensities.first())
        assertEquals(9, quake.intensities.size)
        assertEquals("2級", quake.intensityIn("臺北市"))
        assertNull(quake.intensityIn("連江縣"))
    }

    @Test
    fun localEarthquakeAreaIsTheTownWhenOnLand() {
        val quake = parseEarthquakes(fixture("earthquakes_local.json")).first()
        assertEquals("花蓮縣卓溪鄉", quake.area)
        assertEquals(listOf("花蓮縣", "臺東縣", "南投縣", "嘉義縣"), quake.intensities.map { it.county })
    }

    @Test
    fun intensitiesRankOnCwaScale() {
        assertTrue(intensityRank("5弱") > intensityRank("4級"))
        assertTrue(intensityRank("6強") > intensityRank("6弱"))
        assertTrue(intensityRank("7級") > intensityRank("6強"))
        assertEquals(-1, intensityRank("不明"))
    }

    @Test
    fun rainGaugesAndTheirRainAreRead() {
        val root = fixture("rain_gauges.json")
        val gauges = parseRainGauges(root)
        assertEquals(5, gauges.size)
        assertEquals("466920", gauges.first().id)

        val rain = checkNotNull(parseRainfall(root, "466920"))
        assertEquals("臺北", rain.stationName)
        assertEquals(RainAmount(0.0), rain.past24Hours)
        assertNotNull(rain.observedAt)
        assertNull(parseRainfall(root, "NONE"))
    }

    @Test
    fun traceAndMissingRainAreToldApart() {
        val root = Json.parseToJsonElement(
            """{"records":{"Station":[{"StationId":"G","StationName":"站","RainfallElement":{
               "Past1hr":{"Precipitation":"T"},"Past3hr":{"Precipitation":"-998.00"},
               "Past24hr":{"Precipitation":"12.5"}}}]}}""",
        ).jsonObject
        val rain = checkNotNull(parseRainfall(root, "G"))
        assertEquals(RainAmount(null, trace = true), rain.pastHour)
        assertEquals(RainAmount(null), rain.past3Hours)
        assertEquals(RainAmount(12.5), rain.past24Hours)
        assertEquals(RainAmount(null), rain.past3Days)
    }

    @Test
    fun tropicalCyclonesReadTheLatestAnalysisAndTheForecast() {
        val cyclone = parseTropicalCyclones(fixture("typhoon.json")).single()
        assertEquals("查帕卡", cyclone.name)
        assertEquals("CEMPAKA", cyclone.internationalName)
        assertEquals(OffsetDateTime.parse("2026-11-11T14:00:00+08:00"), cyclone.latest.time)
        assertEquals(Coordinates(28.9, 149.9), cyclone.latest.position)
        assertEquals(30.0, cyclone.latest.maxWind!!, 0.01)
        assertEquals(150.0, cyclone.latest.galeRadius!!, 0.01)
        assertEquals("ENE", cyclone.latest.movingDirection)
        assertEquals("以每小時69公里速度，向東北東進行", cyclone.movement)

        assertEquals(
            listOf(OffsetDateTime.parse("2026-11-11T20:00:00+08:00"), OffsetDateTime.parse("2026-11-12T02:00:00+08:00")),
            cyclone.forecasts.map { it.time },
        )
        assertNull(cyclone.forecasts[0].note)
        assertEquals("變性為溫帶氣旋", cyclone.forecasts[1].note)
    }
}
