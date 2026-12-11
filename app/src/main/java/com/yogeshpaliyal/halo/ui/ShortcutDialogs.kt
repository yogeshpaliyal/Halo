package com.yogeshpaliyal.halo.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.yogeshpaliyal.halo.R
import com.yogeshpaliyal.halo.data.Shortcut
import com.yogeshpaliyal.halo.data.Shortcuts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A row at the top of the favourites picker: "New folder", "Add a link", "Add an app shortcut". */
@Composable
fun PickerActionRow(icon: Painter, title: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.4f)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun AddLinkRow(enabled: Boolean, onClick: () -> Unit) = PickerActionRow(
    painterResource(R.drawable.ic_link_24),
    stringResource(R.string.link_new),
    stringResource(if (enabled) R.string.link_new_desc else R.string.folder_new_full),
    enabled,
    onClick,
)

@Composable
fun AddAppShortcutRow(enabled: Boolean, onClick: () -> Unit) = PickerActionRow(
    painterResource(R.drawable.ic_shortcut_24),
    stringResource(R.string.app_shortcut_new),
    stringResource(if (enabled) R.string.app_shortcut_new_desc else R.string.folder_new_full),
    enabled,
    onClick,
)

/**
 * Adds or edits a shortcut. Links get a name and an address; app shortcuts (whose target came
 * from their app) can only be renamed. [shortcut] null means a new link.
 */
@Composable
fun ShortcutDialog(
    shortcut: Shortcut?,
    onSaveLink: (label: String, url: String) -> Unit,
    onRename: (label: String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isLink = shortcut == null || shortcut.isLink
    var label by remember { mutableStateOf(shortcut?.label.orEmpty()) }
    var url by remember { mutableStateOf(shortcut?.url.orEmpty()) }
    var showError by remember { mutableStateOf(false) }
    val normalized = Shortcuts.normalizeUrl(url)

    fun save() {
        if (isLink) {
            if (normalized == null) {
                showError = true
                return
            }
            onSaveLink(label, normalized)
        } else {
            onRename(label)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    when {
                        shortcut == null -> R.string.link_new
                        isLink -> R.string.link_edit
                        else -> R.string.app_shortcut_edit
                    },
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (isLink) {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it.take(2000); showError = false },
                        label = { Text(stringResource(R.string.link_url)) },
                        placeholder = { Text(stringResource(R.string.link_url_hint)) },
                        isError = showError,
                        supportingText = { if (showError) Text(stringResource(R.string.link_url_invalid)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(32) },
                    label = { Text(stringResource(R.string.shortcut_name)) },
                    placeholder = {
                        Text(
                            if (isLink && normalized != null) Shortcuts.defaultLinkLabel(normalized)
                            else stringResource(R.string.shortcut_name_hint),
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (shortcut != null) {
                    TextButton(onClick = onDelete, contentPadding = PaddingValues(horizontal = 0.dp)) {
                        Text(stringResource(R.string.shortcut_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = ::save, enabled = !isLink || url.isNotBlank()) {
                Text(stringResource(if (shortcut == null) R.string.shortcut_add else R.string.shortcut_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** An app screen that makes shortcuts (Android's "add shortcut" / widgets-style list). */
data class ShortcutSource(val component: ComponentName, val label: String, val icon: ImageBitmap?)

/** Every app screen that can hand out a shortcut, sorted by name. */
fun shortcutSources(context: Context): List<ShortcutSource> {
    val pm = context.packageManager
    val sizePx = (40 * context.resources.displayMetrics.density).toInt().coerceAtLeast(48)
    return pm.queryIntentActivities(Intent(Intent.ACTION_CREATE_SHORTCUT), 0)
        .filter { it.activityInfo.exported && it.activityInfo.packageName != context.packageName }
        .map { ri ->
            val icon: Drawable? = runCatching { ri.loadIcon(pm) }.getOrNull()
            ShortcutSource(
                component = ComponentName(ri.activityInfo.packageName, ri.activityInfo.name),
                label = ri.loadLabel(pm).toString(),
                icon = icon?.let { runCatching { it.toBitmap(sizePx, sizePx).asImageBitmap() }.getOrNull() },
            )
        }
        .sortedBy { it.label.lowercase() }
}

/** Lists apps that offer shortcuts; picking one opens that app's own "add shortcut" screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShortcutSourceSheet(onPick: (ShortcutSource) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var sources by remember { mutableStateOf<List<ShortcutSource>?>(null) }
    LaunchedEffect(Unit) {
        sources = withContext(Dispatchers.IO) { shortcutSources(context) }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text(stringResource(R.string.app_shortcut_new), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.app_shortcut_sheet_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))
        val list = sources
        when {
            list == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
            }
            list.isEmpty() -> Text(
                stringResource(R.string.app_shortcut_none),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
            )
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
                items(list, key = { it.component.flattenToString() }) { source ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPick(source) }
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val icon = source.icon
                        if (icon != null) {
                            Image(icon, contentDescription = null, modifier = Modifier.size(40.dp))
                        } else {
                            Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant))
                        }
                        Spacer(Modifier.width(16.dp))
                        Text(source.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}
