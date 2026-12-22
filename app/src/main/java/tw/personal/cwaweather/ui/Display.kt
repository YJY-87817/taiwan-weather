package tw.personal.cwaweather.ui

import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import tw.personal.cwaweather.data.BriefWeather
import tw.personal.cwaweather.data.Coordinates
import tw.personal.cwaweather.data.Earthquake
import tw.personal.cwaweather.data.Place
import tw.personal.cwaweather.data.RainAmount
import tw.personal.cwaweather.data.Station
import tw.personal.cwaweather.data.SunTimes
import tw.personal.cwaweather.data.TAIWAN_OFFSET
import tw.personal.cwaweather.data.TropicalCyclone
import tw.personal.cwaweather.data.inTaiwan

/** A favorite's chip text: the town, with its county in front when another favorite shares the town's name. */
internal fun favoriteLabel(place: Place, favorites: List<Place>): String =
    if (favorites.any { it != place && it.town == place.town }) "${place.county}${place.town}" else place.town

/**
 * No wind has no direction, whatever direction value the station reports with it. CWA reports a
 * direction that keeps changing as 990, which is not an angle.
 */
internal fun windDirectionText(speed: Double?, degrees: Double?): String {
    if (speed == 0.0) return "靜風"
    if (degrees == VARIABLE_WIND_DIRECTION) return "風向不定"
    if (degrees == null || degrees !in 0.0..360.0) return "—"
    val names = listOf("北", "東北", "東", "東南", "南", "西南", "西", "西北")
    return names[((degrees / 45).roundToInt() % 8 + 8) % 8]
}

private const val VARIABLE_WIND_DIRECTION = 990.0

internal fun rainText(station: Station): String = when {
    station.precipitationTrace -> "微量"
    station.precipitation != null -> "%.1f mm".format(station.precipitation)
    else -> "—"
}

/** The picture for a CWA weather description such as 「多雲時晴」 or 「陰短暫雨」. */
internal enum class WeatherKind { Clear, PartlyCloudy, Cloudy, Rain }

internal fun weatherKind(text: String?): WeatherKind? = when {
    text.isNullOrBlank() -> null
    "雨" in text || "雷" in text || "雪" in text -> WeatherKind.Rain
    text.startsWith("晴") && "雲" !in text && "陰" !in text -> WeatherKind.Clear
    "晴" in text -> WeatherKind.PartlyCloudy
    else -> WeatherKind.Cloudy
}

/** Clear skies after dark show a moon; the hours follow Taiwan time. */
internal fun isNight(time: OffsetDateTime): Boolean = time.inTaiwan().hour.let { it >= 18 || it < 6 }

/** CWA's UV exposure levels. */
internal fun uvLevel(index: Double): String = when {
    index < 3 -> "低量級"
    index < 6 -> "中量級"
    index < 8 -> "高量級"
    index < 11 -> "過量級"
    else -> "危險級"
}

/** The bearing, in degrees from north, the wind blows towards; null when there is no single direction. */
internal fun windArrowBearing(speed: Double?, degrees: Double?): Float? {
    if (speed == null || speed == 0.0 || degrees == null || degrees !in 0.0..360.0) return null
    return ((degrees + 180) % 360).toFloat()
}

/** 「今天」 for today, otherwise the weekday. */
internal fun dayName(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "今天"
    today.plusDays(1) -> "明天"
    else -> "週" + "一二三四五六日"[date.dayOfWeek.value - 1]
}

/** The indexes where a new Taiwan day begins, so the forecast strip can mark each midnight. */
internal fun dayBreaks(times: List<OffsetDateTime>): List<Int> =
    times.indices.drop(1).filter { times[it].inTaiwan().toLocalDate() != times[it - 1].inTaiwan().toLocalDate() }

private val clockFormat = DateTimeFormatter.ofPattern("HH:mm")

/** 「日出 06:26・日落 17:04」, leaving out a time CWA did not give. */
internal fun sunText(sun: SunTimes): String = listOfNotNull(
    sun.sunrise?.let { "日出 ${it.format(clockFormat)}" },
    sun.sunset?.let { "日落 ${it.format(clockFormat)}" },
).joinToString("・")

/** 「規模 4.5・深度 15.9 公里」, leaving out what CWA did not give. */
internal fun earthquakeSizeText(quake: Earthquake): String = listOfNotNull(
    quake.magnitude?.let { "規模 %.1f".format(it) },
    quake.depthKm?.let { "深度 %.1f 公里".format(it) },
).joinToString("・")

