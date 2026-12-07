package tw.personal.cwaweather

import androidx.glance.appwidget.updateAll
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException
import tw.personal.cwaweather.background.WeatherCheckWorker
import tw.personal.cwaweather.data.BriefWeather
import tw.personal.cwaweather.data.CredentialStore
import tw.personal.cwaweather.data.FusedLocationProvider
import tw.personal.cwaweather.data.KeyStorageException
import tw.personal.cwaweather.data.LocationProvider
import tw.personal.cwaweather.data.LocationUnavailableException
import tw.personal.cwaweather.data.NotificationSettings
import tw.personal.cwaweather.data.OutsideTaiwanException
import tw.personal.cwaweather.data.Place
import tw.personal.cwaweather.data.PlaceStore
import tw.personal.cwaweather.data.WeatherRepository
import tw.personal.cwaweather.data.WeatherSnapshot
import tw.personal.cwaweather.data.WeatherSource
import tw.personal.cwaweather.data.WidgetStore
import tw.personal.cwaweather.data.briefWeatherFrom
import tw.personal.cwaweather.widget.WeatherWidget

/** One favorite on the overview page. [weather] stays from an earlier read when a new one fails. */
data class OverviewRow(val place: Place, val weather: BriefWeather? = null, val failed: Boolean = false)

data class WeatherUiState(
    val loading: Boolean = false,
    val place: Place? = null,
    val usesDeviceLocation: Boolean = false,
    val snapshot: WeatherSnapshot? = null,
    val favorites: List<Place> = emptyList(),
    val message: String? = null,
    val askForKey: Boolean = false,
    val hasApiKey: Boolean = false,
    val verifyingKey: Boolean = false,
    val keyError: String? = null,
    val showPicker: Boolean = false,
    /** The activity owes a first load: on a new ViewModel, and again after a newly saved key. */
    val startPending: Boolean = true,
    val alertNotifications: Boolean = false,
    /** The weakest intensity in the county that is notified, or null for no earthquake notifications. */
    val quakeThreshold: String? = null,
    val showNotificationSettings: Boolean = false,
    /** The place background checks are for: the one the app last showed. */
    val lastShown: Place? = null,
    val showOverview: Boolean = false,
    val overview: List<OverviewRow> = emptyList(),
    val overviewLoading: Boolean = false,
)

