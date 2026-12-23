package pt.jindungo.radio

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import java.util.Locale
import android.content.ComponentName
import android.content.Intent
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
    private lateinit var artistLabel: TextView
    private lateinit var cover: TextView

    override fun attachBaseContext(base: Context) {
        val choice = base.getSharedPreferences("radio", Context.MODE_PRIVATE).getString("language", "auto") ?: "auto"
        val system = if (Build.VERSION.SDK_INT >= 24) android.content.res.Resources.getSystem().configuration.locales[0]
            else @Suppress("DEPRECATION") android.content.res.Resources.getSystem().configuration.locale
        val tag = RadioPreferences.localeTag(choice, system.language)
        val locale = Locale.forLanguageTag(tag)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        super.attachBaseContext(base.createConfigurationContext(config))
    }
    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) { refresh() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("radio", MODE_PRIVATE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setBackgroundColor(Color.rgb(12, 12, 14))
        }
        fun label(value: String, size: Float, color: Int = Color.WHITE) =
            TextView(this).apply { text = value; textSize = size; setTextColor(color); gravity = Gravity.CENTER }
        fun control(value: String, action: () -> Unit) = Button(this).apply {
            text = value
            textSize = 19f
            minHeight = dp(64)
            isAllCaps = false
            isEnabled = false
            setTextColor(Color.WHITE)
            backgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(60, 60, 65))
            setOnClickListener { action() }
        }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(label("RADIO JINDUNGO", 25f).apply { setTypeface(null, Typeface.BOLD) },
            LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(control(getString(R.string.language)) { chooseLanguage() }.apply { isEnabled = true })
        root.addView(header)
        artistLabel = label(prefs.getString("artist", "@dj_jindungo") ?: "@dj_jindungo", 21f)
        val artistRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        artistRow.addView(artistLabel, LinearLayout.LayoutParams(0, -2, 1f))
        artistRow.addView(control(getString(R.string.change_artist)) { chooseArtist() }.apply { isEnabled = true })
        root.addView(artistRow)
        val body = LinearLayout(this).apply {
            orientation = if (resources.configuration.screenWidthDp >= 600) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        cover = label("RJ", 58f, Color.WHITE).apply {
            setTypeface(null, Typeface.BOLD)
            contentDescription = getString(R.string.no_artwork)
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(95, 18, 19), Color.rgb(27, 24, 27))).apply { cornerRadius = dp(18).toFloat() }
        }
        val wide = body.orientation == LinearLayout.HORIZONTAL
        body.addView(cover, if (wide) LinearLayout.LayoutParams(dp(190), dp(190))
            else LinearLayout.LayoutParams(dp(140), dp(140)))
        val playerPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        now = label(getString(R.string.no_track), 27f).apply {
            setTypeface(null, Typeface.BOLD); maxLines = 2; ellipsize = TextUtils.TruncateAt.END
        }
        detail = label(getString(R.string.catalog_pending), 17f, Color.LTGRAY)
        playerPanel.addView(now)
        playerPanel.addView(detail)
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER }
        previous = control("⏮") { controller?.seekToPreviousMediaItem() }.apply {
            contentDescription = getString(R.string.previous)
        }
        play = control("▶") {
            controller?.let { p ->
                if (p.isPlaying || p.playWhenReady) p.pause() else {
                    if (p.playbackState == Player.STATE_ENDED) p.seekToDefaultPosition(p.currentMediaItemIndex)
                    p.play()
                }
            }
        }
        play.backgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(181, 35, 29))
        next = control("⏭") { controller?.seekToNextMediaItem() }.apply {
            contentDescription = getString(R.string.next)
        }
        listOf(previous, play, next).forEach {
            it.textSize = 29f
            row.addView(it, LinearLayout.LayoutParams(0, dp(72), 1f).apply { setMargins(dp(3), dp(6), dp(3), dp(6)) })
        }
        playerPanel.addView(row, LinearLayout.LayoutParams(-1, -2))
        shuffle = control(getString(R.string.shuffle_off)) {
            controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
        }
        playerPanel.addView(shuffle)
        body.addView(playerPanel, if (wide) LinearLayout.LayoutParams(0, -2, 1f)
            else LinearLayout.LayoutParams(-1, -2))
        root.addView(body, LinearLayout.LayoutParams(-1, -2))
        root.addView(label(getString(R.string.preview_notice), 15f, Color.LTGRAY))
        picker = control(getString(R.string.local_pick)) {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "audio/*"
                addCategory(Intent.CATEGORY_OPENABLE)
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, 7)
        }
        root.addView(picker!!)
        setContentView(ScrollView(this).apply { addView(root); isFillViewport = true })
    }

    private fun chooseLanguage() {
        val codes = arrayOf("auto", "pt", "en", "es", "fr", "de", "it")
        val names = arrayOf(getString(R.string.auto_language), "Português (Portugal)", "English", "Español", "Français", "Deutsch", "Italiano")
        val prefs = getSharedPreferences("radio", MODE_PRIVATE)
        val index = codes.indexOf(prefs.getString("language", "auto")).coerceAtLeast(0)
        AlertDialog.Builder(this).setTitle(R.string.language)
            .setSingleChoiceItems(names, index) { dialog, which ->
                prefs.edit().putString("language", codes[which]).apply()
                dialog.dismiss()
                if (which != index) recreate()
            }.setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun chooseArtist() {
        val prefs = getSharedPreferences("radio", MODE_PRIVATE)
        val input = EditText(this).apply { setSingleLine(true); setText(artistLabel.text); hint = "@artist" }
        val dialog = AlertDialog.Builder(this).setTitle(R.string.change_artist).setView(input)
            .setPositiveButton(R.string.save, null).setNegativeButton(android.R.string.cancel, null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val handle = RadioPreferences.artistHandle(input.text.toString())
                if (handle == null) input.error = getString(R.string.invalid_artist)
                else {
                    prefs.edit().putString("artist", handle).apply()
                    artistLabel.text = handle
                    dialog.dismiss()
                }
            }
        }
        dialog.show()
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
                } catch (_: Exception) { detail.text = getString(R.string.engine_unavailable) }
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
        if (requestCode != 7 || resultCode != RESULT_OK || data == null) return
        val uris = mutableListOf<Uri>()
        data.clipData?.let { clip -> for (i in 0 until clip.itemCount) uris.add(clip.getItemAt(i).uri) }
        if (uris.isEmpty()) data.data?.let { uris.add(it) }
        val items = uris.distinct().filter { it.scheme == "content" }.mapNotNull { uri ->
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val title = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: getString(R.string.local_audio)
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
        now.text = p?.mediaMetadata?.title ?: getString(R.string.no_track)
        detail.text = if (hasMedia) {
            p?.playerError?.let { getString(R.string.playback_error, it.errorCodeName) }
                ?: p?.mediaMetadata?.artist?.toString() ?: getString(R.string.local_audio)
        } else getString(R.string.catalog_pending)
        play.isEnabled = hasMedia
        previous.isEnabled = p?.hasPreviousMediaItem() == true
        next.isEnabled = p?.hasNextMediaItem() == true
        shuffle.isEnabled = hasMedia
        picker?.isEnabled = p != null
        play.text = if (p?.playWhenReady == true) "⏸" else "▶"
        play.contentDescription = getString(if (p?.playWhenReady == true) R.string.pause else R.string.play)
        shuffle.text = getString(if (p?.shuffleModeEnabled == true) R.string.shuffle_on else R.string.shuffle_off)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
