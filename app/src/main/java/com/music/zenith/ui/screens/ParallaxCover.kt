package com.music.zenith.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.zenith.data.settings.AppSettings
import com.music.zenith.ui.rememberIsForeground
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val MAX_LAYERS = 10

internal data class ParallaxLayer(
    val path: String,
    val alpha: Float = 1f,
    val scale: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
    val individual: Boolean = false,
    val mx: Float = 0f,
    val my: Float = 0f,
    val mz: Float = 0f,
)

/** Layers run from bottom to top. [base]: 0 bottom, 1 center, 2 top. */
internal data class ParallaxConfig(
    val on: Boolean = true,
    val base: Int = 0,
    val mx: Float = 40f,
    val my: Float = 30f,
    val mz: Float = 0f,
    val layers: List<ParallaxLayer> = emptyList(),
)

internal object ParallaxStore {
    private val cache = mutableStateMapOf<String, ParallaxConfig>()

    private fun prefs(context: Context) = context.getSharedPreferences("parallax_cover", Context.MODE_PRIVATE)
    private fun dir(context: Context, id: String) =
        File(context.filesDir, "parallax/${id.hashCode()}").apply { mkdirs() }

    private const val ENTRY_JSON = "parallax.json"

    /** The only layer entry names a design file may carry. */
    val entryNames = (0 until MAX_LAYERS).map { "layer_$it" }

    /** An imported design waiting for the customizer to be saved. */
    private var pending by mutableStateOf<Pair<String, ParallaxConfig>?>(null)

    private fun saved(context: Context, id: String) = cache.getOrPut(id) { load(context, id) }

    fun get(context: Context, id: String): ParallaxConfig =
        pending?.takeIf { it.first == id }?.second ?: saved(context, id)

    private fun load(context: Context, id: String): ParallaxConfig = runCatching {
        decode(JSONObject(prefs(context).getString(id, null)!!)) { path -> path.takeIf { File(it).isFile } }
    }.getOrDefault(ParallaxConfig())

    private fun decode(o: JSONObject, pathOf: (String) -> String?): ParallaxConfig {
        val a = o.getJSONArray("layers")
        fun JSONObject.f(key: String) = getDouble(key).toFloat()
        return ParallaxConfig(
            o.getBoolean("on"), o.getInt("base"), o.f("mx"), o.f("my"), o.f("mz"),
            (0 until minOf(a.length(), MAX_LAYERS)).map { a.getJSONObject(it) }.mapNotNull {
                val path = pathOf(it.getString("path")) ?: return@mapNotNull null
                ParallaxLayer(
                    path, it.f("alpha"), it.f("scale"), it.f("x"), it.f("y"),
                    it.getBoolean("individual"), it.f("mx"), it.f("my"), it.f("mz"),
                )
            },
        )
    }

    private fun encode(c: ParallaxConfig, pathOf: (Int, ParallaxLayer) -> String): JSONObject {
        val a = JSONArray()
        c.layers.forEachIndexed { i, it ->
            a.put(
                JSONObject().put("path", pathOf(i, it)).put("alpha", it.alpha).put("scale", it.scale)
                    .put("x", it.x).put("y", it.y).put("individual", it.individual)
                    .put("mx", it.mx).put("my", it.my).put("mz", it.mz),
            )
        }
        return JSONObject().put("on", c.on).put("base", c.base)
            .put("mx", c.mx).put("my", c.my).put("mz", c.mz).put("layers", a)
    }

    fun save(context: Context, id: String, c: ParallaxConfig) {
        prefs(context).edit().putString(id, encode(c) { _, layer -> layer.path }.toString()).apply()
        cache[id] = c
        if (pending?.first == id) pending = null
    }

    private fun newFile(context: Context, id: String) = File(dir(context, id), "${UUID.randomUUID()}.img")

    fun import(context: Context, id: String, uri: Uri): ParallaxLayer? = runCatching {
        val file = newFile(context, id)
        context.contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } }
        ParallaxLayer(file.path)
    }.getOrNull()

    fun export(context: Context, id: String, zip: ZipOutputStream) {
        val c = get(context, id)
        if (c.layers.isEmpty()) return
        zip.putNextEntry(ZipEntry(ENTRY_JSON))
        zip.write(encode(c) { i, _ -> entryNames[i] }.toString().toByteArray(Charsets.UTF_8))
        zip.closeEntry()
        c.layers.forEachIndexed { i, layer ->
            zip.putNextEntry(ZipEntry(entryNames[i]))
            File(layer.path).inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }

    fun isManifest(name: String) = name == ENTRY_JSON

    /** Writes one layer from a design file; returns its path on this device. */
    fun unpack(context: Context, id: String, bytes: ByteArray): String =
        newFile(context, id).apply { writeBytes(bytes) }.path

    fun stage(id: String, manifest: String, paths: Map<String, String>) {
        runCatching { decode(JSONObject(manifest)) { paths[it] } }.getOrNull()
            ?.takeIf { it.layers.isNotEmpty() }
            ?.let { pending = id to it }
    }

    fun commit(context: Context, id: String) {
        pending?.takeIf { it.first == id }?.let { save(context, id, it.second) }
        clean(context, id)
    }

    fun discard(context: Context, id: String) {
        if (pending?.first == id) pending = null
        clean(context, id)
    }

    /** Drops files used by neither the saved design nor a pending import. */
    fun clean(context: Context, id: String) {
        val used = (saved(context, id).layers + get(context, id).layers).map { it.path }.toSet()
        dir(context, id).listFiles()?.filter { it.path !in used }?.forEach { it.delete() }
    }
}

