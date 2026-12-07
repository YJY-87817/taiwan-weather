package tw.personal.cwaweather.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** CWA publishes Taiwan local time, and the app shows it as such wherever the phone is. */
val TAIWAN_OFFSET: ZoneOffset = ZoneOffset.ofHours(8)

fun OffsetDateTime.inTaiwan(): OffsetDateTime = withOffsetSameInstant(TAIWAN_OFFSET)

data class Place(val county: String, val town: String)

data class Station(
    val id: String,
    val name: String,
    val county: String,
    val town: String,
    val latitude: Double,
    val longitude: Double,
    val observedAt: OffsetDateTime?,
    val temperature: Double?,
    val humidity: Double?,
    val weather: String?,
    val windSpeed: Double?,
    val windDirection: Double?,
    val pressure: Double?,
    val uvIndex: Double?,
    val precipitation: Double?,
    val dailyHigh: Double?,
    val dailyLow: Double?,
    /** Metres above sea level. */
    val altitude: Double? = null,
    /** Rain too slight to measure, which CWA reports as "T" instead of an amount. */
    val precipitationTrace: Boolean = false,
)

/** [distanceKm] is from the device or the town's centre to the station, when that is known. */
data class CurrentWeather(val station: Station, val distanceKm: Double?)

data class HourlyForecast(
    val time: OffsetDateTime,
    val temperature: Double,
    val weather: String?,
    val rainChance: Int?,
)

data class DailyForecast(
    val date: LocalDate,
    val high: Double?,
    val low: Double?,
    val weather: String?,
    val rainChance: Int?,
)

data class WeatherAlert(
    val title: String,
    val start: OffsetDateTime?,
    val end: OffsetDateTime?,
    val detail: String?,
)

/** Taiwan local times for the county, which CWA publishes per county rather than per town. */
data class SunTimes(val sunrise: LocalTime?, val sunset: LocalTime?)

/** The strongest shaking CWA recorded in one county, such as 「4級」 or 「5弱」. */
data class CountyIntensity(val county: String, val intensity: String)

data class Earthquake(
    val time: OffsetDateTime,
    /** Where it was, such as 「花蓮縣卓溪鄉」 or 「臺灣東部海域」. */
    val area: String,
    /** The epicentre as CWA words it, such as 「花蓮縣政府南南西方 88.7 公里（位於花蓮縣卓溪鄉）」. */
    val epicenter: String,
    val magnitude: Double?,
    val depthKm: Double?,
    /** Strongest first. */
    val intensities: List<CountyIntensity>,
    /** CWA's page for the report. */
    val reportUrl: String?,
) {
    fun intensityIn(county: String): String? = intensities.firstOrNull { it.county == county }?.intensity
}

/** Rain too slight to measure is reported as "T" and has no amount. */
data class RainAmount(val millimetres: Double?, val trace: Boolean = false)

/** Accumulated rain at one gauge, usually the station the current weather comes from. */
data class Rainfall(
    val stationId: String,
    val stationName: String,
    val observedAt: OffsetDateTime?,
    val pastHour: RainAmount,
    val past3Hours: RainAmount,
    val past24Hours: RainAmount,
    val past3Days: RainAmount,
)

/** A tropical cyclone's analysed or forecast position and strength. Speeds are m/s, distances km. */
data class CyclonePoint(
    val time: OffsetDateTime,
    val position: Coordinates,
    val maxWind: Double?,
    val maxGust: Double?,
    val pressure: Double?,
    /** km/h. */
    val movingSpeed: Double?,
    /** A compass point such as 「ENE」. */
    val movingDirection: String?,
    /** Radius of winds of 15 m/s (force 7) and above. */
    val galeRadius: Double?,
    /** A change of kind, such as 「變性為溫帶氣旋」. */
    val note: String?,
)

data class TropicalCyclone(
    /** CWA's Chinese name, such as 「查帕卡」, given once it is a typhoon. */
    val name: String?,
    /** The international name, such as 「CEMPAKA」. */
    val internationalName: String?,
    /** CWA's tropical depression number, for one that has no name yet. */
    val depressionNumber: String?,
    val latest: CyclonePoint,
    /** CWA's own wording of the movement, such as 「以每小時69公里速度，向東北東進行」. */
    val movement: String?,
    val forecasts: List<CyclonePoint>,
    /** From the town or the device to the centre, when that position is known. */
    val distanceKm: Double? = null,
)

data class WeatherSnapshot(
    val place: Place,
    /** Null means no station could be found, or with [currentUnavailable] that the data could not be read. */
    val current: CurrentWeather?,
    /** Null means the forecast could not be read; empty means CWA has none for this place. */
    val hourly: List<HourlyForecast>?,
    /** Null means the forecast could not be read; empty means CWA has none for this place. */
    val daily: List<DailyForecast>?,
    /** Null means the alert data could not be read, which is different from having no alerts. */
    val alerts: List<WeatherAlert>?,
    /** Epoch millis of the oldest cached response used, or null when everything is live. */
    val offlineSince: Long?,
    val currentUnavailable: Boolean = false,
    /** Null means the times could not be read. */
    val sun: SunTimes? = null,
    /** The latest reports that shook the county. Null means they could not be read. */
    val earthquakes: List<Earthquake>? = null,
    /** Null means there is no current weather, no gauge was found, or the data could not be read. */
    val rainfall: Rainfall? = null,
    /** Tropical cyclones still being tracked, nearest first. Null means they could not be read. */
    val cyclones: List<TropicalCyclone>? = null,
)

/** County-to-dataset IDs from the CWA API documentation. A county's weekly ID is its 3-day ID + 2. */
object Counties {
    private val threeDayNumber = linkedMapOf(
        "基隆市" to 49, "臺北市" to 61, "新北市" to 69, "桃園市" to 5, "新竹市" to 53, "新竹縣" to 9,
        "苗栗縣" to 13, "臺中市" to 73, "彰化縣" to 17, "南投縣" to 21, "雲林縣" to 25, "嘉義市" to 57,
        "嘉義縣" to 29, "臺南市" to 77, "高雄市" to 65, "屏東縣" to 33, "宜蘭縣" to 1, "花蓮縣" to 41,
        "臺東縣" to 37, "澎湖縣" to 45, "金門縣" to 85, "連江縣" to 81,
    )

    val names: List<String> = threeDayNumber.keys.toList()

    fun threeDayDataset(county: String): String? = threeDayNumber[county]?.let(::datasetId)

    fun weeklyDataset(county: String): String? = threeDayNumber[county]?.let { datasetId(it + 2) }

    private fun datasetId(number: Int) = "F-D0047-%03d".format(number)
}
