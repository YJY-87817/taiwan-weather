package tw.personal.cwaweather.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import tw.personal.cwaweather.WeatherUiState
import tw.personal.cwaweather.data.CurrentWeather
import tw.personal.cwaweather.data.DailyForecast
import tw.personal.cwaweather.data.Earthquake
import tw.personal.cwaweather.data.HourlyForecast
import tw.personal.cwaweather.data.Place
import tw.personal.cwaweather.data.Rainfall
import tw.personal.cwaweather.data.SunTimes
import tw.personal.cwaweather.data.TAIWAN_OFFSET
import tw.personal.cwaweather.data.TropicalCyclone
import tw.personal.cwaweather.data.WeatherAlert
import tw.personal.cwaweather.data.inTaiwan
import tw.personal.cwaweather.data.intensityRank

internal val observedFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("M/d HH:mm")
private val timeOnlyFormat = DateTimeFormatter.ofPattern("HH:mm")
private val hourFormat = DateTimeFormatter.ofPattern("HH時")
private val dateFormat = DateTimeFormatter.ofPattern("M/d")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherScreen(
    state: WeatherUiState,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onShowPicker: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onUseDeviceLocation: () -> Unit,
    onSelectPlace: (Place) -> Unit,
    onToggleFavorite: (Place) -> Unit,
    onAskForKey: (Boolean) -> Unit,
    onSaveApiKey: (String) -> Unit,
    onKeyEdited: () -> Unit,
    loadTowns: suspend (String) -> Result<List<String>>,
    onShowNotificationSettings: (Boolean) -> Unit,
    onChangeNotifications: (alerts: Boolean, quakeThreshold: String?) -> Unit,
    onOpenOverview: () -> Unit,
    onCloseOverview: () -> Unit,
    onRefreshOverview: () -> Unit,
    onSelectFromOverview: (Place) -> Unit,
) {
    // The first run has no key, so the whole screen explains how to get one.
    if (!state.hasApiKey) {
        KeySetupScreen(
            message = state.message,
            verifying = state.verifyingKey,
            error = state.keyError,
            onSave = onSaveApiKey,
            onEdited = onKeyEdited,
        )
        return
    }

    if (state.showOverview) {
        FavoritesOverview(
            rows = state.overview,
            loading = state.overviewLoading,
            onBack = onCloseOverview,
            onRefresh = onRefreshOverview,
            onSelect = onSelectFromOverview,
        )
        return
    }

    val snapshot = state.snapshot
    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { PlaceTitle(state.place, onClick = { onShowPicker(true) }) },
                    actions = {
                        IconButton(onClick = onOpenOverview) {
                            Icon(AppIcons.List, contentDescription = "收藏地點總覽", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        state.place?.let { place ->
                            val favorite = place in state.favorites
                            IconButton(onClick = { onToggleFavorite(place) }) {
                                Icon(
                                    if (favorite) AppIcons.StarFilled else AppIcons.Star,
                                    contentDescription = if (favorite) "從收藏移除" else "加入收藏",
                                    tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        IconButton(onClick = onToggleTheme) {
                            Icon(
                                if (darkTheme) AppIcons.Sun else AppIcons.Moon,
                                contentDescription = if (darkTheme) "切換為淺色模式" else "切換為深色模式",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = onRefresh, enabled = !state.loading && state.place != null) {
                            Icon(AppIcons.Refresh, contentDescription = "重新整理")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                )
                // Data already on screen stays while it reloads; only a thin bar says so.
                if (state.loading && snapshot != null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    Spacer(Modifier.height(4.dp))
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                PlaceChips(
                    state = state,
                    onUseDeviceLocation = onUseDeviceLocation,
                    onSelectPlace = onSelectPlace,
                )
            }
            state.message?.let { message ->
                item { MessageBanner(message) }
            }
            snapshot?.offlineSince?.let { savedAt ->
                item { OfflineBanner(savedAt, onRetry = onRefresh, retrying = state.loading) }
            }
            if (snapshot == null && state.loading) {
                item { LoadingSkeleton() }
            }
            if (snapshot != null) {
                item { AlertsSection(snapshot.alerts) }
                snapshot.cyclones?.forEach { cyclone -> item { CycloneCard(cyclone, snapshot.place) } }
                val current = snapshot.current
                val hourly = snapshot.hourly
                val daily = snapshot.daily
                when {
                    current != null -> {
                        item { CurrentHero(current) }
                        item { Readings(current, rainChance = hourly?.firstOrNull()?.rainChance, rainfall = snapshot.rainfall) }
                        item { StationLine(current, snapshot.place) }
                    }
                    snapshot.currentUnavailable -> item {
                        SectionNotice("目前天氣", "即時觀測資料暫時無法取得", failed = true, onRetry = onRefresh)
                    }
                    else -> item { SectionNotice("目前天氣", "附近沒有可用的測站觀測資料") }
                }
                snapshot.sun?.let { sun -> item { SunLine(sun, snapshot.place.county) } }
                when {
                    hourly == null -> item {
                        SectionNotice("未來 3 天", "預報暫時無法取得", failed = true, onRetry = onRefresh)
                    }
                    hourly.isEmpty() -> item { SectionNotice("未來 3 天", "這個地點目前沒有預報資料") }
                    else -> item { HourlySection(hourly) }
                }
                when {
                    daily == null -> item {
                        SectionNotice("未來 1 週", "預報暫時無法取得", failed = true, onRetry = onRefresh)
                    }
                    daily.isEmpty() -> item { SectionNotice("未來 1 週", "這個地點目前沒有預報資料") }
                    else -> item { DailySection(daily) }
                }
                item { EarthquakeSection(snapshot.earthquakes, snapshot.place.county, onRetry = onRefresh) }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "資料來源：交通部中央氣象署",
                        modifier = Modifier.weight(1f).padding(start = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { onShowNotificationSettings(true) }) { Text("通知設定") }
                    TextButton(onClick = { onAskForKey(true) }) { Text("授權碼設定") }
                }
            }
        }
    }

    if (state.askForKey) {
        ApiKeyDialog(
            verifying = state.verifyingKey,
            error = state.keyError,
            onSave = onSaveApiKey,
            onEdited = onKeyEdited,
            onDismiss = { onAskForKey(false) },
        )
    }

    if (state.showNotificationSettings) {
        NotificationSettingsDialog(
            alerts = state.alertNotifications,
            quakeThreshold = state.quakeThreshold,
            place = state.lastShown,
            onChange = onChangeNotifications,
            onDismiss = { onShowNotificationSettings(false) },
        )
    }

    if (state.showPicker) {
        PlacePickerSheet(
            current = state.place.takeUnless { state.usesDeviceLocation },
            favorites = state.favorites,
            loadTowns = loadTowns,
            onDismiss = { onShowPicker(false) },
            onUseDeviceLocation = {
                onShowPicker(false)
                onUseDeviceLocation()
            },
            onSelect = {
                onShowPicker(false)
                onSelectPlace(it)
            },
            onRemoveFavorite = onToggleFavorite,
        )
    }
}

/** The app bar title, which is also the way to pick another place. */
@Composable
private fun PlaceTitle(place: Place?, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClickLabel = "更換地點", onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(AppIcons.Place, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        if (place == null) {
            Text("選擇地點", maxLines = 1)
        } else {
            Text(place.town, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Text(
                place.county,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Icon(AppIcons.ExpandMore, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun PlaceChips(
    state: WeatherUiState,
    onUseDeviceLocation: () -> Unit,
    onSelectPlace: (Place) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(
                selected = state.usesDeviceLocation,
                onClick = onUseDeviceLocation,
                label = { Text("目前位置") },
                leadingIcon = { Icon(AppIcons.MyLocation, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
            )
        }
        items(state.favorites) { place ->
            FilterChip(
                selected = !state.usesDeviceLocation && state.place == place,
                onClick = { onSelectPlace(place) },
                label = { Text(favoriteLabel(place, state.favorites)) },
            )
        }
    }
}

@Composable
private fun MessageBanner(message: String) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.errorContainer) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(AppIcons.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Offline is not an error: the data is old, not wrong, so it gets a neutral banner. */
@Composable
private fun OfflineBanner(savedAt: Long, onRetry: () -> Unit, retrying: Boolean) {
    val time = Instant.ofEpochMilli(savedAt).atOffset(TAIWAN_OFFSET)
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(AppIcons.Offline, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f)) {
                Text("目前離線", style = MaterialTheme.typography.titleSmall)
                Text(
                    "顯示 ${time.format(observedFormat)} 儲存的資料",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onRetry, enabled = !retrying) { Text("重試") }
        }
    }
}

/** Placeholder shapes where the current weather will appear, so the page does not jump when it does. */
@Composable
private fun LoadingSkeleton() {
    val block = MaterialTheme.colorScheme.surfaceContainerHighest
    val tile = MaterialTheme.colorScheme.surfaceContainer
    Column(
        Modifier.padding(horizontal = 8.dp, vertical = 16.dp).semantics { contentDescription = "正在載入" },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(160.dp, 72.dp).clip(RoundedCornerShape(16.dp)).background(block))
        Box(Modifier.size(96.dp, 20.dp).clip(RoundedCornerShape(10.dp)).background(block))
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(3) {
                Box(Modifier.weight(1f).height(72.dp).clip(RoundedCornerShape(16.dp)).background(tile))
            }
        }
    }
}

/** A section with nothing to show keeps its place and title, so a missing section is never just a gap. */
@Composable
private fun SectionNotice(title: String, text: String, failed: Boolean = false, onRetry: (() -> Unit)? = null) {
    SectionCard {
        SectionTitle(title)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                if (failed) AppIcons.Error else AppIcons.Info,
                contentDescription = null,
                tint = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (onRetry != null) OutlinedButton(onClick = onRetry) { Text("重試") }
        }
    }
}

@Composable
private fun SectionCard(
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable () -> Unit,
) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            Modifier.fillMaxWidth().padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { content() }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun AlertsSection(alerts: List<WeatherAlert>?) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    when {
        alerts == null -> MessageBanner("特報資料暫時無法取得，請留意官方資訊。")
        alerts.isEmpty() -> Text(
            "本縣市目前無天氣特報",
            modifier = Modifier.padding(horizontal = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        !expanded -> AlertBanner(alerts) { expanded = true }
        else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("天氣特報（${alerts.size}）", Modifier.weight(1f).padding(start = 4.dp))
                TextButton(onClick = { expanded = false }) { Text("收合") }
            }
            alerts.forEach { AlertCard(it) }
        }
    }
}

/** One line for all the alerts, so they do not push the weather off the first screen. */
@Composable
private fun AlertBanner(alerts: List<WeatherAlert>, onClick: () -> Unit) {
    val first = alerts.first()
    val until = first.end?.let { "至 ${it.inTaiwan().format(observedFormat)}" }
    val more = (alerts.size - 1).takeIf { it > 0 }?.let { "另有 $it 則" }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(AppIcons.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Column(Modifier.weight(1f)) {
                Text(first.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                listOfNotNull(until, more).takeIf { it.isNotEmpty() }?.let {
                    Text(it.joinToString("・"), style = MaterialTheme.typography.bodySmall)
                }
            }
            Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun AlertCard(alert: WeatherAlert) {
    var open by remember(alert) { mutableStateOf(true) }
    val notStarted = alert.start?.isAfter(OffsetDateTime.now()) == true
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (notStarted) colors.surface else colors.errorContainer,
        contentColor = if (notStarted) colors.onSurface else colors.onErrorContainer,
        border = if (notStarted) androidx.compose.foundation.BorderStroke(1.dp, colors.outlineVariant) else null,
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(AppIcons.Warning, contentDescription = null, tint = if (notStarted) colors.onSurfaceVariant else colors.error)
                Text(
                    alert.title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (alert.detail != null) {
                    IconButton(onClick = { open = !open }) {
                        Icon(if (open) AppIcons.ExpandLess else AppIcons.ExpandMore, contentDescription = if (open) "收合內容" else "展開內容")
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusChip(
                    if (notStarted) "尚未生效" else "生效中",
                    if (notStarted) colors.surfaceContainerHighest else LocalWeatherColors.current.alertChip,
                )
                Text(
                    "${alert.start?.inTaiwan()?.format(observedFormat) ?: "—"} ～ ${alert.end?.inTaiwan()?.format(observedFormat) ?: "—"}",
                    modifier = Modifier.align(Alignment.CenterVertically),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (open && alert.detail != null) {
                Text(alert.detail, style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 24.sp))
            }
        }
    }
}

@Composable
private fun StatusChip(text: String, color: Color) {
    Text(
        text,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(color).padding(horizontal = 10.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelMedium,
    )
}

@Composable
private fun CurrentHero(current: CurrentWeather) {
    val station = current.station
    val night = station.observedAt?.let(::isNight) ?: false
    Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                temperatureText(station.temperature),
                modifier = Modifier.weight(1f).semantics {
                    contentDescription = station.temperature?.let { "氣溫 ${"%.1f".format(it)} 度" } ?: "氣溫不明"
                },
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 88.sp, lineHeight = 92.sp),
                fontWeight = FontWeight.Light,
            )
            WeatherIcon(station.weather, night = night, size = 88.dp)
        }
        station.weather?.let { Text(it, style = MaterialTheme.typography.titleLarge) }
        if (station.dailyHigh != null || station.dailyLow != null) {
            val weather = LocalWeatherColors.current
            Text(
                buildAnnotatedString {
                    append("最高 ")
                    withStyle(SpanStyle(color = weather.warm, fontWeight = FontWeight.Medium)) {
                        append(station.dailyHigh?.let { "${it.roundToInt()}°" } ?: "—")
                    }
                    append("・最低 ")
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)) {
                        append(station.dailyLow?.let { "${it.roundToInt()}°" } ?: "—")
                    }
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The big reading with the tenths smaller, like 23.4°. */
private fun temperatureText(value: Double?) = buildAnnotatedString {
    if (value == null) {
        append("—")
        return@buildAnnotatedString
    }
    val text = "%.1f".format(value)
    val dot = text.indexOf('.')
    append(text.substring(0, dot))
    withStyle(SpanStyle(fontSize = 40.sp)) { append(text.substring(dot) + "°") }
}

@Composable
private fun Readings(current: CurrentWeather, rainChance: Int?, rainfall: Rainfall?) {
    val station = current.station
    var showRainfall by rememberSaveable { mutableStateOf(false) }
    val tiles: List<@Composable () -> Unit> = listOf(
        { ReadingTile(AppIcons.Humidity, "濕度", station.humidity?.roundToInt()?.toString(), "%") },
        {
            ReadingTile(AppIcons.Wind, "風", station.windSpeed?.let { "%.1f".format(it) }, "m/s") {
                val bearing = windArrowBearing(station.windSpeed, station.windDirection)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (bearing != null) {
                        Icon(AppIcons.Arrow, contentDescription = null, modifier = Modifier.size(14.dp).rotate(bearing))
                    }
                    Text(
                        windDirectionText(station.windSpeed, station.windDirection).let { if (it.length <= 2) "${it}風" else it },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        { ReadingTile(AppIcons.Umbrella, "降雨機率", rainChance?.toString(), "%") },
        {
            ReadingTile(
                AppIcons.Rain,
                "本日雨量",
                rainText(station).removeSuffix(" mm").takeUnless { it == "—" },
                if (station.precipitationTrace) "" else "mm",
                onClick = rainfall?.let { { showRainfall = !showRainfall } },
                onClickLabel = if (showRainfall) "收合累積雨量" else "展開累積雨量",
            ) {
                if (rainfall != null) {
                    Icon(
                        if (showRainfall) AppIcons.ExpandLess else AppIcons.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        },
        {
            ReadingTile(AppIcons.Sun, "紫外線", station.uvIndex?.roundToInt()?.toString(), "") {
                station.uvIndex?.let { Text(uvLevel(it), style = MaterialTheme.typography.bodySmall) }
            }
        },
        { ReadingTile(AppIcons.Gauge, "氣壓", station.pressure?.roundToInt()?.toString(), "hPa") },
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { tile -> Box(Modifier.weight(1f)) { tile() } }
            }
        }
        if (showRainfall && rainfall != null) RainfallPanel(rainfall, sameStation = rainfall.stationId == station.id)
    }
}

/** Rain over the past hours and days, opened from the day's rain tile. */
@Composable
private fun RainfallPanel(rainfall: Rainfall, sameStation: Boolean) {
    val variant = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("累積雨量", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "1 小時" to rainfall.pastHour,
                    "3 小時" to rainfall.past3Hours,
                    "24 小時" to rainfall.past24Hours,
                    "3 天" to rainfall.past3Days,
                ).forEach { (label, amount) ->
                    Column(Modifier.weight(1f)) {
                        Text("過去 $label", style = MaterialTheme.typography.bodySmall, color = variant, maxLines = 1)
                        Text(rainAmountText(amount), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    }
                }
            }
            // Another gauge's figures would not add up with the day's rain above, so it is named.
            Text(
                listOfNotNull(
                    if (sameStation) null else "${rainfall.stationName}雨量站",
                    rainfall.observedAt?.let { "${it.inTaiwan().format(timeOnlyFormat)} 觀測" },
                ).joinToString("・"),
                style = MaterialTheme.typography.bodySmall,
                color = variant,
            )
        }
    }
}

@Composable
private fun ReadingTile(
    icon: ImageVector,
    label: String,
    value: String?,
    unit: String,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    extra: (@Composable () -> Unit)? = null,
) {
    val variant = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClickLabel = onClickLabel, onClick = onClick) else Modifier)
                .heightIn(min = 96.dp)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(icon, contentDescription = null, tint = variant, modifier = Modifier.size(16.dp))
                Text(label, style = MaterialTheme.typography.bodySmall, color = variant, maxLines = 1)
            }
            Text(
                buildAnnotatedString {
                    append(value ?: "—")
                    if (value != null && unit.isNotEmpty()) {
                        withStyle(SpanStyle(fontSize = 13.sp, color = variant, fontWeight = FontWeight.Normal)) { append(" $unit") }
                    }
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            if (extra != null) {
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides variant) {
                    extra()
                }
            }
        }
    }
}

/** Where the readings come from, so a station outside the town is not taken for the town's own. */
@Composable
private fun StationLine(current: CurrentWeather, place: Place) {
    val station = current.station
    val elsewhere = station.county != place.county || station.town != place.town
    val parts = listOfNotNull(
        "${station.name}測站" + "（${station.county}${station.town}）".takeIf { elsewhere && it.length > 2 }.orEmpty(),
        current.distanceKm?.let { "距離約 ${"%.1f".format(it)} 公里" },
        station.altitude?.takeIf { elsewhere }?.let { "海拔 ${it.roundToInt()} 公尺" },
        station.observedAt?.let { "${it.inTaiwan().format(timeOnlyFormat)} 觀測" },
    )
    Text(
        parts.joinToString("・"),
        modifier = Modifier.padding(horizontal = 4.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun WeatherIcon(text: String?, night: Boolean, size: Dp = 24.dp) {
    val kind = weatherKind(text) ?: return Spacer(Modifier.size(size))
    val colors = MaterialTheme.colorScheme
    val warm = LocalWeatherColors.current.warm
    val (icon, tint) = when (kind) {
        WeatherKind.Clear -> if (night) AppIcons.Moon to colors.onSurfaceVariant else AppIcons.Sun to warm
        WeatherKind.PartlyCloudy -> if (night) AppIcons.Cloud to colors.onSurfaceVariant else AppIcons.PartlyCloudy to colors.primary
        WeatherKind.Cloudy -> AppIcons.Cloud to colors.onSurfaceVariant
        WeatherKind.Rain -> AppIcons.Rain to colors.primary
    }
    Icon(icon, contentDescription = text, tint = tint, modifier = Modifier.size(size))
}

private val HourColumn = 56.dp
private val ChartHeight = 56.dp

/** The chart and the hours share one scrolling strip, so each point sits above its own hour. */
@Composable
private fun HourlySection(hourly: List<HourlyForecast>) {
    val min = hourly.minOf { it.temperature }
    val max = hourly.maxOf { it.temperature }
    val breaks = remember(hourly) { dayBreaks(hourly.map { it.time }).toSet() }
    SectionCard(contentPadding = PaddingValues(vertical = 16.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.Bottom) {
            SectionTitle("未來 3 天", Modifier.weight(1f))
            Text(
                "${min.roundToInt()}° ～ ${max.roundToInt()}°",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
            TemperatureLine(hourly, breaks, min, max)
            Row {
                hourly.forEachIndexed { index, item ->
                    HourColumn(item, newDay = index in breaks)
                }
            }
        }
    }
}

@Composable
private fun TemperatureLine(hourly: List<HourlyForecast>, breaks: Set<Int>, min: Double, max: Double) {
    val line = MaterialTheme.colorScheme.primary
    val rule = MaterialTheme.colorScheme.outlineVariant
    val description = "氣溫趨勢圖，最低 ${min.roundToInt()} 度，最高 ${max.roundToInt()} 度"
    Canvas(
        Modifier.width(HourColumn * hourly.size).height(ChartHeight).semantics { contentDescription = description },
    ) {
        val column = HourColumn.toPx()
        val inset = 10.dp.toPx()
        val range = (max - min).coerceAtLeast(1.0)
        fun point(index: Int) = Offset(
            x = column * index + column / 2,
            y = inset + ((size.height - 2 * inset) * (1 - (hourly[index].temperature - min) / range)).toFloat(),
        )
        breaks.forEach { index ->
            val x = column * index
            drawLine(
                rule,
                Offset(x, 0f),
                Offset(x, size.height),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())),
            )
        }
        val path = Path().apply {
            hourly.indices.forEach { if (it == 0) moveTo(point(it).x, point(it).y) else lineTo(point(it).x, point(it).y) }
        }
        drawPath(path, line, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        hourly.indices.forEach { drawCircle(line, radius = 3.5.dp.toPx(), center = point(it)) }
    }
}

@Composable
private fun HourColumn(item: HourlyForecast, newDay: Boolean) {
    val time = item.time.inTaiwan()
    Column(
        Modifier.width(HourColumn),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("${item.temperature.roundToInt()}°", style = MaterialTheme.typography.titleMedium)
        WeatherIcon(item.weather, night = isNight(item.time))
        Text(
            item.rainChance?.let { "$it%" } ?: "",
            style = MaterialTheme.typography.labelMedium,
            color = LocalWeatherColors.current.rain,
        )
        Text(
            // A new day shows its date, so the strip says which day each hour belongs to.
            if (newDay) time.format(dateFormat) else time.format(hourFormat),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (newDay) FontWeight.Bold else FontWeight.Normal,
            color = if (newDay) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Each day's range drawn on one scale for the whole week, so the days can be compared at a glance. */
@Composable
private fun DailySection(daily: List<DailyForecast>) {
    val lows = daily.mapNotNull { it.low ?: it.high }
    val highs = daily.mapNotNull { it.high ?: it.low }
    val bottom = lows.minOrNull() ?: 0.0
    val top = (highs.maxOrNull() ?: 0.0).coerceAtLeast(bottom + 1)
    val today = LocalDate.now(TAIWAN_OFFSET)
    val weather = LocalWeatherColors.current
    SectionCard(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
        SectionTitle("未來 1 週")
        Column {
            daily.forEachIndexed { index, day ->
                if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(weather.track))
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Column(Modifier.width(56.dp)) {
                        Text(dayName(day.date, today), style = MaterialTheme.typography.titleSmall)
                        Text(
                            day.date.format(dateFormat),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    WeatherIcon(day.weather, night = false)
                    Text(
                        day.rainChance?.let { "$it%" } ?: "",
                        modifier = Modifier.width(40.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = weather.rain,
                    )
                    Text(
                        day.low?.let { "${it.roundToInt()}°" } ?: "—",
                        modifier = Modifier.width(32.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    )
                    RangeBar(day.low, day.high, bottom, top, Modifier.weight(1f))
                    Text(
                        day.high?.let { "${it.roundToInt()}°" } ?: "—",
                        modifier = Modifier.width(32.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun RangeBar(low: Double?, high: Double?, bottom: Double, top: Double, modifier: Modifier) {
    val weather = LocalWeatherColors.current
    val cold = MaterialTheme.colorScheme.primary
    Canvas(modifier.height(6.dp)) {
        val radius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
        drawRoundRect(weather.track, cornerRadius = radius)
        val from = low ?: high ?: return@Canvas
        val to = high ?: low ?: return@Canvas
        val start = ((from - bottom) / (top - bottom)).toFloat() * size.width
        val end = ((to - bottom) / (top - bottom)).toFloat() * size.width
        drawRoundRect(
            Brush.horizontalGradient(listOf(cold, weather.warm), startX = 0f, endX = size.width),
            topLeft = Offset(start, 0f),
            size = androidx.compose.ui.geometry.Size((end - start).coerceAtLeast(size.height), size.height),
            cornerRadius = radius,
        )
    }
}

/** The county's times, labelled as such, since a town at the county's far edge can differ by minutes. */
@Composable
private fun SunLine(sun: SunTimes, county: String) {
    Row(
        Modifier.padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(AppIcons.Sun, contentDescription = null, tint = LocalWeatherColors.current.warm, modifier = Modifier.size(16.dp))
        Text(
            "${sunText(sun)}（$county）",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val EARTHQUAKE_TITLE = "最近有感地震"

/** Reports that shook the county, newest first; one at a time opens to show the rest of the report. */
@Composable
private fun EarthquakeSection(quakes: List<Earthquake>?, county: String, onRetry: () -> Unit) {
    when {
        quakes == null -> SectionNotice(EARTHQUAKE_TITLE, "地震資料暫時無法取得", failed = true, onRetry = onRetry)
        quakes.isEmpty() -> SectionNotice(EARTHQUAKE_TITLE, "${county}近期沒有有感地震")
        else -> {
            var open by rememberSaveable { mutableStateOf<String?>(null) }
            SectionCard(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
                SectionTitle(EARTHQUAKE_TITLE)
                // Reports come out minutes after the shaking, so nobody should wait on this for a warning.
                Text(
                    "地震發生後發布的報告，不是地震速報",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column {
                    quakes.forEachIndexed { index, quake ->
                        if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(LocalWeatherColors.current.track))
                        val key = quake.time.toString()
                        EarthquakeRow(
                            quake,
                            county,
                            expanded = open == key,
                            onClick = { open = if (open == key) null else key },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EarthquakeRow(quake: Earthquake, county: String, expanded: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val intensity = quake.intensityIn(county)
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = if (expanded) "收合報告" else "展開報告", onClick = onClick)
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(quake.area, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(
                        quake.time.inTaiwan().format(observedFormat),
                        quake.magnitude?.let { "規模 %.1f".format(it) },
                    ).joinToString("・"),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            if (intensity != null) {
                StatusChip(
                    "$county $intensity",
                    // Intensity 4 and above can topple things and is worth setting apart.
                    if (intensityRank(intensity) >= 4) LocalWeatherColors.current.alertChip else colors.surfaceContainerHighest,
                )
            }
            Icon(
                if (expanded) AppIcons.ExpandLess else AppIcons.ExpandMore,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        if (expanded) EarthquakeDetail(quake)
    }
}

@Composable
private fun EarthquakeDetail(quake: Earthquake) {
    val uriHandler = LocalUriHandler.current
    val body = MaterialTheme.typography.bodyMedium
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (quake.epicenter.isNotEmpty()) Text("震央：${quake.epicenter}", style = body)
        earthquakeSizeText(quake).takeIf { it.isNotEmpty() }?.let { Text(it, style = body) }
        if (quake.intensities.isNotEmpty()) Text("各地最大震度：${intensitiesText(quake)}", style = body)
        quake.reportUrl?.let { url ->
            TextButton(
                // A phone without a browser cannot open it, which must not crash the app.
                onClick = { runCatching { uriHandler.openUri(url) } },
                contentPadding = PaddingValues(horizontal = 0.dp),
            ) { Text("在氣象署網站查看報告") }
        }
    }
}

/** Shown only while a cyclone is being tracked; its forecast opens below. */
@Composable
private fun CycloneCard(cyclone: TropicalCyclone, place: Place) {
    var open by rememberSaveable(cyclone.name, cyclone.depressionNumber) { mutableStateOf(false) }
    val latest = cyclone.latest
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.secondaryContainer,
        contentColor = colors.onSecondaryContainer,
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(AppIcons.Wind, contentDescription = null, modifier = Modifier.size(22.dp))
                Text(
                    cycloneName(cyclone),
                    modifier = Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                cycloneStrength(latest.maxWind)?.let { StatusChip(it, colors.surface) }
            }
            cyclone.distanceKm?.let {
                Text("中心距離${place.county}${place.town}約 ${"%,d".format(it.roundToInt())} 公里", style = MaterialTheme.typography.bodyLarge)
            }
            val body = MaterialTheme.typography.bodyMedium
            Text("${latest.time.inTaiwan().format(observedFormat)} 中心位置 ${positionText(latest.position)}", style = body)
            listOfNotNull(
                latest.maxWind?.let { "近中心最大風速 ${it.roundToInt()} m/s" },
                latest.maxGust?.let { "瞬間 ${it.roundToInt()} m/s" },
                latest.pressure?.let { "氣壓 ${it.roundToInt()} hPa" },
            ).takeIf { it.isNotEmpty() }?.let { Text(it.joinToString("・"), style = body) }
            latest.galeRadius?.let { Text("七級風暴風半徑 ${it.roundToInt()} 公里", style = body) }
            (cyclone.movement ?: latest.movingDirection?.let { "向${compassName(it)}移動" })?.let { Text(it, style = body) }
            if (cyclone.forecasts.isNotEmpty()) {
                TextButton(onClick = { open = !open }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                    Text(if (open) "收合預報" else "預報路徑（${cyclone.forecasts.size} 個時間點）")
                }
            }
            if (open) CycloneForecastTable(cyclone)
        }
    }
}

@Composable
private fun CycloneForecastTable(cyclone: TropicalCyclone) {
    val small = MaterialTheme.typography.bodySmall
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            listOf("時間" to 0.9f, "中心位置" to 1.6f, "風速" to 0.7f, "移動" to 1f).forEach { (title, weight) ->
                Text(title, Modifier.weight(weight), style = small, fontWeight = FontWeight.Bold)
            }
        }
        cyclone.forecasts.forEach { point ->
            Row {
                Text(point.time.inTaiwan().format(observedFormat), Modifier.weight(0.9f), style = small)
                Text(positionText(point.position), Modifier.weight(1.6f), style = small)
                Text(point.maxWind?.let { "${it.roundToInt()} m/s" } ?: "—", Modifier.weight(0.7f), style = small)
                Text(
                    listOfNotNull(
                        point.movingDirection?.let(::compassName),
                        point.movingSpeed?.let { "${it.roundToInt()} km/h" },
                    ).joinToString(" ").ifEmpty { "—" },
                    Modifier.weight(1f),
                    style = small,
                )
            }
            point.note?.let { Text(it, style = small, fontWeight = FontWeight.Medium) }
        }
        Text("預報位置有誤差，請以氣象署發布的颱風消息為準。", style = small)
    }
}
