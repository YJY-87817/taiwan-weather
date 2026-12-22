package tw.personal.cwaweather.data

import java.io.IOException
import java.nio.file.Files
import java.time.LocalTime
import java.time.OffsetDateTime
import java.util.Collections
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class WeatherRepositoryTest {
    private val taipei = Place("臺北市", "中正區")
    private val newTaipeiXindian = Place("新北市", "新店區")
    private val now = OffsetDateTime.parse("2026-11-05T13:30:00+08:00")

    private fun fixture(name: String): JsonObject {
        val text = checkNotNull(javaClass.classLoader?.getResource(name)).readText()
        return Json.parseToJsonElement(text).jsonObject
    }

    /** A station list holding one station with a temperature, in the shape the API returns. */
    private fun stationsJson(county: String, town: String, lat: Double, lon: Double, id: String = "S1") =
        Json.parseToJsonElement(
            """{"records":{"Station":[{"StationId":"$id","StationName":"測站","GeoInfo":{"Coordinates":[
               {"CoordinateName":"WGS84","StationLatitude":"$lat","StationLongitude":"$lon"}],
               "CountyName":"$county","TownName":"$town"},"ObsTime":{"DateTime":"2026-11-05T13:20:00+08:00"},
               "WeatherElement":{"AirTemperature":"24.5","Weather":"晴"}}]}}""",
        ).jsonObject

    private fun stationList(vararg lists: JsonObject) = Json.parseToJsonElement(
        """{"records":{"Station":${lists.flatMap { it.getValue("records").jsonObject.getValue("Station").jsonArray }}}}""",
    ).jsonObject

    private val noStations = Json.parseToJsonElement("""{"records":{"Station":[]}}""").jsonObject

    /** The captured gauges near 中正區, nearest first: 466920 臺北, A1A9Z0 中正國中, then others. */
    private fun gaugeResponse(stationId: String?, without: Set<String> = emptySet()): JsonObject {
        val root = fixture("rain_gauges.json")
        val stations = root.getValue("records").jsonObject.getValue("Station").jsonArray
            .filter { it.jsonObject["StationId"]?.jsonPrimitive?.content.let { id -> id !in without && (stationId == null || id == stationId) } }
        return Json.parseToJsonElement("""{"records":{"Station":$stations}}""").jsonObject
    }

    private fun gaugeStore() = RainGaugeStore(Files.createTempFile("rain-gauges", ".txt").toFile().apply { delete() })

    /** A store already holding the captured gauges, saved [ageMillis] ago. */
    private fun keptGauges(ageMillis: Long = 0) = gaugeStore().apply {
        save(KeptRainGauges(System.currentTimeMillis() - ageMillis, parseRainGauges(gaugeResponse(null))))
    }

    private val threeDayDatasets = Counties.names.mapNotNull(Counties::threeDayDataset).toSet()

    private class Call(val dataset: String, val query: Map<String, String>)

    private class ScriptedApi(private val respond: (Call) -> JsonObject) : CwaApi {
        val calls: MutableList<Call> = Collections.synchronizedList(mutableListOf())
        override suspend fun datastore(dataset: String, query: Map<String, String>): JsonObject {
            val call = Call(dataset, query)
            calls += call
            return respond(call)
        }
    }

    private fun httpError(code: Int) =
        HttpException(Response.error<JsonObject>(code, "".toResponseBody(null)))

    /** Answers each dataset with the captured fixtures, and the given station lists. */
    private fun api(
        synoptic: JsonObject = stationsJson("臺北市", "中正區", 25.04, 121.52),
        all: JsonObject = synoptic,
        override: (Call) -> JsonObject? = { null },
    ) = ScriptedApi { call ->
        override(call) ?: when {
            call.dataset == "O-A0003-001" -> synoptic
            call.dataset == "O-A0001-001" -> all
            call.dataset == "W-C0033-001" -> fixture("alerts_by_county.json")
            call.dataset == "W-C0033-002" -> fixture("alerts_detail.json")
            call.dataset == "A-B0062-001" -> fixture("sunrise.json")
            call.dataset == "E-A0015-001" -> fixture("earthquakes_significant.json")
            call.dataset == "E-A0016-001" -> fixture("earthquakes_local.json")
            call.dataset == "O-A0002-001" -> gaugeResponse(call.query["StationId"])
            call.dataset == "W-C0034-005" -> fixture("typhoon.json")
            call.dataset in threeDayDatasets -> fixture("hourly.json")
            else -> fixture("daily.json")
        }
    }

    private fun repository(
        api: CwaApi,
        verify: suspend (String) -> Unit = {},
        townPositions: TownPositionStore = TownPositionStore(FakeSharedPreferences()),
        rainGauges: RainGaugeStore = gaugeStore(),
        at: OffsetDateTime = now,
    ) = WeatherRepository(
        // Ten minutes ahead of the files' real timestamps, so every load asks the API again.
        source = CachedSource(
            api,
            Files.createTempDirectory("api-cache").toFile(),
            clock = { System.currentTimeMillis() + 10 * 60 * 1000 },
        ),
        verify = verify,
        townPositions = townPositions,
        rainGauges = rainGauges,
        now = { at },
    )

    @Test
    fun loadForPlaceCombinesObservationForecastsAndAlerts() = runBlocking {
        val snapshot = repository(api()).loadForPlace(taipei)

        assertEquals(taipei, snapshot.place)
        assertEquals("S1", snapshot.current?.station?.id)
        assertEquals(24.5, snapshot.current?.station?.temperature)
        assertTrue(snapshot.hourly!!.isNotEmpty())
        assertTrue(snapshot.daily!!.isNotEmpty())
        assertEquals(emptyList<WeatherAlert>(), snapshot.alerts)
        assertNull(snapshot.offlineSince)
    }

    @Test
    fun sunTimesAreForTheCountyOnTheTaiwanDate() = runBlocking {
        // The fixture is 臺北市 on 2026-12-07, so the test's clock is set to that day.
        val api = api()
        val repository = WeatherRepository(
            source = CachedSource(api, Files.createTempDirectory("api-cache").toFile()),
            verify = {},
            townPositions = TownPositionStore(FakeSharedPreferences()),
            rainGauges = gaugeStore(),
            // Still 12-06 in UTC, but already 12-07 in Taiwan.
            now = { OffsetDateTime.parse("2026-12-06T23:30:00Z") },
        )
        val snapshot = repository.loadForPlace(taipei)

        val call = api.calls.single { it.dataset == "A-B0062-001" }
        assertEquals(mapOf("CountyName" to "臺北市", "Date" to "2026-12-07"), call.query)
        assertEquals(LocalTime.of(6, 26), snapshot.sun?.sunrise)
        assertEquals(LocalTime.of(17, 4), snapshot.sun?.sunset)
    }

    @Test
    fun earthquakesAreTheLatestThreeThatShookTheCountyFromBothLists() = runBlocking {
        val snapshot = repository(api()).loadForPlace(taipei)

        // 臺北市 felt one numbered and two local earthquakes in the fixtures.
        assertEquals(
            listOf(
                OffsetDateTime.parse("2026-12-02T20:03:37+08:00"),
                OffsetDateTime.parse("2026-12-02T12:32:19+08:00"),
                OffsetDateTime.parse("2026-11-30T08:09:04+08:00"),
            ),
            checkNotNull(snapshot.earthquakes).map { it.time },
        )
        assertEquals(listOf("1級", "2級", "1級"), snapshot.earthquakes!!.map { it.intensityIn("臺北市") })
    }

    @Test
    fun aCountyThatFeltNoneHasAnEmptyListNotAFailure() = runBlocking {
        val api = api(synoptic = stationsJson("連江縣", "南竿鄉", 26.16, 119.95))
        val snapshot = repository(api).loadForPlace(Place("連江縣", "南竿鄉"))

        assertEquals(emptyList<Earthquake>(), snapshot.earthquakes)
    }

    @Test
    fun earthquakeOrSunFailureStillShowsTheWeather() = runBlocking {
        val api = api(override = failing("E-A0016-001", "A-B0062-001", error = { IOException("down") }))
        val snapshot = repository(api).loadForPlace(taipei)

        assertNull(snapshot.earthquakes)
        assertNull(snapshot.sun)
        assertNotNull(snapshot.current)
        assertTrue(snapshot.hourly!!.isNotEmpty())
        assertNotNull(snapshot.alerts)
    }

    @Test
    fun rainfallIsReadAtTheCurrentStationWhenItIsAGauge() = runBlocking {
        val api = api(synoptic = stationsJson("臺北市", "中正區", 25.04, 121.51, id = "466920"))
        val snapshot = repository(api).loadForPlace(taipei)

        assertEquals("466920", snapshot.rainfall?.stationId)
        assertEquals("臺北", snapshot.rainfall?.stationName)
        // The first load downloads the gauge list once, then asks for the one gauge.
        val rainCalls = api.calls.filter { it.dataset == "O-A0002-001" }.map { it.query }
        assertEquals(listOf(emptyMap(), mapOf("StationId" to "466920")), rainCalls)
    }

    @Test
    fun keptGaugeListIsUsedWithoutDownloadingItAgain() = runBlocking {
        val store = gaugeStore()
        repository(api(), rainGauges = store).loadForPlace(taipei)
        val api = api()
        repository(api, rainGauges = store).loadForPlace(taipei)

        assertEquals(listOf("466920"), api.calls.filter { it.dataset == "O-A0002-001" }.map { it.query["StationId"] })
    }

    @Test
    fun aGaugeListOlderThanThirtyDaysIsDownloadedAgain() = runBlocking {
        val api = api()
        repository(api, rainGauges = keptGauges(ageMillis = 31L * 24 * 60 * 60 * 1000)).loadForPlace(taipei)

        assertTrue(api.calls.any { it.dataset == "O-A0002-001" && it.query.isEmpty() })
    }

    @Test
    fun aStationThatIsNotAGaugeUsesTheGaugeNearestTheTown() = runBlocking {
        // S1 is not in the gauge list; 466920 is the gauge nearest 中正區's centre.
        val snapshot = repository(api()).loadForPlace(taipei)

        assertEquals("466920", snapshot.rainfall?.stationId)
    }

    @Test
    fun aGaugeThatHasGoneGetsTheListAgainAndTheNextNearest() = runBlocking {
        val api = api(override = { call ->
            if (call.dataset == "O-A0002-001") gaugeResponse(call.query["StationId"], without = setOf("466920")) else null
        })
        val snapshot = repository(api, rainGauges = keptGauges(ageMillis = 2L * 24 * 60 * 60 * 1000)).loadForPlace(taipei)

        assertEquals("A1A9Z0", snapshot.rainfall?.stationId)
        assertEquals(1, api.calls.count { it.dataset == "O-A0002-001" && it.query.isEmpty() })
    }

    @Test
    fun aGaugeThatHasGoneDoesNotGetTheListAgainWithinADay() = runBlocking {
        val api = api(override = { call ->
            if (call.dataset == "O-A0002-001") gaugeResponse(call.query["StationId"], without = setOf("466920")) else null
        })
        val snapshot = repository(api, rainGauges = keptGauges()).loadForPlace(taipei)

        assertNull(snapshot.rainfall)
        assertTrue(api.calls.none { it.dataset == "O-A0002-001" && it.query.isEmpty() })
    }

    @Test
    fun rainfallFailureStillShowsTheWeather() = runBlocking {
        val snapshot = repository(api(override = failing("O-A0002-001"))).loadForPlace(taipei)

        assertNull(snapshot.rainfall)
        assertNotNull(snapshot.current)
        assertNull(snapshot.offlineSince)
    }

    @Test
    fun briefWeatherAsksOnlyForTheObservationAndTheAlertList() = runBlocking {
        val api = api(synoptic = stationsJson("新北市", "新店區", 24.96, 121.51))
        val weather = repository(api).briefWeather(newTaipeiXindian, refresh = false)

        assertEquals(newTaipeiXindian, weather.place)
        assertEquals(24.5, weather.temperature)
        assertEquals("晴", weather.weather)
        assertEquals(1, weather.alerts)
        assertEquals(setOf("O-A0003-001", "W-C0033-001"), api.calls.map { it.dataset }.toSet())
    }

    @Test
    fun briefWeatherFromASavedCopySaysItIsOffline() = runBlocking {
        var down = false
        val repository = repository(api(override = { if (down) throw IOException("down") else null }))
        assertNull(repository.briefWeather(taipei, refresh = false).offlineSince)

        down = true
        val offline = repository.briefWeather(taipei, refresh = true)
        assertEquals(24.5, offline.temperature)
        assertNotNull(offline.offlineSince)
    }

    @Test
    fun briefWeatherStillShowsTheTemperatureWhenAlertsCannotBeRead() = runBlocking {
        val api = api(override = failing("W-C0033-001"))
        val weather = repository(api).briefWeather(taipei, refresh = false)

        assertEquals(24.5, weather.temperature)
        assertNull(weather.alerts)
    }

    @Test
    fun aCycloneAnalysedWithinADayIsShownWithItsDistance() = runBlocking {
        // The fixture's latest analysis is 2026-11-11 14:00, at 28.9N 149.9E.
        val snapshot = repository(api(), at = OffsetDateTime.parse("2026-11-11T20:00:00+08:00")).loadForPlace(taipei)

        val cyclone = checkNotNull(snapshot.cyclones).single()
        assertEquals("查帕卡", cyclone.name)
        // 中正區 is at 25.05N 121.52E, about 2,900 km to the west.
        assertTrue(checkNotNull(cyclone.distanceKm) in 2800.0..3000.0)
    }

    @Test
    fun aCycloneNotAnalysedForADayIsLeftOut() = runBlocking {
        // On 2026-12-07 the list still held this cyclone, last analysed on 11-11.
        val snapshot = repository(api(), at = OffsetDateTime.parse("2026-12-07T14:00:00+08:00")).loadForPlace(taipei)

        assertEquals(emptyList<TropicalCyclone>(), snapshot.cyclones)
    }

    @Test
    fun cycloneFailureStillShowsTheWeather() = runBlocking {
        val snapshot = repository(api(override = failing("W-C0034-005"))).loadForPlace(taipei)

        assertNull(snapshot.cyclones)
        assertNotNull(snapshot.current)
    }

    @Test
    fun forecastsAskOnlyForTheTownAndTheNeededElements() = runBlocking {
        val api = api()
        repository(api).loadForPlace(taipei)

        val hourly = api.calls.single { it.dataset == "F-D0047-061" }
        assertEquals("中正區", hourly.query["LocationName"])
        assertEquals("time", hourly.query["sort"])
        assertTrue(checkNotNull(hourly.query["ElementName"]).contains("溫度"))
        val daily = api.calls.single { it.dataset == "F-D0047-063" }
        assertEquals("中正區", daily.query["LocationName"])
        assertTrue(checkNotNull(daily.query["ElementName"]).contains("最高溫度"))
    }

    @Test
    fun alertsCarryTheirFullTextForTheCounty() = runBlocking {
        val api = api(synoptic = stationsJson("新北市", "新店區", 24.96, 121.51))
        val snapshot = repository(api).loadForPlace(newTaipeiXindian)

        val alert = checkNotNull(snapshot.alerts).single()
        assertNotNull(alert.detail)
    }

    @Test
    fun alertFailureStillShowsTheForecast() = runBlocking {
        val api = api(override = { call -> if (call.dataset.startsWith("W-C0033")) throw IOException("down") else null })
        val snapshot = repository(api).loadForPlace(taipei)

        assertNull(snapshot.alerts)
        assertTrue(snapshot.hourly!!.isNotEmpty())
        assertNotNull(snapshot.current)
    }

    @Test
    fun unknownCountyHasNoForecastRequests() = runBlocking {
        val api = api(synoptic = noStations)
        val snapshot = repository(api).loadForPlace(Place("不存在市", "某區"))

        assertEquals(emptyList<HourlyForecast>(), snapshot.hourly)
        assertEquals(emptyList<DailyForecast>(), snapshot.daily)
        assertNull(snapshot.current)
        assertTrue(api.calls.none { it.dataset.startsWith("F-D0047") })
    }

    @Test
    fun largerStationListIsSkippedWhenSynopticStationsCoverTheTown() = runBlocking {
        val api = api()
        repository(api).loadForPlace(taipei)
        assertTrue(api.calls.none { it.dataset == "O-A0001-001" })
    }

    @Test
    fun largerStationListFillsInWhenSynopticStationsDoNot() = runBlocking {
        val api = api(synoptic = noStations, all = stationsJson("臺北市", "中正區", 25.04, 121.52, id = "ALL"))
        val snapshot = repository(api).loadForPlace(taipei)

        assertEquals("ALL", snapshot.current?.station?.id)
        assertTrue(api.calls.any { it.dataset == "O-A0001-001" })
    }

    @Test
    fun stationInTheSameCountyIsUsedWhenTheTownHasNone() = runBlocking {
        val api = api(synoptic = stationsJson("臺北市", "信義區", 25.03, 121.56, id = "NEARBY"))
        val snapshot = repository(api).loadForPlace(taipei)
        assertEquals("NEARBY", snapshot.current?.station?.id)
    }

    // The forecast fixture puts 中正區 at 25.046, 121.517.
    @Test
    fun townWithoutAStationUsesTheNearestOneNotTheFirstListed() = runBlocking {
        val api = api(
            synoptic = stationList(
                stationsJson("臺北市", "北投區", 25.18, 121.54, id = "FAR"),
                stationsJson("臺北市", "信義區", 25.03, 121.56, id = "NEARBY"),
            ),
        )
        val current = repository(api).loadForPlace(taipei).current

        assertEquals("NEARBY", current?.station?.id)
        assertEquals(4.7, current!!.distanceKm!!, 0.5)
    }

    @Test
    fun nearestStationMayBeInANeighbouringCounty() = runBlocking {
        val api = api(
            synoptic = stationsJson("臺北市", "北投區", 25.18, 121.54, id = "SAME_COUNTY"),
            all = stationsJson("新北市", "永和區", 25.01, 121.51, id = "NEIGHBOUR"),
        )
        assertEquals("NEIGHBOUR", repository(api).loadForPlace(taipei).current?.station?.id)
    }

    @Test
    fun withoutTheTownsPositionAStationInTheCountyIsUsed() = runBlocking {
        val noPosition = Json.parseToJsonElement(
            """{"records":{"Locations":[{"Location":[{"LocationName":"中正區","WeatherElement":[]}]}]}}""",
        ).jsonObject
        val api = api(
            synoptic = stationsJson("新北市", "永和區", 25.01, 121.51, id = "NEIGHBOUR"),
            all = stationsJson("臺北市", "北投區", 25.18, 121.54, id = "SAME_COUNTY"),
            override = { call -> noPosition.takeIf { call.dataset in threeDayDatasets } },
        )
        val current = repository(api).loadForPlace(taipei).current

        assertEquals("SAME_COUNTY", current?.station?.id)
        assertNull(current?.distanceKm)
    }

    @Test
    fun stationInTheTownIsKeptEvenWhenAnotherIsCloser() = runBlocking {
        val api = api(
            synoptic = stationList(
                stationsJson("新北市", "永和區", 25.045, 121.517, id = "CLOSER"),
                stationsJson("臺北市", "中正區", 25.03, 121.51, id = "IN_TOWN"),
            ),
        )
        val current = repository(api).loadForPlace(taipei).current

        assertEquals("IN_TOWN", current?.station?.id)
        assertNull(current?.distanceKm)
    }

    @Test
    fun savedResponsesAnswerWhenTheServiceCannotBeReached() = runBlocking {
        var offline = false
        val api = api(override = { if (offline) throw IOException("no network") else null })
        val repository = repository(api)

        val live = repository.loadForPlace(taipei)
        assertNull(live.offlineSince)

        offline = true
        val saved = repository.loadForPlace(taipei)
        assertNotNull(saved.offlineSince)
        assertEquals(live.hourly, saved.hourly)
        assertEquals(live.current, saved.current)
    }

    private fun failing(vararg datasets: String, error: () -> Exception = { IOException("down") }) =
        { call: Call -> if (call.dataset in datasets) throw error() else null }

    @Test
    fun observationFailureStillShowsTheForecasts() = runBlocking {
        val snapshot = repository(api(override = failing("O-A0003-001"))).loadForPlace(taipei)

        assertNull(snapshot.current)
        assertTrue(snapshot.currentUnavailable)
        assertTrue(snapshot.hourly!!.isNotEmpty())
        assertTrue(snapshot.daily!!.isNotEmpty())
    }

    @Test
    fun threeDayFailureStillShowsTheRest() = runBlocking {
        val api = api(
            synoptic = stationsJson("臺北市", "信義區", 25.03, 121.56, id = "NEARBY"),
            override = failing("F-D0047-061", error = { httpError(500) }),
        )
        val snapshot = repository(api).loadForPlace(taipei)

        assertNull(snapshot.hourly)
        assertTrue(snapshot.daily!!.isNotEmpty())
        // The town's position is unknown without that response, so the county's station is used.
        assertEquals("NEARBY", snapshot.current?.station?.id)
        assertFalse(snapshot.currentUnavailable)
    }

    @Test
    fun weeklyFailureStillShowsTheRest() = runBlocking {
        val snapshot = repository(api(override = failing("F-D0047-063"))).loadForPlace(taipei)

        assertNull(snapshot.daily)
        assertTrue(snapshot.hourly!!.isNotEmpty())
        assertNotNull(snapshot.current)
    }

    @Test
    fun townMissingFromTheForecastIsEmptyNotAFailure() = runBlocking {
        val api = api(synoptic = stationsJson("臺北市", "大安區", 25.03, 121.54))
        val snapshot = repository(api).loadForPlace(Place("臺北市", "大安區"))

        assertEquals(emptyList<HourlyForecast>(), snapshot.hourly)
        assertEquals(emptyList<DailyForecast>(), snapshot.daily)
        assertFalse(snapshot.currentUnavailable)
    }

    @Test
    fun everySectionFailingIsAnErrorEvenIfAlertsLoad() {
        val api = api(override = failing("O-A0003-001", "F-D0047-061", "F-D0047-063"))
        assertThrows(IOException::class.java) { runBlocking { repository(api).loadForPlace(taipei) } }
    }

    @Test
    fun rejectedKeyOnOneSectionFailsTheWholeLoad() {
        val api = api(override = failing("F-D0047-063", error = { httpError(403) }))
        val error = assertThrows(HttpException::class.java) { runBlocking { repository(api).loadForPlace(taipei) } }
        assertEquals(403, error.code())
    }

    @Test
    fun deviceLocationKeepsItsObservationWhenForecastsFail() = runBlocking {
        val api = api(override = failing("F-D0047-061", "F-D0047-063"))
        val snapshot = repository(api).loadAtCoordinates(25.0401, 121.5201)

        assertNotNull(snapshot.current)
        assertNull(snapshot.hourly)
        assertNull(snapshot.daily)
    }

    @Test
    fun unreachableServiceWithNothingSavedIsAnError() {
        val api = api(override = { throw IOException("no network") })
        assertThrows(IOException::class.java) { runBlocking { repository(api).loadForPlace(taipei) } }
    }

    @Test
    fun rejectedKeyIsAnErrorEvenWithSavedData() = runBlocking {
        var rejected = false
        val api = api(override = { if (rejected) throw httpError(401) else null })
        val repository = repository(api)
        repository.loadForPlace(taipei)

        rejected = true
        val error = assertThrows(HttpException::class.java) { runBlocking { repository.loadForPlace(taipei) } }
        assertEquals(401, error.code())
    }

    @Test
    fun coordinatesResolveToTheNearestStationsTown() = runBlocking {
        val snapshot = repository(api()).loadAtCoordinates(25.0401, 121.5201)

        assertEquals(taipei, snapshot.place)
        assertEquals(taipei, snapshot.current?.station?.let { Place(it.county, it.town) })
        assertTrue(checkNotNull(snapshot.current?.distanceKm) < 1.0)
        assertTrue(snapshot.hourly!!.isNotEmpty())
    }

    @Test
    fun coordinatesOutsideTaiwanAreRejected() {
        assertThrows(OutsideTaiwanException::class.java) {
            runBlocking { repository(api()).loadAtCoordinates(35.68, 139.69) }
        }
    }

    @Test
    fun townsComeFromTheCountyForecastDataset() = runBlocking {
        val api = api()
        assertEquals(listOf("中正區"), repository(api).towns("臺北市"))
        assertEquals("F-D0047-061", api.calls.single().dataset)
    }

    @Test
    fun repeatedLoadsWithinMomentsDoNotDownloadAgain() = runBlocking {
        val api = api()
        val repository = realClockRepository(api)
        val first = repository.loadForPlace(taipei)
        val requests = api.calls.size
        val second = repository.loadForPlace(taipei)
        repository.towns("臺北市")
        repository.towns("臺北市")

        assertEquals(requests + 1, api.calls.size)
        assertEquals(first, second)
        assertNull(second.offlineSince)
    }

    /** Uses the cache's real clock, so a copy saved moments ago counts as fresh. */
    private fun realClockRepository(api: CwaApi) = WeatherRepository(
        source = CachedSource(api, Files.createTempDirectory("api-cache").toFile()),
        verify = {},
        townPositions = TownPositionStore(FakeSharedPreferences()),
        // Kept already, so each load makes the same requests.
        rainGauges = keptGauges(),
        now = { now },
    )

    @Test
    fun refreshAsksForEverythingAgainButKeepsTheTownList() = runBlocking {
        val api = api()
        val repository = realClockRepository(api)
        repository.towns("臺北市")
        val start = api.calls.size
        repository.loadForPlace(taipei)
        val oneLoad = api.calls.size - start

        repository.loadForPlace(taipei, refresh = true)
        assertEquals(start + 2 * oneLoad, api.calls.size)

        repository.loadAtCoordinates(25.0401, 121.5201)
        val afterCoordinates = api.calls.size
        repository.loadAtCoordinates(25.0401, 121.5201, refresh = true)
        assertEquals(
            setOf(
                "O-A0003-001", "O-A0001-001", "F-D0047-061", "F-D0047-063", "W-C0033-001", "W-C0033-002",
                "A-B0062-001", "E-A0015-001", "E-A0016-001", "O-A0002-001", "W-C0034-005",
            ),
            api.calls.drop(afterCoordinates).map { it.dataset }.toSet(),
        )

        repository.towns("臺北市")
        assertEquals(1, api.calls.count { it.query == mapOf("ElementName" to "溫度") })
    }

    @Test
    fun keptTownPositionPicksTheNearestStationWhenTheForecastFails() = runBlocking {
        val positions = TownPositionStore(FakeSharedPreferences())
        // The forecast fixture puts 中正區 at 25.046, 121.517; a first load keeps that position.
        repository(api(), townPositions = positions).loadForPlace(taipei)

        val stations = stationList(
            stationsJson("臺北市", "北投區", 25.18, 121.54, id = "FAR"),
            stationsJson("臺北市", "信義區", 25.03, 121.56, id = "NEARBY"),
        )
        // A new cache, so no saved forecast can stand in for the failed one.
        val failing = api(synoptic = stations, override = failing("F-D0047-061", error = { httpError(500) }))
        val snapshot = repository(failing, townPositions = positions).loadForPlace(taipei)

        assertNull(snapshot.hourly)
        assertEquals("NEARBY", snapshot.current?.station?.id)
        assertNotNull(snapshot.current?.distanceKm)
    }

    @Test
    fun townsOfAnUnknownCountyAreEmptyWithoutARequest() = runBlocking {
        val api = api()
        assertEquals(emptyList<String>(), repository(api).towns("不存在市"))
        assertTrue(api.calls.isEmpty())
    }

    @Test
    fun verifyKeyPassesTheCandidateAndPropagatesFailure() {
        val seen = mutableListOf<String>()
        val repository = repository(api(), verify = { candidate ->
            seen += candidate
            if (candidate == "bad") throw httpError(403)
        })
        runBlocking { repository.verifyKey("good") }
        assertThrows(HttpException::class.java) { runBlocking { repository.verifyKey("bad") } }
        assertEquals(listOf("good", "bad"), seen)
        assertFalse(seen.isEmpty())
    }
}
