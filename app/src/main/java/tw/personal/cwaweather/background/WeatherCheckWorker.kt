package tw.personal.cwaweather.background

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import tw.personal.cwaweather.data.BackgroundCheck
import tw.personal.cwaweather.data.CredentialStore
import tw.personal.cwaweather.data.NotificationSettings
import tw.personal.cwaweather.data.PlaceStore
import tw.personal.cwaweather.data.WeatherRepository

/** Checks the last shown place for new alerts and earthquakes, and notifies them. */
class WeatherCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        val notifier = Notifier(context)
        // Nothing is marked as notified while it could not be shown, so it is shown once allowed again.
        if (!notifier.canPost()) return Result.success()
        val credentials = CredentialStore(context)
        // A lost or missing key waits for the user to open the app and enter it.
        if (credentials.apiKey.isBlank()) return Result.success()
        val notices = BackgroundCheck(
            source = WeatherRepository.create(context, credentials),
            settings = NotificationSettings(context),
            places = PlaceStore(context),
        ).run()
        notifier.post(notices)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "weather-check"

        /**
         * Runs the check about every 15 minutes, the shortest Android allows, while anything is
         * to be notified. The system decides the exact times and may wait longer to save power.
         */
        fun schedule(context: Context, enabled: Boolean) {
            val work = WorkManager.getInstance(context)
            if (!enabled) {
                work.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<WeatherCheckWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            // KEEP, so opening the app does not push the next check further away.
            work.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
