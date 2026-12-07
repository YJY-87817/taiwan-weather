package tw.personal.cwaweather

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import android.graphics.Color
import androidx.activity.SystemBarStyle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.core.graphics.drawable.toDrawable
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tw.personal.cwaweather.background.WeatherCheckWorker
import tw.personal.cwaweather.data.NotificationSettings
import tw.personal.cwaweather.ui.TaiwanWeatherTheme
import tw.personal.cwaweather.ui.WeatherScreen
import tw.personal.cwaweather.ui.windowBackground
import tw.personal.cwaweather.widget.WidgetUpdateWorker

class MainActivity : ComponentActivity() {
    private val viewModel: WeatherViewModel by viewModels { WeatherViewModel.Factory }
    private val locationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                viewModel.loadDeviceLocation()
            } else {
                viewModel.showMessage("沒有定位權限，請手動選擇地點；之後要用目前位置，可以到系統設定開啟這個 App 的定位權限。")
                viewModel.setShowPicker(true)
            }
        }

    /** The notification choice waiting on the permission prompt. */
    private var pendingNotifications: Pair<Boolean, String?>? = null
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val (alerts, threshold) = pendingNotifications ?: return@registerForActivityResult
            pendingNotifications = null
            if (granted) {
                viewModel.setNotifications(alerts, threshold)
            } else {
                viewModel.setShowNotificationSettings(false)
                viewModel.showMessage("沒有通知權限，所以沒有開啟通知；之後要用，可以到系統設定開啟這個 App 的通知權限。")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Puts the check back after an update or a cleared app cache, which can drop scheduled work.
        WeatherCheckWorker.schedule(this, NotificationSettings(this).anyEnabled)
        WidgetUpdateWorker.schedule(this, WidgetUpdateWorker.hasWidgets(this))
        val settings = getSharedPreferences("settings", MODE_PRIVATE)
        applyTheme(settings.getBoolean(KEY_DARK_THEME, false))

        setContent {
            // The app's own choice, made with the sun and moon button; it does not follow the system setting.
            var darkTheme by rememberSaveable { mutableStateOf(settings.getBoolean(KEY_DARK_THEME, false)) }
            TaiwanWeatherTheme(dark = darkTheme) {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                // Runs for a new ViewModel and after a key is saved, but not for a recreated activity.
                LaunchedEffect(state.startPending) {
                    if (viewModel.claimStart()) start()
                }
                WeatherScreen(
                    state = state,
                    darkTheme = darkTheme,
                    onToggleTheme = {
                        darkTheme = !darkTheme
                        settings.edit { putBoolean(KEY_DARK_THEME, darkTheme) }
                        applyTheme(darkTheme)
                    },
                    onShowPicker = viewModel::setShowPicker,
                    onRefresh = viewModel::refresh,
                    onUseDeviceLocation = ::requestDeviceLocation,
                    onSelectPlace = viewModel::selectPlace,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onAskForKey = viewModel::setAskForKey,
                    onSaveApiKey = viewModel::saveApiKey,
                    onKeyEdited = viewModel::clearKeyError,
                    loadTowns = viewModel::towns,
                    onShowNotificationSettings = viewModel::setShowNotificationSettings,
                    onChangeNotifications = ::changeNotifications,
                    onOpenOverview = viewModel::openOverview,
                    onCloseOverview = viewModel::closeOverview,
                    onRefreshOverview = viewModel::refreshOverview,
                    onSelectFromOverview = viewModel::selectFromOverview,
                )
            }
        }
    }

    /** Matches the window and the system bar icons to the theme, which may differ from the system's. */
    private fun applyTheme(dark: Boolean) {
        val bars = if (dark) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        window.setBackgroundDrawable(windowBackground(dark).toDrawable())
    }

    private fun start() {
        if (!viewModel.hasApiKey()) {
            viewModel.askForMissingKey()
            return
        }
        val saved = viewModel.savedPlace()
        if (saved != null) viewModel.selectPlace(saved) else requestDeviceLocation()
    }

    /** Turning anything on asks for the notification permission first where Android requires it. */
    private fun changeNotifications(alerts: Boolean, quakeThreshold: String?) {
        val turningOn = alerts || quakeThreshold != null
        if (turningOn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingNotifications = alerts to quakeThreshold
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        viewModel.setNotifications(alerts, quakeThreshold)
    }

    private fun requestDeviceLocation() {
        val permission = Manifest.permission.ACCESS_COARSE_LOCATION
        if (ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) {
            viewModel.loadDeviceLocation()
        } else {
            locationPermission.launch(permission)
        }
    }

    private companion object {
        const val KEY_DARK_THEME = "dark_theme"
    }
}
