package tw.personal.cwaweather.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import tw.personal.cwaweather.data.BriefWeatherSource
import tw.personal.cwaweather.data.CredentialStore
import tw.personal.cwaweather.data.PlaceStore
import tw.personal.cwaweather.data.WeatherRepository
import tw.personal.cwaweather.data.WidgetStore

/** Reads the current weather for the widget and redraws it. */
class WidgetUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        val credentials = CredentialStore(context)
        // A lost or missing key waits for the user to open the app and enter it.
        if (credentials.apiKey.isNotBlank()) {
            refreshWidgetData(WeatherRepository.create(context, credentials), PlaceStore(context), WidgetStore(context))
        }
        WeatherWidget().updateAll(context)
        return Result.success()
    }

    companion object {
        private const val PERIODIC_NAME = "widget-refresh"
        private const val NOW_NAME = "widget-refresh-now"

        private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        /** Every 30 minutes while a widget is on the home screen; the system picks the exact times. */
        fun schedule(context: Context, enabled: Boolean) {
            val work = WorkManager.getInstance(context)
            if (!enabled) {
                work.cancelUniqueWork(PERIODIC_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<WidgetUpdateWorker>(30, TimeUnit.MINUTES)
                .setConstraints(network)
                .build()
            // KEEP, so opening the app does not push the next refresh further away.
            work.enqueueUniquePeriodicWork(PERIODIC_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        /** Fills a newly placed widget without waiting half an hour. */
        fun refreshNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<WidgetUpdateWorker>().setConstraints(network).build()
            WorkManager.getInstance(context).enqueueUniqueWork(NOW_NAME, ExistingWorkPolicy.REPLACE, request)
        }

        fun hasWidgets(context: Context): Boolean =
            AppWidgetManager.getInstance(context)
                ?.getAppWidgetIds(ComponentName(context, WeatherWidgetReceiver::class.java))
                ?.isNotEmpty() == true
    }
}

/**
 * Saves the current weather at the place the app last showed. A failed read keeps what was
 * saved, whose observation time on the widget then shows how old it is.
 */
internal suspend fun refreshWidgetData(source: BriefWeatherSource, places: PlaceStore, store: WidgetStore) {
    val place = places.lastShown ?: return
    try {
        store.save(source.briefWeather(place, refresh = false))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Tried again at the next refresh.
    }
}
