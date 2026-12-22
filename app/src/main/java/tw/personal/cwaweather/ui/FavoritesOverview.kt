package tw.personal.cwaweather.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import tw.personal.cwaweather.OverviewRow
import tw.personal.cwaweather.data.Place
import tw.personal.cwaweather.data.TAIWAN_OFFSET

/** Every favorite's current weather on one page; tapping one shows it on the main screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FavoritesOverview(
    rows: List<OverviewRow>,
    loading: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelect: (Place) -> Unit,
) {
    BackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("收藏地點") },
                    navigationIcon = {
                        IconButton(onClick = onBack) { Icon(AppIcons.Back, contentDescription = "返回") }
                    },
                    actions = {
                        IconButton(onClick = onRefresh, enabled = !loading && rows.isNotEmpty()) {
                            Icon(AppIcons.Refresh, contentDescription = "重新整理")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                )
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth()) else Spacer(Modifier.height(4.dp))
            }
        },
    ) { padding ->
        if (rows.isEmpty()) {
            Text(
                "還沒有收藏地點。在首頁按標題列的 ☆，就能把目前的地點加入收藏。",
                modifier = Modifier.padding(padding).padding(24.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(rows, key = { "${it.place.county}|${it.place.town}" }) { row ->
                OverviewCard(row, onClick = { onSelect(row.place) })
            }
            item {
                Text(
                    "只顯示即時觀測和特報，點地點可以看完整的預報。",
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun OverviewCard(row: OverviewRow, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val weather = row.weather
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceContainerLow,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(row.place.town, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(row.place.county, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                val status = when {
                    row.failed && weather == null -> "暫時無法取得"
                    weather == null -> "讀取中…"
                    else -> listOfNotNull(
                        overviewStatus(weather, LocalDate.now(TAIWAN_OFFSET)).takeIf { it.isNotEmpty() },
                        "（未更新）".takeIf { row.failed },
                    ).joinToString("")
                }
                if (status.isNotEmpty()) {
                    Text(
                        status,
                        style = MaterialTheme.typography.bodySmall,
                        color = if ((weather?.alerts ?: 0) > 0 || row.failed) colors.error else colors.onSurfaceVariant,
                    )
                }
            }
            if (weather != null) {
                WeatherIcon(weather.weather, night = weather.observedAt?.let(::isNight) ?: false, size = 32.dp)
                Column(horizontalAlignment = Alignment.End) {
                    Text(briefTemperature(weather), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Light)
                    briefRange(weather)?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
    }
}
