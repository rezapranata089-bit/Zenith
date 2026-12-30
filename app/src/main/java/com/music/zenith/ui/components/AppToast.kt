package com.music.zenith.ui.components

import android.content.Context
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay

private data class AppNotice(val id: Int, val message: String, val millis: Long)

/**
 * Pengganti android.widget.Toast dengan API yang sama. Selama app terlihat, pesan
 * tampil sebagai kapsul milik app; selain itu memakai toast bawaan Android.
 */
object Toast {
    const val LENGTH_SHORT = android.widget.Toast.LENGTH_SHORT
    const val LENGTH_LONG = android.widget.Toast.LENGTH_LONG

    private var current by mutableStateOf<AppNotice?>(null)
    private var nextId = 0
    private var hosts = 0

    class Pending(private val context: Context, private val message: CharSequence, private val duration: Int) {
        fun show() {
            if (hosts > 0) {
                nextId += 1
                current = AppNotice(nextId, message.toString(), if (duration == LENGTH_LONG) 4_500L else 2_500L)
            } else {
                android.widget.Toast.makeText(context, message, duration).show()
            }
        }
    }

    fun makeText(context: Context, message: CharSequence, duration: Int) = Pending(context, message, duration)

    fun makeText(context: Context, resId: Int, duration: Int) =
        Pending(context, context.getString(resId), duration)

    @Composable
    fun Host() {
        LifecycleResumeEffect(Unit) {
            hosts += 1
            onPauseOrDispose {
                hosts -= 1
                current = null
            }
        }
        val notice = current ?: return
        LaunchedEffect(notice.id) {
            delay(notice.millis)
            if (current?.id == notice.id) current = null
        }
        // Jendela baru untuk tiap pesan, supaya berada di atas sheet yang sedang terbuka.
        key(notice.id) {
            Dialog(
                onDismissRequest = {},
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                val view = LocalView.current
                val bottomPx = with(LocalDensity.current) { 110.dp.roundToPx() }
                SideEffect {
                    (view.parent as? DialogWindowProvider)?.window?.apply {
                        // Tidak mengambil fokus atau sentuhan dan tidak menggelapkan latar.
                        addFlags(
                            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                        )
                        clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                        setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
                        attributes = attributes.apply { y = bottomPx }
                        setLayout(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT)
                    }
                }
                Surface(
                    color = Color(0xD92C2C2E),
                    contentColor = Color.White,
                    shape = androidx.compose.foundation.shape.CircleShape,
                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.18f)),
                    modifier = Modifier
                        .padding(horizontal = 32.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    Text(
                        text = notice.message,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}