class WeatherViewModel(
    private val credentials: CredentialStore,
    private val repository: WeatherSource,
    private val places: PlaceStore,
    private val locationProvider: LocationProvider,
    private val notifications: NotificationSettings,
    /** Starts the background check when anything is to be notified, and stops it when nothing is. */
    private val scheduleChecks: (enabled: Boolean) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Hands each loaded screen to the home screen widget, which then needs no request of its own. */
    private val publishWidget: suspend (WeatherSnapshot) -> Unit = {},
    /** Outlives a recreated activity and a killed process, which the permission prompt can cause. */
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val state = MutableStateFlow(
        WeatherUiState(
            favorites = places.favorites,
            hasApiKey = credentials.apiKey.isNotBlank(),
            alertNotifications = notifications.alertsEnabled,
            quakeThreshold = notifications.quakeThreshold,
            lastShown = places.lastShown,
        ),
    )
    private var loadJob: Job? = null
    private var overviewJob: Job? = null

    /** What the screen showed after the last load that worked, to go back to when a later one fails. */
    private var lastLoaded: WeatherUiState? = null

    val uiState: StateFlow<WeatherUiState> = state

    /**
     * True the first time it is called on this ViewModel, and again after each newly saved key.
     * A recreated activity keeps the ViewModel and must not reload, but a new process (after the
     * system killed the old one) gets a new ViewModel and still needs its first load.
     */
    fun claimStart(): Boolean = state.getAndUpdate { it.copy(startPending = false) }.startPending

    fun hasApiKey(): Boolean = credentials.apiKey.isNotBlank()

    /** Opens the key prompt at start, saying so if a stored code could no longer be read. */
    fun askForMissingKey() {
        showMessage(
            if (credentials.takeLostKeyNotice()) {
                "儲存的授權碼無法讀取，請重新輸入。"
            } else {
                "需要氣象署授權碼才能取得天氣資料。"
            },
        )
        setAskForKey(true)
    }

    fun setAskForKey(ask: Boolean) = state.update { it.copy(askForKey = ask, keyError = null) }

    fun clearKeyError() = state.update { it.copy(keyError = null) }

    fun setShowPicker(show: Boolean) = state.update { it.copy(showPicker = show) }

    fun openOverview() {
        state.update { it.copy(showOverview = true) }
        loadOverview(refresh = false)
    }

    fun closeOverview() {
        overviewJob?.cancel()
        state.update { it.copy(showOverview = false, overviewLoading = false) }
    }

    fun refreshOverview() = loadOverview(refresh = true)

    fun selectFromOverview(place: Place) {
        closeOverview()
        selectPlace(place)
    }

    /**
     * Reads the favorites one after another, so the first download of the country's observation
     * lists is shared by the rest. On refresh only the first asks CWA again; the others then
     * reuse what it just downloaded.
     */
    private fun loadOverview(refresh: Boolean) {
        overviewJob?.cancel()
        val favorites = places.favorites
        state.update { current ->
            current.copy(
                overviewLoading = favorites.isNotEmpty(),
                overview = favorites.map { place ->
                    current.overview.firstOrNull { it.place == place }?.copy(failed = false) ?: OverviewRow(place)
                },
            )
        }
        overviewJob = viewModelScope.launch {
            favorites.forEachIndexed { index, place ->
                val weather = try {
                    repository.briefWeather(place, refresh = refresh && index == 0)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
                state.update { current ->
                    current.copy(
                        overview = current.overview.map { row ->
                            when {
                                row.place != place -> row
                                weather != null -> OverviewRow(place, weather)
                                else -> row.copy(failed = true)
                            }
                        },
                    )
                }
            }
            state.update { it.copy(overviewLoading = false) }
        }
    }

    fun setShowNotificationSettings(show: Boolean) = state.update { it.copy(showNotificationSettings = show) }

    /**
     * Keeps a notification choice while the permission prompt is open. The activity can be
     * recreated meanwhile (the screen rotated, or the process ended), so it is not kept there.
     */
    fun holdNotificationsForPermission(alerts: Boolean, quakeThreshold: String?) {
        savedState[KEY_PENDING] = true
        savedState[KEY_PENDING_ALERTS] = alerts
        savedState[KEY_PENDING_THRESHOLD] = quakeThreshold
    }

    /** Applies the held choice if the permission was granted, and drops it either way. */
    fun notificationPermissionResult(granted: Boolean) {
        if (savedState.get<Boolean>(KEY_PENDING) != true) return
        val alerts = savedState.get<Boolean>(KEY_PENDING_ALERTS) ?: false
        val threshold = savedState.get<String>(KEY_PENDING_THRESHOLD)
        savedState.remove<Boolean>(KEY_PENDING)
        savedState.remove<Boolean>(KEY_PENDING_ALERTS)
        savedState.remove<String>(KEY_PENDING_THRESHOLD)
        if (granted) {
            setNotifications(alerts, threshold)
        } else {
            setShowNotificationSettings(false)
            showMessage("沒有通知權限，所以沒有開啟通知；之後要用，可以到系統設定開啟這個 App 的通知權限。")
        }
    }

    /** Callers must already hold the notification permission when turning anything on. */
    fun setNotifications(alerts: Boolean, quakeThreshold: String?) {
        notifications.alertsEnabled = alerts
        notifications.setQuakeThreshold(quakeThreshold, clock())
        state.update { it.copy(alertNotifications = alerts, quakeThreshold = quakeThreshold) }
        scheduleChecks(notifications.anyEnabled)
    }

    /**
     * Saves the key only after CWA accepts it. The check outlives a recreated activity, and its
     * outcome is reported through [WeatherUiState.verifyingKey] and [WeatherUiState.keyError].
     * A saved key sets [WeatherUiState.startPending] so the activity loads with it.
     */
    fun saveApiKey(candidate: String) {
        if (state.value.verifyingKey) return
        state.update { it.copy(verifyingKey = true, keyError = null) }
        viewModelScope.launch {
            val error = verifyKey(candidate)
            if (error != null) {
                state.update { it.copy(verifyingKey = false, keyError = error) }
                return@launch
            }
            try {
                credentials.save(candidate)
            } catch (e: KeyStorageException) {
                state.update { it.copy(verifyingKey = false, keyError = "這支手機無法加密儲存授權碼，所以沒有儲存。") }
                return@launch
            }
            state.update {
                it.copy(
                    verifyingKey = false,
                    askForKey = false,
                    hasApiKey = true,
                    message = null,
                    startPending = true,
                )
            }
        }
    }

    /** Returns an error message, or null when CWA accepts the key. */
    private suspend fun verifyKey(candidate: String): String? = try {
        repository.verifyKey(candidate)
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        if (e.code() == 401 || e.code() == 403) {
            "氣象署不接受這組授權碼，請確認後再輸入。"
        } else {
            "氣象署服務回應錯誤（HTTP ${e.code()}），請稍後再試。"
        }
    } catch (e: IOException) {
        "無法連線到氣象署，暫時無法確認授權碼，請確認網路後再試。"
    } catch (e: Exception) {
        // For example a reply that is not the expected JSON. It must not crash the app.
        "氣象署回應的內容無法讀取（${e.javaClass.simpleName}），請稍後再試。"
    }

    fun savedPlace(): Place? = places.selected

    fun showMessage(message: String) = state.update { it.copy(loading = false, message = message) }

    fun refresh() {
        val current = state.value
        when {
            // Asked for by the user, so it does not settle for data saved moments ago.
            current.usesDeviceLocation -> loadDevice(refresh = true)
            current.place != null -> loadPlace(current.place, refresh = true)
        }
    }

    fun selectPlace(place: Place) = loadPlace(place, refresh = false)

    fun loadDeviceLocation() = loadDevice(refresh = false)

    private fun loadPlace(place: Place, refresh: Boolean) {
        launchLoad(place, usesDeviceLocation = false) {
            // Remembered only once it loads, so a failure keeps the previous choice.
            repository.loadForPlace(place, refresh).also { places.selected = place }
        }
    }

    private fun loadDevice(refresh: Boolean) {
        launchLoad(state.value.place, usesDeviceLocation = true) {
            val location = locationProvider.current()
            // Forget the chosen place only after the device location worked.
            repository.loadAtCoordinates(location.latitude, location.longitude, refresh)
                .also { places.selected = null }
        }
    }

    fun toggleFavorite(place: Place) {
        val favorites = places.favorites
        val updated = if (place in favorites) favorites - place else favorites + place
        places.favorites = updated
        state.update { it.copy(favorites = updated) }
    }

    suspend fun towns(county: String): Result<List<String>> = try {
        Result.success(repository.towns(county))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun launchLoad(
        shownPlace: Place?,
        usesDeviceLocation: Boolean,
        load: suspend () -> WeatherSnapshot,
    ) {
        loadJob?.cancel()
        state.update {
            it.copy(
                loading = true,
                place = shownPlace,
                usesDeviceLocation = usesDeviceLocation,
                // Another place's data must not stay on screen under the new title.
                snapshot = it.snapshot.takeIf { old -> old?.place == shownPlace },
                message = null,
            )
        }
        loadJob = viewModelScope.launch {
            try {
                val snapshot = load()
                places.lastShown = snapshot.place
                state.update {
                    it.copy(loading = false, place = snapshot.place, snapshot = snapshot, lastShown = snapshot.place)
                }
                lastLoaded = state.value
                try {
                    publishWidget(snapshot)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // The widget keeps what it had; the screen has what matters.
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Go back to what was on screen, so the title, the selected chip and what "refresh"
                // reloads all agree with the data shown. With nothing loaded yet, the attempted
                // place stays so that it can be retried.
                lastLoaded?.let { loaded ->
                    state.update {
                        it.copy(
                            place = loaded.place,
                            usesDeviceLocation = loaded.usesDeviceLocation,
                            snapshot = loaded.snapshot,
                        )
                    }
                }
                showMessage(describe(e))
                if (e is HttpException && (e.code() == 401 || e.code() == 403)) setAskForKey(true)
            }
        }
    }

    private fun describe(error: Exception): String = when (error) {
        is OutsideTaiwanException -> "目前位置不在臺灣測站範圍內，請手動選擇地點。"
        is LocationUnavailableException -> "暫時無法取得位置，請確認已開啟定位，或手動選擇地點。"
        is HttpException -> when (error.code()) {
            401, 403 -> "授權碼無效或已失效，請重新輸入。"
            else -> "氣象署服務回應錯誤（HTTP ${error.code()}），請稍後再試。"
        }
        is IOException -> "無法連線到氣象署，這個地點也沒有可用的已儲存資料。"
        else -> "資料讀取失敗（${error.javaClass.simpleName}），請稍後再試。"
    }

    companion object {
        private const val KEY_PENDING = "pending_notifications"
        private const val KEY_PENDING_ALERTS = "pending_alerts"
        private const val KEY_PENDING_THRESHOLD = "pending_quake_threshold"

        val Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(this[APPLICATION_KEY])
                val credentials = CredentialStore(application)
                WeatherViewModel(
                    credentials = credentials,
                    repository = WeatherRepository.create(application, credentials),
                    places = PlaceStore(application),
                    locationProvider = FusedLocationProvider(application),
                    notifications = NotificationSettings(application),
                    scheduleChecks = { enabled -> WeatherCheckWorker.schedule(application, enabled) },
                    publishWidget = { snapshot ->
                        briefWeatherFrom(snapshot)?.let { weather ->
                            WidgetStore(application).save(weather)
                            WeatherWidget().updateAll(application)
                        }
                    },
                    savedState = createSavedStateHandle(),
                )
            }
        }
    }
}