/** Device tilt in -1..1, slowly re-centred on however the phone is being held. */
@Composable
private fun rememberTilt(enabled: Boolean): State<Pair<Float, Float>> {
    val context = LocalContext.current
    val tilt = remember { mutableStateOf(0f to 0f) }
    val active = enabled && rememberIsForeground()
    DisposableEffect(active) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var baseX = Float.NaN
        var baseY = 0f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rx = event.values[0] / 9.81f
                val ry = event.values[1] / 9.81f
                if (baseX.isNaN()) { baseX = rx; baseY = ry }
                baseX += (rx - baseX) * 0.01f
                baseY += (ry - baseY) * 0.01f
                val (x, y) = tilt.value
                tilt.value = x + (((rx - baseX) * 3f).coerceIn(-1f, 1f) - x) * 0.15f to
                    y + (((ry - baseY) * 3f).coerceIn(-1f, 1f) - y) * 0.15f
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (active && sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose {
            manager.unregisterListener(listener)
            tilt.value = 0f to 0f
        }
    }
    return tilt
}

@Composable
internal fun ParallaxLayers(config: ParallaxConfig, modifier: Modifier = Modifier) {
    val reduce by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val tilt = rememberTilt(config.on && !reduce)
    Box(modifier.clipToBounds()) {
        val last = (config.layers.size - 1).coerceAtLeast(1)
        val base = last * config.base / 2f
        config.layers.forEachIndexed { index, layer ->
            val depth = (index - base) / last
            val mx = if (layer.individual) layer.mx else config.mx * depth
            val my = if (layer.individual) layer.my else config.my * depth
            val mz = if (layer.individual) layer.mz else config.mz * depth
            AsyncImage(
                model = File(layer.path),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().graphicsLayer {
                    val (tx, ty) = if (config.on) tilt.value else 0f to 0f
                    // 1.1 is the overscan that keeps edges out of sight while moving.
                    val s = 1.1f * layer.scale * (1f + hypot(tx, ty) * mz / 100f * 0.06f)
                    scaleX = s
                    scaleY = s
                    alpha = layer.alpha
                    translationX = layer.x * size.width - tx * mx / 100f * 0.08f * size.width
                    translationY = layer.y * size.height + ty * my / 100f * 0.08f * size.width
                },
            )
        }
    }
}

