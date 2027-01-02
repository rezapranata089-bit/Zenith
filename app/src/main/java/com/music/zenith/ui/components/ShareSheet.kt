package com.music.zenith.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.zenith.data.settings.AppSettings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import coil3.compose.AsyncImage
import com.music.zenith.R
import com.music.zenith.ui.components.backdrop.Backdrop
import com.music.zenith.ui.icons.SfIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ShareRequest(val title: String, val url: String, val artwork: String?)

object ShareSheetState {
    var request by mutableStateOf<ShareRequest?>(null)
        private set

    fun show(title: String, url: String, artwork: String?) {
        request = ShareRequest(title, url, artwork)
    }

    fun dismiss() {
        request = null
    }
}

private class ShareTarget(
    val packageName: String,
    val className: String,
    val label: String,
    val icon: ImageBitmap,
)

private fun sendLinkIntent(url: String) = Intent(Intent.ACTION_SEND).apply {
    type = "text/plain"
    putExtra(Intent.EXTRA_TEXT, url)
}

private fun loadShareTargets(context: Context): List<ShareTarget> {
    val manager = context.packageManager
    return manager.queryIntentActivities(sendLinkIntent(""), 0).mapNotNull { info ->
        runCatching {
            ShareTarget(
                packageName = info.activityInfo.packageName,
                className = info.activityInfo.name,
                label = info.loadLabel(manager).toString(),
                icon = info.loadIcon(manager).toBitmap(144, 144).asImageBitmap(),
            )
        }.getOrNull()
    }
}

private const val SHARE_PREFS = "share_sheet"
private const val SHARE_RECENT_KEY = "recent"
private const val SHARE_COLUMNS = 4

private val ShareTarget.key: String
    get() = "$packageName/$className"

private fun recentShareKeys(context: Context): List<String> =
    context.getSharedPreferences(SHARE_PREFS, Context.MODE_PRIVATE)
        .getString(SHARE_RECENT_KEY, null)
        ?.split('\n')
        .orEmpty()

private fun rememberShareTarget(context: Context, target: ShareTarget) {
    val keys = (listOf(target.key) + recentShareKeys(context)).distinct().take(SHARE_COLUMNS)
    context.getSharedPreferences(SHARE_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(SHARE_RECENT_KEY, keys.joinToString("\n"))
        .apply()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareSheetHost(backdrop: Backdrop? = null) {
    val request = ShareSheetState.request ?: return
    val context = LocalContext.current
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val newGlass = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        GlassEngines.current != null &&
        LocalLiquidGlassEnabled.current && isGlassSupported() && !reduceDynamicBlur
    if (!newGlass) {
        LaunchedEffect(request) {
            context.startActivity(Intent.createChooser(sendLinkIntent(request.url), request.title))
            ShareSheetState.dismiss()
        }
        return
    }
    val targets by produceState(emptyList<ShareTarget>()) {
        value = withContext(Dispatchers.IO) { loadShareTargets(context) }
    }
    val source = backdrop ?: LocalAppBackdrop.current
    val engine = GlassEngines.current.takeIf { canUseGlasmioPlate(source) }
    val listState = rememberLazyListState()
    val nativeClose = remember { arrayOfNulls<() -> Unit>(1) }
    val copiedMessage = stringResource(R.string.link_copied)

    val close: () -> Unit = {
        val animatedClose = nativeClose[0]
        if (animatedClose != null) animatedClose() else ShareSheetState.dismiss()
    }
    val copy: () -> Unit = {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(request.title, request.url))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
        }
        close()
    }
    val pick: (ShareTarget) -> Unit = { target ->
        rememberShareTarget(context, target)
        runCatching {
            context.startActivity(
                sendLinkIntent(request.url).setClassName(target.packageName, target.className),
            )
        }
        close()
    }
    val more: () -> Unit = {
        context.startActivity(Intent.createChooser(sendLinkIntent(request.url), request.title))
        close()
    }

    if (engine != null && source != null) {
        engine.Sheet(
            source = remember(source) { source.asGlassSource() },
            title = stringResource(R.string.share),
            startExpanded = false,
            expand = false,
            listState = listState,
            showToolbar = true,
            leading = {
                Icon(
                    SfIcons.Close,
                    contentDescription = stringResource(R.string.close),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            },
            onLeading = close,
            confirm = {
                Icon(
                    SfIcons.ContentCopy,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            confirmEnabled = true,
            onConfirm = copy,
            onDismiss = { ShareSheetState.dismiss() },
        ) { cell, inset, sheetClose ->
            nativeClose[0] = sheetClose
            BackHandler(onBack = sheetClose)
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(
                        top = inset.calculateTopPadding() + 8.dp,
                        bottom = inset.calculateBottomPadding() + 24.dp,
                    ),
                ) {
                    item { ShareBody(request, targets, cell, copy, pick, more) }
                }
            }
        }
    } else {
        GlassModalBottomSheet(onDismissRequest = { ShareSheetState.dismiss() }) {
            Box(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(top = 8.dp, bottom = 24.dp),
            ) {
                ShareBody(request, targets, MaterialTheme.colorScheme.surfaceVariant, copy, pick, more)
            }
        }
    }
}

@Composable
private fun ShareBody(
    request: ShareRequest,
    targets: List<ShareTarget>,
    cell: Color,
    onCopy: () -> Unit,
    onPick: (ShareTarget) -> Unit,
    onMore: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(cell)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = request.artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface),
            )
            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    text = request.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = request.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onCopy) {
                Icon(SfIcons.ContentCopy, contentDescription = null)
            }
        }
        val context = LocalContext.current
        val recent = remember(targets) {
            recentShareKeys(context).mapNotNull { key -> targets.find { it.key == key } }
        }
        if (recent.isNotEmpty()) {
            Text(
                text = stringResource(R.string.share_recent),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(recent, key = { it.key }) { target ->
                    ShareItem(label = target.label, onClick = { onPick(target) }) {
                        Image(
                            bitmap = target.icon,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                        )
                    }
                }
            }
        }
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(cell)
                .padding(vertical = 8.dp),
        ) {
            (listOf<ShareTarget?>(null) + targets).chunked(SHARE_COLUMNS).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { target ->
                        if (target != null) {
                            ShareItem(
                                label = target.label,
                                onClick = { onPick(target) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Image(
                                    bitmap = target.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(56.dp),
                                )
                            }
                        } else {
                            ShareItem(
                                label = stringResource(R.string.more),
                                onClick = onMore,
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(cell),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(SfIcons.Share, contentDescription = null)
                                }
                            }
                        }
                    }
                    repeat(SHARE_COLUMNS - row.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareItem(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.width(76.dp),
    icon: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        icon()
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}