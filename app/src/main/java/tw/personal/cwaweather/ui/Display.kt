package tw.personal.cwaweather.ui

import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import tw.personal.cwaweather.data.Earthquake
import tw.personal.cwaweather.data.Place
import tw.personal.cwaweather.data.RainAmount
import tw.personal.cwaweather.data.Station
import tw.personal.cwaweather.data.SunTimes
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