/** 「宜蘭縣 4級、花蓮縣 3級」. */
internal fun intensitiesText(quake: Earthquake): String =
    quake.intensities.joinToString("、") { "${it.county} ${it.intensity}" }

/** 「1.5 mm」, 「微量」 for rain too slight to measure, or 「—」 when there is no reading. */
internal fun rainAmountText(amount: RainAmount): String = when {
    amount.trace -> "微量"
    amount.millimetres != null -> "%.1f mm".format(amount.millimetres)
    else -> "—"
}

/** CWA's classes by maximum sustained wind near the centre, in m/s. */
internal fun cycloneStrength(maxWind: Double?): String? = when {
    maxWind == null -> null
    maxWind < 17.2 -> "熱帶性低氣壓"
    maxWind < 32.7 -> "輕度颱風"
    maxWind < 51.0 -> "中度颱風"
    else -> "強烈颱風"
}

/** 「查帕卡（CEMPAKA）」, or 「熱帶性低氣壓 TD35」 before it has a name. */
internal fun cycloneName(cyclone: TropicalCyclone): String = when {
    cyclone.name != null ->
        cyclone.name + (cyclone.internationalName?.let { "（$it）" } ?: "")
    cyclone.depressionNumber != null -> "熱帶性低氣壓 TD${cyclone.depressionNumber}"
    else -> cyclone.internationalName ?: "熱帶氣旋"
}

private val compassNames = mapOf(
    "N" to "北", "NNE" to "北北東", "NE" to "東北", "ENE" to "東北東",
    "E" to "東", "ESE" to "東南東", "SE" to "東南", "SSE" to "南南東",
    "S" to "南", "SSW" to "南南西", "SW" to "西南", "WSW" to "西南西",
    "W" to "西", "WNW" to "西北西", "NW" to "西北", "NNW" to "北北西",
)

/** 「東北東」 for 「ENE」; an unknown code is shown as given. */
internal fun compassName(code: String): String = compassNames[code.trim().uppercase()] ?: code

/** 「北緯 28.9°、東經 149.9°」. */
internal fun positionText(position: Coordinates): String {
    val latitude = if (position.latitude >= 0) "北緯" else "南緯"
    val longitude = if (position.longitude >= 0) "東經" else "西經"
    return "$latitude %.1f°、$longitude %.1f°".format(kotlin.math.abs(position.latitude), kotlin.math.abs(position.longitude))
}

/** 「23°」, or 「—」 when the station gave no temperature. */
internal fun briefTemperature(weather: BriefWeather): String =
    weather.temperature?.let { "${it.roundToInt()}°" } ?: "—"

/** 「最高 25°・最低 18°」, or null when the station gave neither. */
internal fun briefRange(weather: BriefWeather): String? {
    if (weather.high == null && weather.low == null) return null
    fun degrees(value: Double?) = value?.let { "${it.roundToInt()}°" } ?: "—"
    return "最高 ${degrees(weather.high)}・最低 ${degrees(weather.low)}"
}

private val dateClockFormat = DateTimeFormatter.ofPattern("M/d HH:mm")

private fun alertCountText(weather: BriefWeather): String? = weather.alerts?.takeIf { it > 0 }?.let { "特報 $it 則" }

/**
 * The widget's bottom line. The reading always has its date: the widget can stay on screen for
 * days without being redrawn, so the text cannot depend on what day it is. 「觀測」 gives way to
 * the alert count, to fit the width of two cells.
 */
internal fun widgetFooter(weather: BriefWeather): String {
    val alerts = alertCountText(weather)
    val time = weather.observedAt?.inTaiwan()?.format(dateClockFormat)
    return listOfNotNull(alerts, time?.let { if (alerts == null) "$it 觀測" else it }).joinToString("・")
}

/** An overview card's status: alerts, when the reading was taken (dated unless it is from [today]), and offline data. */
internal fun overviewStatus(weather: BriefWeather, today: LocalDate): String = listOfNotNull(
    alertCountText(weather),
    weather.observedAt?.inTaiwan()?.let {
        "${it.format(if (it.toLocalDate() == today) clockFormat else dateClockFormat)} 觀測"
    },
    weather.offlineSince?.let {
        "離線，${Instant.ofEpochMilli(it).atOffset(TAIWAN_OFFSET).format(dateClockFormat)} 儲存"
    },
).joinToString("・")
