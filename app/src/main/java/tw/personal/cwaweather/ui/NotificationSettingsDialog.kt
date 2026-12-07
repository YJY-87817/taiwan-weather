package tw.personal.cwaweather.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import tw.personal.cwaweather.data.NotificationSettings
import tw.personal.cwaweather.data.Place

/** Each change applies at once; there is nothing to save. */
@Composable
internal fun NotificationSettingsDialog(
    alerts: Boolean,
    quakeThreshold: String?,
    place: Place?,
    onChange: (alerts: Boolean, quakeThreshold: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val variant = MaterialTheme.colorScheme.onSurfaceVariant
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.Bell, contentDescription = null) },
        title = { Text("通知設定") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    place?.let { "通知 App 最後顯示的地點：${it.county}${it.town}。換地點後，打開 App 看一次那個地點就會改通知那裡。" }
                        ?: "App 顯示過天氣之後，才會知道要通知哪裡。",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(value = alerts, role = Role.Switch, onValueChange = { onChange(it, quakeThreshold) }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("天氣特報", style = MaterialTheme.typography.titleSmall)
                        Text("所在縣市有新的特報，或特報延長、更新時", style = MaterialTheme.typography.bodySmall, color = variant)
                    }
                    Switch(checked = alerts, onCheckedChange = null)
                }
                Column(Modifier.selectableGroup()) {
                    Text("地震報告", style = MaterialTheme.typography.titleSmall)
                    Text("所在縣市的震度達到門檻時", style = MaterialTheme.typography.bodySmall, color = variant)
                    (listOf(null) + NotificationSettings.QUAKE_THRESHOLDS).forEach { option ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 40.dp)
                                .selectable(
                                    selected = option == quakeThreshold,
                                    role = Role.RadioButton,
                                    onClick = { onChange(alerts, option) },
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = option == quakeThreshold, onClick = null)
                            Text(option?.let { "${it}以上" } ?: "關閉", Modifier.padding(start = 12.dp))
                        }
                    }
                }
                // Background work runs when the system allows, so nobody should rely on it for a warning.
                Text(
                    "背景大約每 15 分鐘以上檢查一次，省電模式下可能更久，所以通知可能比氣象署發布晚，不是即時警報，也不是地震速報。" +
                        "開啟地震通知後，每次檢查約多用 43 KB 流量。",
                    style = MaterialTheme.typography.bodySmall,
                    color = variant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } },
    )
}
