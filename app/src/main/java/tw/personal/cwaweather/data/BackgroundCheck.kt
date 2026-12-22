package tw.personal.cwaweather.data

import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException

enum class NoticeChannel { Alerts, Earthquakes }

/** One notification to post. A notice with the same [key] replaces the earlier one. */
data class Notice(val key: String, val channel: NoticeChannel, val title: String, val text: String)

/**
 * Works out what to notify for the place the app last showed. New alerts, and alerts extended or
 * reworded since they were notified, are notified; so are earthquakes that shook the county at
 * or above the chosen intensity in the past day. Each part that cannot be read is skipped and tried next time.
 */
class BackgroundCheck(
    private val source: WarningSource,
    private val settings: NotificationSettings,
    private val places: PlaceStore,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    suspend fun run(): List<Notice> {
        val county = places.lastShown?.county ?: return emptyList()
        return alertNotices(county) + earthquakeNotices(county)
    }

    private suspend fun alertNotices(county: String): List<Notice> {
        if (!settings.alertsEnabled) return emptyList()
        val alerts = attempt { source.alerts(county) } ?: return emptyList()
        val notified = settings.notifiedAlerts
        val notices = alerts.mapNotNull { alert ->
            val key = alertKey(county, alert)
            if (key in notified) return@mapNotNull null
            // The same alert notified before under another key has been extended or reworded.
            val updated = notified.any { it.startsWith(alertPrefix(county, alert)) }
            Notice(
                key = alertPrefix(county, alert),
                channel = NoticeChannel.Alerts,
                title = "$county${alert.title}" + if (updated) "（更新）" else "",
                text = alert.end?.let { "有效至 ${it.inTaiwan().format(timeFormat)}" } ?: "點開查看內容",
            )
        }
        // Only alerts still in force are kept, so the set does not grow and an alert issued again later is
        // new. Another county's stay until they end, so going back to that county does not repeat them.
        val elsewhere = notified.filter { !it.startsWith("alert|$county|") && !hasEnded(it) }
        settings.notifiedAlerts = alerts.map { alertKey(county, it) }.toSet() + elsewhere
        return notices
    }

    private suspend fun earthquakeNotices(county: String): List<Notice> {
        val threshold = settings.quakeThreshold ?: return emptyList()
        val quakes = attempt { source.earthquakes(county) } ?: return emptyList()
        // The lists go back weeks, and the county or the threshold can have changed since the last check.
        val cutoff = clock() - QUAKE_MAX_AGE_MILLIS
        val since = maxOf(settings.quakesSinceMillis, cutoff)
        // Remembered one by one, since a report can come out after that of a later earthquake.
        val notified = settings.notifiedQuakes
        val strongEnough = quakes.filter { quake ->
            val intensity = quake.intensityIn(county) ?: return@filter false
            quake.time.toInstant().toEpochMilli() > since &&
                quakeKey(quake) !in notified &&
                intensityRank(intensity) >= intensityRank(threshold)
        }
        val recent = notified.filter { key ->
            runCatching { Instant.parse(key.removePrefix(QUAKE_PREFIX)).toEpochMilli() > cutoff }.getOrDefault(false)
        }
        settings.notifiedQuakes = strongEnough.map(::quakeKey).toSet() + recent
        return strongEnough.map { quake ->
            Notice(
                key = quakeKey(quake),
                channel = NoticeChannel.Earthquakes,
                title = "地震：$county 震度 ${quake.intensityIn(county)}",
                text = listOfNotNull(
                    quake.time.inTaiwan().format(timeFormat),
                    quake.area,
                    quake.magnitude?.let { "規模 %.1f".format(it) },
                ).joinToString("・"),
            )
        }
    }

    private suspend fun <T> attempt(load: suspend () -> T): T? = try {
        load()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun alertPrefix(county: String, alert: WeatherAlert) = "alert|$county|${alert.title}|${alert.start}|"

    /** Changes when the alert is extended or its text changes, so the new version is notified. */
    private fun alertKey(county: String, alert: WeatherAlert) =
        alertPrefix(county, alert) + "${alert.end}|${alert.detail?.hashCode()}"

    /** Whether the alert behind a kept [alertKey] is over; one without an end time is not. */
    private fun hasEnded(key: String): Boolean {
        val end = runCatching { OffsetDateTime.parse(key.split("|")[4]) }.getOrNull() ?: return false
        return end.toInstant().toEpochMilli() <= clock()
    }

    private fun quakeKey(quake: Earthquake) = "$QUAKE_PREFIX${quake.time.toInstant()}"

    private companion object {
        const val QUAKE_PREFIX = "quake|"

        /** Long enough for a phone that was offline overnight, short enough not to be old news. */
        const val QUAKE_MAX_AGE_MILLIS = 24L * 60 * 60 * 1000
        val timeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("M/d HH:mm")
    }
}
