package tw.personal.cwaweather.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

private const val OPEN_DATA_URL = "https://opendata.cwa.gov.tw/"

/** The first run: what the key is, where to get it, and that it stays on the phone. */
@Composable
internal fun KeySetupScreen(
    message: String?,
    verifying: Boolean,
    error: String?,
    onSave: (String) -> Unit,
    onEdited: () -> Unit,
) {
    // Saveable so a rotated screen keeps what was typed.
    var text by rememberSaveable { mutableStateOf("") }
    val uriHandler = LocalUriHandler.current
    val save = { if (text.isNotBlank() && !verifying) onSave(text.trim()) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 48.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Box(
                Modifier.size(64.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Key, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(32.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("設定氣象署授權碼", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                Text(
                    message ?: "天氣資料來自中央氣象署開放平台，需要你自己的免費授權碼。",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Step(1, "登入氣象資料開放平台會員")
                Step(2, "在會員資訊複製「API 授權碼」")
                Step(3, "貼到下方並驗證")
            }
            KeyField(
                text = text,
                onChange = {
                    text = it
                    if (error != null) onEdited()
                },
                verifying = verifying,
                error = error,
                onDone = save,
            )
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(AppIcons.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Text(
                        "只存在這支手機，用 Android 金鑰庫加密，不會上傳或備份。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = save,
                enabled = text.isNotBlank() && !verifying,
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                if (verifying) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(12.dp))
                    Text("正在向氣象署確認…")
                } else {
                    Text("驗證並儲存")
                }
            }
            TextButton(
                onClick = { uriHandler.openUri(OPEN_DATA_URL) },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text("還沒有帳號？前往開放平台")
                Spacer(Modifier.size(6.dp))
                Icon(AppIcons.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun Step(number: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(28.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("$number", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Medium)
        }
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun KeyField(
    text: String,
    onChange: (String) -> Unit,
    verifying: Boolean,
    error: String?,
    onDone: () -> Unit,
) {
    var revealed by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value = text,
        onValueChange = onChange,
        label = { Text("授權碼") },
        singleLine = true,
        enabled = !verifying,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        visualTransformation = if (revealed) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        trailingIcon = {
            IconButton(onClick = { revealed = !revealed }) {
                Icon(
                    if (revealed) AppIcons.VisibilityOff else AppIcons.Visibility,
                    contentDescription = if (revealed) "隱藏授權碼" else "顯示授權碼",
                )
            }
        },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Changing a key that is already set: a dialog over the weather, which stays usable until the new key is saved. */
@Composable
internal fun ApiKeyDialog(
    verifying: Boolean,
    error: String?,
    onSave: (String) -> Unit,
    onEdited: () -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    val uriHandler = LocalUriHandler.current
    val save = { if (text.isNotBlank() && !verifying) onSave(text.trim()) }

    AlertDialog(
        onDismissRequest = { if (!verifying) onDismiss() },
        icon = { Icon(AppIcons.Key, contentDescription = null) },
        title = { Text("更換授權碼") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("已設定授權碼。輸入新的授權碼可以更換，驗證通過才會取代舊的。")
                KeyField(
                    text = text,
                    onChange = {
                        text = it
                        if (error != null) onEdited()
                    },
                    verifying = verifying,
                    error = error,
                    onDone = save,
                )
                if (verifying) Text("正在向氣象署確認…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { uriHandler.openUri(OPEN_DATA_URL) }) { Text("前往開放平台") }
            }
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank() && !verifying, onClick = save) { Text("驗證並儲存") }
        },
        dismissButton = {
            TextButton(enabled = !verifying, onClick = onDismiss) { Text("取消") }
        },
    )
}