@Composable
internal fun ParallaxEditor(id: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val start = remember(id) { ParallaxStore.get(context, id) }
    var cfg by remember { mutableStateOf(start) }
    val history = remember { mutableStateListOf(start) }
    var pos by remember { mutableIntStateOf(0) }
    var selected by remember { mutableIntStateOf(0) }
    var tab by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf(false) }

    fun record() {
        if (history[pos] == cfg) return
        while (history.lastIndex > pos) history.removeAt(history.lastIndex)
        history.add(cfg)
        pos++
    }
    fun edit(change: (ParallaxLayer) -> ParallaxLayer) {
        cfg = cfg.copy(layers = cfg.layers.mapIndexed { i, l -> if (i == selected) change(l) else l })
    }
    fun move(step: Int) {
        val to = selected + step
        if (to !in cfg.layers.indices) return
        cfg = cfg.copy(layers = cfg.layers.toMutableList().apply { add(to, removeAt(selected)) })
        selected = to
        record()
    }
    fun close() {
        ParallaxStore.clean(context, id)
        onClose()
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        val added = uris.take(MAX_LAYERS - cfg.layers.size).mapNotNull { ParallaxStore.import(context, id, it) }
        if (added.isNotEmpty()) {
            selected = cfg.layers.size
            cfg = cfg.copy(layers = cfg.layers + added)
            record()
        }
    }

    Dialog(
        onDismissRequest = { if (cfg == start) close() else confirm = true },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        MaterialTheme(colorScheme = darkColorScheme()) {
            Surface(Modifier.fillMaxSize(), color = Color(0xFF0E0E10)) {
                Column(Modifier.safeDrawingPadding()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { if (cfg == start) close() else confirm = true }) { Text("Cancel") }
                        Spacer(Modifier.weight(1f))
                        TextButton(enabled = pos > 0, onClick = { cfg = history[--pos] }) { Text("Undo") }
                        TextButton(enabled = pos < history.lastIndex, onClick = { cfg = history[++pos] }) { Text("Redo") }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { ParallaxStore.save(context, id, cfg); close() }) { Text("Save") }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                        ParallaxLayers(
                            cfg,
                            Modifier.aspectRatio(0.7f).clip(RoundedCornerShape(20.dp)).background(Color.Black)
                                .pointerInput(Unit) {
                                    detectTransformGestures { _, pan, zoom, _ ->
                                        edit {
                                            it.copy(
                                                x = (it.x + pan.x / size.width).coerceIn(-1f, 1f),
                                                y = (it.y + pan.y / size.height).coerceIn(-1f, 1f),
                                                scale = (it.scale * zoom).coerceIn(0.2f, 4f),
                                            )
                                        }
                                    }
                                }
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        do {
                                            val event = awaitPointerEvent()
                                        } while (event.changes.any { it.pressed })
                                        record()
                                    }
                                },
                        )
                        if (cfg.layers.isEmpty()) Text("Add transparent PNG layers, bottom first", color = Color.Gray)
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        cfg.layers.forEachIndexed { i, layer ->
                            AsyncImage(
                                model = File(layer.path),
                                contentDescription = "Layer ${i + 1}",
                                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(10.dp))
                                    .background(Color.DarkGray)
                                    .border(2.dp, if (i == selected) Color(0xFF0A84FF) else Color.Transparent, RoundedCornerShape(10.dp))
                                    .clickable { selected = i },
                            )
                        }
                        if (cfg.layers.size < MAX_LAYERS) {
                            FilledTonalButton(onClick = {
                                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }) { Text("+ Add") }
                        }
                    }
                    TabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
                        listOf("Layer", "Motion").forEachIndexed { i, title ->
                            Tab(selected = tab == i, onClick = { tab = i }, text = { Text(title) })
                        }
                    }
                    Column(Modifier.height(230.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                        val layer = cfg.layers.getOrNull(selected)
                        if (tab == 0 && layer != null) {
                            Row {
                                TextButton(onClick = { move(-1) }) { Text("Move down") }
                                TextButton(onClick = { move(1) }) { Text("Move up") }
                                TextButton(onClick = {
                                    cfg = cfg.copy(layers = cfg.layers.filterIndexed { i, _ -> i != selected })
                                    selected = (selected - 1).coerceAtLeast(0)
                                    record()
                                }) { Text("Delete") }
                            }
                            ParallaxSlider("Opacity", layer.alpha * 100, 0f..100f, ::record) { v -> edit { it.copy(alpha = v / 100) } }
                            ParallaxSlider("Size", layer.scale * 100, 20f..400f, ::record) { v -> edit { it.copy(scale = v / 100) } }
                            SwitchRow("Own motion", layer.individual) { v -> edit { it.copy(individual = v) }; record() }
                            if (layer.individual) {
                                ParallaxSlider("X movement", layer.mx, -100f..100f, ::record) { v -> edit { it.copy(mx = v) } }
                                ParallaxSlider("Y movement", layer.my, -100f..100f, ::record) { v -> edit { it.copy(my = v) } }
                                ParallaxSlider("Z movement", layer.mz, -100f..100f, ::record) { v -> edit { it.copy(mz = v) } }
                            }
                        } else if (tab == 1) {
                            SwitchRow("3D effect", cfg.on) { cfg = cfg.copy(on = it); record() }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Bottom", "Center", "Top").forEachIndexed { i, name ->
                                    FilterChip(selected = cfg.base == i, onClick = { cfg = cfg.copy(base = i); record() }, label = { Text(name) })
                                }
                            }
                            ParallaxSlider("X movement", cfg.mx, -100f..100f, ::record) { cfg = cfg.copy(mx = it) }
                            ParallaxSlider("Y movement", cfg.my, -100f..100f, ::record) { cfg = cfg.copy(my = it) }
                            ParallaxSlider("Z movement", cfg.mz, -100f..100f, ::record) { cfg = cfg.copy(mz = it) }
                        }
                    }
                }
            }
            if (confirm) {
                AlertDialog(
                    onDismissRequest = { confirm = false },
                    title = { Text("Discard changes?") },
                    confirmButton = { TextButton(onClick = { close() }) { Text("Discard") } },
                    dismissButton = { TextButton(onClick = { confirm = false }) { Text("Keep editing") } },
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ParallaxSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onDone: () -> Unit,
    onChange: (Float) -> Unit,
) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f))
        Text(value.roundToInt().toString())
    }
    Slider(value = value, onValueChange = onChange, onValueChangeFinished = onDone, valueRange = range)
}