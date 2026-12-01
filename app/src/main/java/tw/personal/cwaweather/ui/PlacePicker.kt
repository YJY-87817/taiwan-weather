package tw.personal.cwaweather.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.rememberPlatformOverscrollFactory
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tw.personal.cwaweather.data.Place

/** Counties grouped the way people in Taiwan think of them, which is quicker to scan than one long list. */
internal val countyRegions = listOf(
    "北部" to listOf("基隆市", "臺北市", "新北市", "桃園市", "新竹市", "新竹縣", "宜蘭縣"),
    "中部" to listOf("苗栗縣", "臺中市", "彰化縣", "南投縣", "雲林縣"),
    "南部" to listOf("嘉義市", "嘉義縣", "臺南市", "高雄市", "屏東縣"),
    "東部" to listOf("花蓮縣", "臺東縣"),
    "離島" to listOf("澎湖縣", "金門縣", "連江縣"),
)

/** Matches 台 and 臺 alike, since people type either. */
internal fun String.matchesQuery(query: String): Boolean =
    query.isBlank() || replace('台', '臺').contains(query.trim().replace('台', '臺'))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlacePickerSheet(
    current: Place?,
    favorites: List<Place>,
    loadTowns: suspend (String) -> Result<List<String>>,
    onDismiss: () -> Unit,
    onUseDeviceLocation: () -> Unit,
    onSelect: (Place) -> Unit,
    onRemoveFavorite: (Place) -> Unit,
) {
    var county by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable(county) { mutableStateOf("") }
    var towns by remember { mutableStateOf<List<String>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }

    LaunchedEffect(county, attempt) {
        val selected = county ?: return@LaunchedEffect
        towns = null
        failed = false
        loadTowns(selected).onSuccess { towns = it }.onFailure { failed = true }
    }

    // Flicking the list up at the sheet's top edge stretched the whole sheet, which shook the title
    // and search box. The sheet gets no stretch; the list inside keeps the platform's own.
    val listOverscroll = rememberPlatformOverscrollFactory()
    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            CompositionLocalProvider(LocalOverscrollFactory provides listOverscroll) {
                PickerContent(
                    county = county,
                    onCounty = { county = it },
                    query = query,
                    onQuery = { query = it },
                    towns = towns,
                    failed = failed,
                    onRetry = { attempt++ },
                    current = current,
                    favorites = favorites,
                    onUseDeviceLocation = onUseDeviceLocation,
                    onSelect = onSelect,
                    onRemoveFavorite = onRemoveFavorite,
                )
            }
        }
    }
}

@Composable
private fun PickerContent(
    county: String?,
    onCounty: (String?) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    towns: List<String>?,
    failed: Boolean,
    onRetry: () -> Unit,
    current: Place?,
    favorites: List<Place>,
    onUseDeviceLocation: () -> Unit,
    onSelect: (Place) -> Unit,
    onRemoveFavorite: (Place) -> Unit,
) {
    run {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f)) {
            val selected = county
            if (selected == null) {
                Text(
                    "選擇地點",
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp).semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                )
            } else {
                Row(
                    Modifier.padding(start = 8.dp, end = 24.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { onCounty(null) }) { Icon(AppIcons.Back, contentDescription = "返回縣市") }
                    Text(
                        selected,
                        modifier = Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    towns?.let {
                        Text("${it.size} 個鄉鎮市區", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            TextField(
                value = query,
                onValueChange = onQuery,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                placeholder = { Text(if (selected == null) "搜尋縣市" else "搜尋鄉鎮市區") },
                leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
            )

            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)) {
                if (selected == null) {
                    if (query.isBlank()) {
                        item {
                            TextButton(
                                onClick = onUseDeviceLocation,
                                modifier = Modifier.fillMaxWidth().height(56.dp),
                                contentPadding = PaddingValues(horizontal = 24.dp),
                            ) {
                                Icon(AppIcons.MyLocation, contentDescription = null)
                                Spacer(Modifier.size(16.dp))
                                Text("使用目前位置", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                    val shownFavorites = favorites.filter { it.town.matchesQuery(query) || it.county.matchesQuery(query) }
                    if (shownFavorites.isNotEmpty()) {
                        item { GroupLabel("收藏") }
                        items(shownFavorites, key = { "${it.county}|${it.town}" }) { place ->
                            FavoriteRow(place, onSelect = { onSelect(place) }, onRemove = { onRemoveFavorite(place) })
                        }
                        item { HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) }
                    }
                    countyRegions.forEach { (region, counties) ->
                        val shown = counties.filter { it.matchesQuery(query) }
                        if (shown.isNotEmpty()) {
                            item(key = region) {
                                GroupLabel(region)
                                ChoiceGrid(shown, selected = current?.county) { onCounty(it) }
                            }
                        }
                    }
                } else {
                    when {
                        failed -> item {
                            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("鄉鎮清單讀取失敗，請確認網路與授權碼。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                TextButton(onClick = onRetry) { Text("重試") }
                            }
                        }
                        towns == null -> item {
                            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                        else -> item {
                            val shown = towns.orEmpty().filter { it.matchesQuery(query) }
                            ChoiceGrid(
                                shown,
                                selected = current?.takeIf { it.county == selected }?.town,
                            ) { onSelect(Place(selected, it)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupLabel(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 8.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun FavoriteRow(place: Place, onSelect: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = onSelect,
            modifier = Modifier.weight(1f).height(56.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) {
            Icon(AppIcons.StarFilled, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.size(16.dp))
            Text(place.town, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.size(8.dp))
            Text(place.county, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onRemove) {
            Icon(AppIcons.Close, contentDescription = "從收藏移除${place.town}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Three choices to a row; the current one is filled in. */
@Composable
private fun ChoiceGrid(choices: List<String>, selected: String?, onClick: (String) -> Unit) {
    Column(
        Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        choices.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { choice ->
                    val on = choice == selected
                    Surface(
                        onClick = { onClick(choice) },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        contentColor = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        border = if (on) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                choice,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (on) FontWeight.Medium else FontWeight.Normal,
                                maxLines = 1,
                            )
                        }
                    }
                }
                // Keep a short last row's cells the same width as the rows above.
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
