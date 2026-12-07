package tw.personal.cwaweather.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * What the user wants to be notified about, and what has been notified already, so each alert
 * version and each earthquake is notified once.
 */
class NotificationSettings(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences("notifications", Context.MODE_PRIVATE))

    var alertsEnabled: Boolean
        get() = prefs.getBoolean(KEY_ALERTS, false)
        set(value) = prefs.edit { putBoolean(KEY_ALERTS, value) }

    /** The weakest intensity in the county worth a notification, one of [QUAKE_THRESHOLDS], or null for none. */
    val quakeThreshold: String?
        get() = prefs.getString(KEY_QUAKE_THRESHOLD, null)?.takeIf { it in QUAKE_THRESHOLDS }

    /**
     * Earthquakes before [nowMillis] are not notified when the notification is first turned on,
     * since they happened before anyone asked to hear about them.
     */
    fun setQuakeThreshold(threshold: String?, nowMillis: Long) {
        require(threshold == null || threshold in QUAKE_THRESHOLDS)
        val wasOff = quakeThreshold == null
        prefs.edit {
            putString(KEY_QUAKE_THRESHOLD, threshold)
            if (wasOff && threshold != null) putLong(KEY_LAST_QUAKE, nowMillis)
        }
    }

    val anyEnabled: Boolean get() = alertsEnabled || quakeThreshold != null

    /** Keys of the alert versions already notified; only those still in force are kept. */
    var notifiedAlerts: Set<String>
        get() = prefs.getStringSet(KEY_NOTIFIED_ALERTS, null).orEmpty().toSet()
        set(value) = prefs.edit { putStringSet(KEY_NOTIFIED_ALERTS, value) }

    /** Epoch millis of the latest earthquake notified, or of when the notification was turned on. */
    var lastQuakeMillis: Long
        get() = prefs.getLong(KEY_LAST_QUAKE, 0)
        set(value) = prefs.edit { putLong(KEY_LAST_QUAKE, value) }

    companion object {
        val QUAKE_THRESHOLDS = listOf("3級", "4級", "5弱")

        private const val KEY_ALERTS = "alerts_enabled"
        private const val KEY_QUAKE_THRESHOLD = "quake_threshold"
        private const val KEY_NOTIFIED_ALERTS = "notified_alerts"
        private const val KEY_LAST_QUAKE = "last_quake_millis"
    }
}
