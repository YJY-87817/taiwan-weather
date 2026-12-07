package tw.personal.cwaweather.data

import android.content.Context
import java.io.File
import java.io.IOException

data class RainGauge(val id: String, val position: Coordinates)

/** A kept gauge list and when it was downloaded, in epoch millis. */
data class KeptRainGauges(val savedAt: Long, val gauges: List<RainGauge>)

/**
 * Keeps the rain gauge list, which only comes as a download of every gauge's readings (about
 * 1.15 MB). Gauges rarely move, so it is kept in its own file and not in the response cache,
 * which deletes anything older than a day.
 */
class RainGaugeStore(private val file: File) {
    constructor(context: Context) : this(File(context.filesDir, "rain-gauges.txt"))

    /** Null when none is kept or the file cannot be read. */
    fun read(): KeptRainGauges? = runCatching {
        if (!file.exists()) return null
        val lines = file.readLines()
        val savedAt = lines.firstOrNull()?.toLongOrNull() ?: return null
        val gauges = lines.drop(1).mapNotNull { line ->
            val parts = line.split(SEPARATOR)
            val latitude = parts.getOrNull(1)?.toDoubleOrNull() ?: return@mapNotNull null
            val longitude = parts.getOrNull(2)?.toDoubleOrNull() ?: return@mapNotNull null
            RainGauge(parts[0], Coordinates(latitude, longitude))
        }
        KeptRainGauges(savedAt, gauges).takeIf { gauges.isNotEmpty() }
    }.getOrNull()

    fun save(kept: KeptRainGauges) {
        file.parentFile?.mkdirs()
        val temporary = File(file.path + ".tmp")
        temporary.writeText(
            buildString {
                appendLine(kept.savedAt)
                kept.gauges.forEach { appendLine("${it.id}$SEPARATOR${it.position.latitude}$SEPARATOR${it.position.longitude}") }
            },
        )
        if (!temporary.renameTo(file)) {
            temporary.delete()
            throw IOException("Could not replace ${file.name}")
        }
    }

    private companion object {
        const val SEPARATOR = ","
    }
}
