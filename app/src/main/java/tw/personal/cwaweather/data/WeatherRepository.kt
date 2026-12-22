package tw.personal.cwaweather.data

import android.content.Context
import java.io.File
import java.time.OffsetDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import retrofit2.HttpException

class WeatherRepository(
    private val source: CachedSource,
    private val verify: suspend (String) -> Unit,
    private val townPositions: TownPositionStore,
    private val rainGauges: RainGaugeStore,
    private val now: () -> OffsetDateTime = OffsetDateTime::now,
    private val clock: () -> Long = System::currentTimeMillis,
) : WeatherSource, WarningSource {
    override suspend fun verifyKey(candidate: String) = verify(candidate)

    override suspend fun loadForPlace(place: Place, refresh: Boolean): WeatherSnapshot =
        withContext(Dispatchers.IO) {
            source.prune()
            val load = Load(refresh)
            snapshot(place, load) { townCoordinates -> currentForPlace(place, load, townCoordinates) }
        }

    override suspend fun loadAtCoordinates(latitude: Double, longitude: Double, refresh: Boolean): WeatherSnapshot =
        withContext(Dispatchers.IO) {
            source.prune()
            val load = Load(refresh)
            val (place, current) = resolveByCoordinates(latitude, longitude, load)
            snapshot(place, load, device = Coordinates(latitude, longitude)) { current }
        }

    override suspend fun alerts(county: String): List<WeatherAlert> = withContext(Dispatchers.IO) {
        alertsFor(county, Load(refresh = false))
    }

    override suspend fun earthquakes(county: String): List<Earthquake> = withContext(Dispatchers.IO) {
        earthquakesIn(county, Load(refresh = false))
    }

    /**
     * Only the observation and the county's alert list, without forecasts, so that the widget
     * and the favorites overview cost as little as they can. The observation lists cover the
     * whole country, so places loaded one after another share one download. The town's kept
     * position stands in for the forecast's.
     */
    override suspend fun briefWeather(place: Place, refresh: Boolean): BriefWeather = withContext(Dispatchers.IO) {
        val load = Load(refresh)
        coroutineScope {
            val current = async { currentForPlace(place, load, CompletableDeferred(townPositions[place])) }
            // The list names the alerts; their full text (W-C0033-002) is not needed to count them.
            val alerts = async {
                optional { parseAlerts(load.fetch("W-C0033-001"), JsonObject(emptyMap()), place.county, now()).size }
            }
            val station = current.await()?.station
            val alertCount = alerts.await()
            BriefWeather(
                place = place,
                temperature = station?.temperature,
                weather = station?.weather,
                high = station?.dailyHigh,
                low = station?.dailyLow,
                alerts = alertCount,
                observedAt = station?.observedAt,
                // Read only once both requests are done.
                offlineSince = load.tracker.offlineSince,
            )
        }
    }

    override suspend fun towns(county: String): List<String> = withContext(Dispatchers.IO) {
        val dataset = Counties.threeDayDataset(county) ?: return@withContext emptyList()
        // Town names hardly ever change, so the list is reused for as long as a saved copy is kept.
        parseTownNames(
            source.fetch(dataset, mapOf("ElementName" to "溫度"), OfflineTracker(), TOWN_LIST_FRESH_MILLIS),
        )
    }

    /**
     * The requests behind one screen of data. It records any saved copies used, and with [refresh]
     * it asks CWA every time instead of reusing a copy saved moments ago.
     */
    private inner class Load(private val refresh: Boolean) {
        val tracker = OfflineTracker()

        suspend fun fetch(
            dataset: String,
            query: Map<String, String> = emptyMap(),
            freshMillis: Long = CachedSource.DEFAULT_FRESH_MILLIS,
        ): JsonObject = source.fetch(dataset, query, tracker, if (refresh) 0 else freshMillis)
    }

    /**
     * [current] loads alongside the forecasts instead of before them. It is handed the town's
     * position, which comes from the 3-day forecast response and is only awaited if it is needed.
     * A position read there is kept, and a kept one is used when the forecast cannot be read.
     *
     * The observation and the two forecasts fail separately, so what did load is still shown. The
     * load as a whole fails only when all three do, or when CWA rejects the key.
     */
    private suspend fun snapshot(
        place: Place,
        load: Load,
        device: Coordinates? = null,
        current: suspend (townCoordinates: Deferred<Coordinates?>) -> CurrentWeather?,
    ) =
        coroutineScope {
            val threeDay = async { attempt { threeDayForecast(place, load) } }
            val townCoordinates = async {
                threeDay.await().getOrNull()?.let { parseTownCoordinates(it, place.town) }
                    ?.also { townPositions[place] = it }
                    ?: townPositions[place]
            }
            val observation = async { attempt { current(townCoordinates) } }
            val week = async { attempt { daily(place, load) } }
            val alerts = async { alerts(place.county, load) }
            val sun = async { optional { sunTimes(place.county, load) } }
            val earthquakes = async { optional { earthquakesIn(place.county, load).take(EARTHQUAKES_SHOWN) } }
            val cyclones = async {
                optional { activeCyclones(load) }?.let { list ->
                    val from = device ?: townCoordinates.await()
                    list.map { it.copy(distanceKm = from?.let { point -> distanceTo(point, it.latest.position) }) }
                        .sortedBy { it.distanceKm ?: Double.MAX_VALUE }
                }
            }
            // Waits for the observation, since it reads the same station's gauge where it can.
            val rainfall = async {
                observation.await().getOrNull()?.let { current ->
                    optional { rainfall(current.station, device ?: townCoordinates.await(), load) }
                }
            }

            val currentResult = observation.await()
            val hourlyResult = threeDay.await().map { root ->
                root?.let { parseHourly(it, place.town, now()) }.orEmpty()
            }
            val dailyResult = week.await()
            val results = listOf(currentResult, hourlyResult, dailyResult)
            if (results.all { it.isFailure }) throw checkNotNull(results.first().exceptionOrNull())

            WeatherSnapshot(
                place = place,
                current = currentResult.getOrNull(),
                hourly = hourlyResult.getOrNull(),
                daily = dailyResult.getOrNull(),
                alerts = alerts.await(),
                offlineSince = load.tracker.offlineSince,
                currentUnavailable = currentResult.isFailure,
                sun = sun.await(),
                earthquakes = earthquakes.await(),
                rainfall = rainfall.await(),
                cyclones = cyclones.await(),
            )
        }

    /** Turns a failure into a result, except a rejected key, which has to reach the screen. */
    private suspend fun <T> attempt(load: suspend () -> T): Result<T> = try {
        Result.success(load())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (e is HttpException && (e.code() == 401 || e.code() == 403)) throw e
        Result.failure(e)
    }

    private suspend fun stations(dataset: String, load: Load) =
        parseStations(load.fetch(dataset, freshMillis = STATIONS_FRESH_MILLIS))
            .filter { it.temperature != null }

    private suspend fun resolveByCoordinates(
        latitude: Double,
        longitude: Double,
        load: Load,
    ): Pair<Place, CurrentWeather> {
        val (synoptic, all) = coroutineScope {
            val synopticStations = async { stations(SYNOPTIC_DATASET, load) }
            val allStations = async { stations(ALL_STATIONS_DATASET, load) }
            synopticStations.await() to allStations.await()
        }
        return resolveNearest(latitude, longitude, synoptic, all)
    }

    /**
     * Prefers a synoptic station in the town, then any station there. A town with no station gets
     * the one closest to its centre, in whichever county that is, with the distance filled in.
     */
    private suspend fun currentForPlace(
        place: Place,
        load: Load,
        townCoordinates: Deferred<Coordinates?>,
    ): CurrentWeather? {
        // The larger list is only requested if the synoptic stations do not cover the town.
        val synoptic = stations(SYNOPTIC_DATASET, load)
        synoptic.firstOrNull { it.inTown(place) }?.let { return CurrentWeather(it, null) }
        val all = stations(ALL_STATIONS_DATASET, load)
        all.firstOrNull { it.inTown(place) }?.let { return CurrentWeather(it, null) }

        val centre = townCoordinates.await()
        if (centre != null) {
            nearestStation(centre, synoptic + all)?.let { (station, distance) ->
                return CurrentWeather(station, distance)
            }
        }
        // Without the town's position, now or ever, a station in the same county is the best guess left.
        val station = synoptic.firstOrNull { it.county == place.county }
            ?: all.firstOrNull { it.county == place.county }
        return station?.let { CurrentWeather(it, null) }
    }

    private suspend fun threeDayForecast(place: Place, load: Load): JsonObject? {
        val dataset = Counties.threeDayDataset(place.county) ?: return null
        return load.fetch(
            dataset,
            mapOf("LocationName" to place.town, "ElementName" to "溫度,天氣現象,3小時降雨機率", "sort" to "time"),
        )
    }

    private suspend fun daily(place: Place, load: Load): List<DailyForecast> {
        val dataset = Counties.weeklyDataset(place.county) ?: return emptyList()
        val root = load.fetch(
            dataset,
            mapOf(
                "LocationName" to place.town,
                "ElementName" to "最高溫度,最低溫度,天氣現象,12小時降雨機率",
                "sort" to "time",
            ),
        )
        return parseDaily(root, place.town, now())
    }

    /** A failure here returns null so the forecast can still be shown. */
    private suspend fun alerts(county: String, load: Load): List<WeatherAlert>? = optional { alertsFor(county, load) }

    private suspend fun alertsFor(county: String, load: Load): List<WeatherAlert> = parseAlerts(
        byCounty = load.fetch("W-C0033-001"),
        details = load.fetch("W-C0033-002"),
        county = county,
        now = now(),
    )

    /** For the extras around the weather, whose failure must not hide the weather itself. */
    private suspend fun <T> optional(load: suspend () -> T?): T? = try {
        load()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** Cyclones whose latest analysis is recent; the list can hold one that ended long ago. */
    private suspend fun activeCyclones(load: Load): List<TropicalCyclone> {
        val cutoff = now().minusHours(CYCLONE_MAX_AGE_HOURS)
        return parseTropicalCyclones(load.fetch(CYCLONE_DATASET, freshMillis = CYCLONES_FRESH_MILLIS))
            .filter { it.latest.time.isAfter(cutoff) }
    }

    private fun distanceTo(from: Coordinates, to: Coordinates) =
        distanceKm(from.latitude, from.longitude, to.latitude, to.longitude)

    private suspend fun sunTimes(county: String, load: Load): SunTimes? {
        val today = now().inTaiwan().toLocalDate()
        // The times for a day never change, so a copy saved earlier that day is as good as a new one.
        val root = load.fetch(
            SUN_DATASET,
            mapOf("CountyName" to county, "Date" to today.toString()),
            freshMillis = CachedSource.DEFAULT_MAX_AGE_MILLIS,
        )
        return parseSunTimes(root, county, today)
    }

    /**
     * The reports that shook the county, newest first, from both the numbered (significant) and
     * the local earthquake lists. Both lists are needed to know which reports are the latest, so
     * either one failing counts as a failure.
     */
    private suspend fun earthquakesIn(county: String, load: Load): List<Earthquake> = coroutineScope {
        val lists = EARTHQUAKE_DATASETS.map { dataset ->
            async { parseEarthquakes(load.fetch(dataset, freshMillis = EARTHQUAKES_FRESH_MILLIS)) }
        }
        lists.flatMap { it.await() }
            .filter { it.intensityIn(county) != null }
            .sortedByDescending { it.time }
    }

    /**
     * Reads the gauge at [station] if it is one, otherwise the gauge nearest to [near] (the town's
     * centre or the device), or to the station when that is not known. A gauge that has gone from
     * CWA's data gets the list downloaded again, at most once a day, and another gauge picked.
     */
    private suspend fun rainfall(station: Station, near: Coordinates?, load: Load): Rainfall? {
        var gauges = rainGauges(RAIN_GAUGE_LIST_MAX_AGE_MILLIS)
        repeat(2) { attempt ->
            val id = pickGauge(station, near, gauges) ?: return null
            parseRainfall(load.fetch(RAIN_DATASET, mapOf("StationId" to id)), id)?.let { return it }
            if (attempt == 0) gauges = rainGauges(RAIN_GAUGE_LIST_MIN_AGE_MILLIS)
        }
        return null
    }

    private fun pickGauge(station: Station, near: Coordinates?, gauges: List<RainGauge>): String? {
        if (gauges.any { it.id == station.id }) return station.id
        val point = near ?: Coordinates(station.latitude, station.longitude)
        return gauges.minByOrNull {
            distanceKm(point.latitude, point.longitude, it.position.latitude, it.position.longitude)
        }?.id
    }

    /**
     * The kept gauge list while it is younger than [maxAgeMillis], otherwise a new download.
     * A failed download falls back to the kept list, however old.
     */
    private suspend fun rainGauges(maxAgeMillis: Long): List<RainGauge> {
        val kept = rainGauges.read()
        if (kept != null && clock() - kept.savedAt in 0 until maxAgeMillis) return kept.gauges
        val downloaded = try {
            // Its own tracker: an old list is not old weather, so it must not mark the screen offline.
            parseRainGauges(source.fetch(RAIN_DATASET, emptyMap(), OfflineTracker(), freshMillis = 0))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return kept?.gauges ?: throw e
        }
        if (downloaded.isEmpty()) return kept?.gauges.orEmpty()
        runCatching { rainGauges.save(KeptRainGauges(clock(), downloaded)) }
        return downloaded
    }

    private fun Station.inTown(place: Place) = county == place.county && town == place.town

    companion object {
        private const val SYNOPTIC_DATASET = "O-A0003-001"
        private const val ALL_STATIONS_DATASET = "O-A0001-001"

        // Stations report every ten minutes or every hour, and the lists cover the whole country,
        // so they are shared between places for a little longer than the forecasts.
        private const val STATIONS_FRESH_MILLIS = 2L * 60 * 1000
        private const val TOWN_LIST_FRESH_MILLIS = CachedSource.DEFAULT_MAX_AGE_MILLIS

        private const val SUN_DATASET = "A-B0062-001"

        /** Significant (numbered) and local earthquake reports. Neither can be filtered by county. */
        private val EARTHQUAKE_DATASETS = listOf("E-A0015-001", "E-A0016-001")

        // The lists cover the whole country and are shared between places. A report comes out
        // minutes after the earthquake, so a few minutes' reuse hides nothing urgent.
        private const val EARTHQUAKES_FRESH_MILLIS = 5L * 60 * 1000
        private const val EARTHQUAKES_SHOWN = 3

        private const val RAIN_DATASET = "O-A0002-001"

        private const val CYCLONE_DATASET = "W-C0034-005"

        // CWA analyses an active cyclone every 3 to 6 hours. One not analysed for a day has ended,
        // even if the list still holds it (on 2026-12-07 it held one last analysed on 11-11).
        private const val CYCLONE_MAX_AGE_HOURS = 24L

        // One list for the whole region, shared between places like the earthquake lists.
        private const val CYCLONES_FRESH_MILLIS = 5L * 60 * 1000
        private const val DAY_MILLIS = 24L * 60 * 60 * 1000

        // New gauges are picked up within a month; a gauge gone missing forces a new list, but
        // not more than once a day, so a gauge that keeps failing does not cost 1 MB every load.
        private const val RAIN_GAUGE_LIST_MAX_AGE_MILLIS = 30 * DAY_MILLIS
        private const val RAIN_GAUGE_LIST_MIN_AGE_MILLIS = DAY_MILLIS

        fun create(context: Context, credentials: CredentialStore) = WeatherRepository(
            source = CachedSource(CwaApi.create { credentials.apiKey }, File(context.filesDir, "api-cache")),
            verify = { candidate -> CwaApi.create { candidate }.datastore("W-C0033-001") },
            townPositions = TownPositionStore(context),
            rainGauges = RainGaugeStore(context),
        )
    }
}
