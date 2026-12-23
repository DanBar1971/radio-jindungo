package pt.jindungo.radio

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.widget.*
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import java.util.concurrent.Executor

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class MainActivity : Activity() {
    private var controller: MediaController? = null
    private var disconnect: (() -> Unit)? = null
    private var connectionGeneration = 0
    private var pendingItems: List<MediaItem>? = null
    private lateinit var now: TextView
    private lateinit var detail: TextView
    private lateinit var play: Button
    private lateinit var previous: Button
    private lateinit var next: Button
    private lateinit var shuffle: Button
    private var picker: Button? = null
    private val isDebug get() = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) { refresh() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("radio", MODE_PRIVATE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(28), dp(20), dp(28))
            setBackgroundColor(Color.rgb(12, 12, 14))
        }
        fun label(value: String, size: Float, color: Int = Color.WHITE) =
            TextView(this).apply { text = value; textSize = size; setTextColor(color); gravity = Gravity.CENTER }
        fun control(value: String, action: () -> Unit) = Button(this).apply {
            text = value
            textSize = 20f
            minHeight = dp(64)
            isAllCaps = false
            isEnabled = false
            setOnClickListener { action() }
        }
        root.addView(label("RADIO JINDUNGO", 32f))
        root.addView(label("CAR EDITION · desenvolvimento", 18f, Color.rgb(255, 90, 75)))
        val artist = EditText(this).apply {
            setSingleLine(true)
            textSize = 24f
            setText(prefs.getString("artist", "@dj_jindungo"))
            hint = "@artista"
            contentDescription = "Artista público"
        }
        root.addView(artist)
        root.addView(Button(this).apply {
            text = "Guardar artista"
            textSize = 18f
            isAllCaps = false
            setOnClickListener {
                val handle = artist.text.toString().trim().removePrefix("@")
                if (!handle.matches(Regex("[A-Za-z0-9_.-]{1,64}"))) artist.error = "Nome de artista inválido"
                else {
                    prefs.edit().putString("artist", "@$handle").apply()
                    artist.setText("@$handle")
                    Toast.makeText(this@MainActivity, "Artista guardado", Toast.LENGTH_SHORT).show()
                }
            }
        })
        now = label("Sem música selecionada", 26f)
        detail = label("Catálogo público ainda indisponível", 18f)
        root.addView(now)
        root.addView(detail)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        previous = control("Anterior") { controller?.seekToPreviousMediaItem() }
        play = control("Play") {
            controller?.let { p ->
                if (p.isPlaying || p.playWhenReady) p.pause() else {
                    if (p.playbackState == Player.STATE_ENDED) p.seekToDefaultPosition(0)
                    p.play()
                }
            }
        }
        play.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(181, 35, 29)))
        next = control("Seguinte") { controller?.seekToNextMediaItem() }
        listOf(previous, play, next).forEach {
            row.addView(it, LinearLayout.LayoutParams(0, -2, 1f))
        }
        root.addView(row)
        shuffle = control("Aleatório: desligado") {
            controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
        }
        root.addView(shuffle)
        if (isDebug) {
            picker = control("Teste técnico: escolher áudio local") {
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    type = "audio/*"
                    addCategory(Intent.CATEGORY_OPENABLE)
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }, 7)
            }
            root.addView(picker!!)
        }
        setContentView(ScrollView(this).apply { addView(root); isFillViewport = true })
    }

    override fun onStart() {
        super.onStart()
        val generation = ++connectionGeneration
        val future = MediaController.Builder(this,
            SessionToken(this, ComponentName(this, PlaybackService::class.java))).buildAsync()
        disconnect = { MediaController.releaseFuture(future) }
        future.addListener({
            if (!isFinishing && !isDestroyed && generation == connectionGeneration && disconnect != null) {
                try {
                    controller = future.get().also { it.addListener(listener) }
                    loadPending()
                    refresh()
                } catch (_: Exception) { detail.text = "Motor de reprodução indisponível" }
            }
        }, Executor { runOnUiThread(it) })
    }

    override fun onStop() {
        ++connectionGeneration
        controller?.removeListener(listener)
        controller = null
        disconnect?.invoke()
        disconnect = null
        super.onStop()
    }

    @Deprecated("Compatibility with Android's document picker")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (!isDebug || requestCode != 7 || resultCode != RESULT_OK || data == null) return
        val uris = mutableListOf<Uri>()
        data.clipData?.let { clip -> for (i in 0 until clip.itemCount) uris.add(clip.getItemAt(i).uri) }
        if (uris.isEmpty()) data.data?.let { uris.add(it) }
        val items = uris.distinct().filter { it.scheme == "content" }.mapNotNull { uri ->
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val title = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Áudio de teste"
                MediaItem.Builder().setUri(uri).setMediaId(uri.toString())
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build()).build()
            } catch (_: Exception) { null }
        }
        if (items.isEmpty()) return
        pendingItems = items
        loadPending()
    }

    private fun loadPending() {
        val p = controller ?: return
        val items = pendingItems ?: return
        pendingItems = null
        p.setMediaItems(items)
        p.prepare()
        p.play()
    }

    private fun refresh() {
        val p = controller
        val hasMedia = p != null && p.mediaItemCount > 0
        now.text = p?.mediaMetadata?.title ?: "Sem música selecionada"
        detail.text = if (hasMedia) {
            p?.playerError?.let { "Erro de reprodução: ${it.errorCodeName}" }
                ?: p?.mediaMetadata?.artist?.toString() ?: "Áudio local · teste técnico"
        } else "Catálogo público ainda indisponível"
        play.isEnabled = hasMedia
        previous.isEnabled = p?.hasPreviousMediaItem() == true
        next.isEnabled = p?.hasNextMediaItem() == true
        shuffle.isEnabled = hasMedia
        picker?.isEnabled = p != null
        play.text = if (p?.playWhenReady == true) "Pausa" else "Play"
        shuffle.text = if (p?.shuffleModeEnabled == true) "Aleatório: ligado" else "Aleatório: desligado"
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
