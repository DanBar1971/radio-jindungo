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
import android.graphics.BitmapFactory
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.view.View
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors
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
    private lateinit var play: ImageButton
    private lateinit var previous: ImageButton
    private lateinit var next: ImageButton
    private lateinit var shuffle: Button
    private var picker: Button? = null
    private lateinit var artistLabel: TextView
    private lateinit var cover: ImageView
    private lateinit var queue: Button
    private lateinit var folder: Button
    private lateinit var progress: SeekBar
    private lateinit var status: TextView
    private val worker = Executors.newSingleThreadExecutor()
    private var scanGeneration = 0
    private var scanning = false
    private var scanMessage: String? = null
    private var artwork: ByteArray? = null
    private var seeking = false
    private val timer = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            updateProgress()
            timer.postDelayed(this, 750)
        }
    }
    private val red = Color.rgb(209, 32, 39)
    private val surface = Color.rgb(34, 30, 34)
    private val muted = Color.rgb(182, 180, 187)
    private fun rounded(color: Int, radius: Int = 14) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }
    private fun touch(color: Int, radius: Int = 14) =
        RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), rounded(color, radius), null)
    private fun button(value: String, action: () -> Unit) = Button(this).apply {
        text = value; textSize = 14f; isAllCaps = false
        setTextColor(Color.WHITE); background = touch(surface)
        minimumHeight = dp(48); minHeight = dp(48)
        setPadding(dp(6), 0, dp(6), 0)
        setOnClickListener { action() }
    }
    private fun transport(icon: Int, description: Int, primary: Boolean = false, action: () -> Unit) =
        ImageButton(this).apply {
            setImageResource(icon); scaleType = ImageView.ScaleType.CENTER
            contentDescription = getString(description); background = touch(if (primary) red else surface, 24)
            setOnClickListener { action() }; isEnabled = false
        }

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
        val wide = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(6), dp(12), dp(6))
            setBackgroundColor(Color.rgb(12, 12, 15))
        }
        fun label(value: String, size: Float, color: Int = Color.WHITE) = TextView(this).apply {
            text = value; textSize = size; setTextColor(color); gravity = Gravity.CENTER_VERTICAL
            maxLines = 2; ellipsize = TextUtils.TruncateAt.END
        }
        fun add(row: LinearLayout, view: View, weight: Float = 1f, height: Int = 48) {
            row.addView(view, LinearLayout.LayoutParams(0, dp(height), weight).apply { setMargins(dp(3), dp(2), dp(3), dp(2)) })
        }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(ImageView(this).apply { setImageResource(R.mipmap.ic_launcher); contentDescription = "Radio Jindungo" }, LinearLayout.LayoutParams(dp(42), dp(42)))
        header.addView(label("RADIO JINDUNGO", if (wide) 18f else 20f).apply {
            setTypeface(null, Typeface.BOLD); maxLines = 1; setPadding(dp(8),0,0,0)
        }, LinearLayout.LayoutParams(0,-2,1f))
        header.addView(button(getString(R.string.settings)) {
            AlertDialog.Builder(this).setItems(arrayOf(getString(R.string.language), getString(R.string.change_artist))) { _, i ->
                if (i == 0) chooseLanguage() else chooseArtist()
            }.show()
        }, LinearLayout.LayoutParams(-2,dp(48)))
        root.addView(header)
        artistLabel = label(prefs.getString("artist", "@dj_jindungo") ?: "@dj_jindungo", 13f, muted)
        val body = LinearLayout(this).apply { orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        cover = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher); scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = getString(R.string.no_artwork); background = rounded(surface,20); clipToOutline = true
        }
        val size = if (wide) (resources.configuration.screenHeightDp - 160).coerceIn(80, 200) else (resources.configuration.screenWidthDp - 88).coerceIn(130, 260)
        left.addView(cover, LinearLayout.LayoutParams(dp(size),dp(size)))
        left.addView(artistLabel, LinearLayout.LayoutParams(-2,-2))
        body.addView(left, if (wide) LinearLayout.LayoutParams(0,-1,0.40f) else LinearLayout.LayoutParams(-1,-2))
        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(6),dp(4),dp(6),dp(4)) }
        now = label(getString(R.string.no_track), if (wide) 20f else 25f).apply { setTypeface(null, Typeface.BOLD) }
        detail = label(getString(R.string.catalog_pending), 14f, muted).apply { maxLines = 1 }
        right.addView(now); right.addView(detail)
        progress = SeekBar(this).apply {
            max = 1000; isEnabled = false; progressTintList = ColorStateList.valueOf(red); thumbTintList = ColorStateList.valueOf(red)
            contentDescription = getString(R.string.seek)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(bar: SeekBar) { seeking = true }
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {}
                override fun onStopTrackingTouch(bar: SeekBar) {
                    controller?.let { p -> if (p.duration > 0 && p.isCurrentMediaItemSeekable) p.seekTo(p.duration * bar.progress / 1000L) }
                    seeking = false
                }
            })
        }
        right.addView(progress, LinearLayout.LayoutParams(-1, dp(32)))
        val controls = LinearLayout(this)
        previous = transport(R.drawable.ic_previous, R.string.previous) { controller?.seekToPreviousMediaItem() }
        play = transport(R.drawable.ic_play, R.string.play, true) {
            controller?.let { p ->
                if (p.playWhenReady) p.pause() else {
                    if (p.playbackState == Player.STATE_ENDED) p.seekToDefaultPosition(p.currentMediaItemIndex)
                    p.play()
                }
            }
        }
        next = transport(R.drawable.ic_next, R.string.next) { controller?.seekToNextMediaItem() }
        add(controls,previous,1f,56); add(controls,play,1.3f,56); add(controls,next,1f,56)
        right.addView(controls)
        val options = LinearLayout(this)
        shuffle = button(getString(R.string.shuffle_off)) { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
        queue = button(getString(R.string.queue_count,0)) { showQueue() }
        add(options,shuffle); add(options,queue); right.addView(options)
        body.addView(right,if(wide) LinearLayout.LayoutParams(0,-1,0.60f) else LinearLayout.LayoutParams(-1,-2))
        root.addView(body,if(wide) LinearLayout.LayoutParams(-1,0,1f) else LinearLayout.LayoutParams(-1,-2))
        val inputs = LinearLayout(this)
        folder = button(getString(R.string.folder_pick)) {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            },8)
        }
        picker = button(getString(R.string.local_pick)) {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "audio/*"; addCategory(Intent.CATEGORY_OPENABLE)
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            },7)
        }
        add(inputs,folder); add(inputs,picker!!); root.addView(inputs)
        status = label(getString(R.string.preview_short), 12f, muted).apply { gravity = Gravity.CENTER; maxLines = 1 }
        root.addView(status)
        val container = if (wide) root else ScrollView(this).apply { addView(root); isFillViewport = true }
        if (Build.VERSION.SDK_INT >= 30) container.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout())
            view.setPadding(bars.left + if(wide) dp(12) else 0,bars.top + if(wide) dp(6) else 0,bars.right + if(wide) dp(12) else 0,bars.bottom + if(wide) dp(6) else 0)
            insets
        }
        setContentView(container)
        refresh()
    }

    private fun showQueue() {
        val p = controller ?: return
        val titles = Array(p.mediaItemCount) { i -> p.getMediaItemAt(i).mediaMetadata.title?.toString() ?: getString(R.string.local_audio) }
        AlertDialog.Builder(this).setTitle(R.string.queue_title).setSingleChoiceItems(titles,p.currentMediaItemIndex) { dialog,index ->
            p.seekToDefaultPosition(index); p.play(); dialog.dismiss()
        }.setNegativeButton(android.R.string.cancel,null).show()
    }

    private fun updateProgress() {
        val p = controller
        val duration = p?.duration ?: 0L
        val position = p?.currentPosition ?: 0L
        progress.isEnabled = duration > 0 && p?.isCurrentMediaItemSeekable == true
        if (!seeking) progress.progress = if(duration > 0) (position.coerceIn(0,duration)*1000/duration).toInt() else 0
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
        timer.post(tick)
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
        timer.removeCallbacks(tick)
        ++connectionGeneration
        controller?.removeListener(listener)
        controller = null
        disconnect?.invoke()
        disconnect = null
        super.onStop()
    }

    override fun onDestroy() {
        scanGeneration++
        worker.shutdownNow()
        super.onDestroy()
    }

    @Deprecated("Compatibility with Android's document picker")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if (requestCode !in 7..8 || resultCode != RESULT_OK || data == null) return
        val uris = mutableListOf<Uri>()
        data.clipData?.let { clip -> for(i in 0 until clip.itemCount) uris.add(clip.getItemAt(i).uri) }
        if(uris.isEmpty()) data.data?.let { uris.add(it) }
        val selected = uris.distinct().filter { it.scheme == "content" }
        if(selected.isEmpty()) return
        selected.forEach { uri ->
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            catch (_: SecurityException) { }
        }
        val generation = ++scanGeneration
        scanning = true; scanMessage = null; refresh()
        worker.execute {
            val result = runCatching {
                val tracks = if(requestCode == 8) LocalLibrary.folderTracks(contentResolver,selected.first())
                    else selected.mapNotNull { LocalLibrary.fileTrack(contentResolver,it) }
                tracks.sortedWith { x,y -> LocalLibrary.compareNames(x.name,y.name) }.map { track ->
                    MediaItem.Builder().setUri(track.uri).setMediaId(track.uri.toString())
                        .setMediaMetadata(MediaMetadata.Builder().setTitle(LocalLibrary.cleanTitle(track.name)).build()).build()
                }
            }
            runOnUiThread {
                if(isDestroyed || generation != scanGeneration) return@runOnUiThread
                scanning = false
                val items = result.getOrNull().orEmpty()
                if(items.isEmpty()) scanMessage = getString(if(result.isFailure) R.string.folder_error else R.string.empty_folder)
                else { scanMessage = null; pendingItems = items; loadPending() }
                refresh()
            }
        }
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
        val count = p?.mediaItemCount ?: 0
        now.text = p?.mediaMetadata?.title?.toString()?.let { LocalLibrary.cleanTitle(it) } ?: getString(R.string.no_track)
        detail.text = if(count > 0) p?.playerError?.let { getString(R.string.playback_error,it.errorCodeName) }
            ?: p?.mediaMetadata?.artist?.toString() ?: getString(R.string.local_audio)
            else getString(R.string.catalog_pending)
        status.text = when {
            scanning -> getString(R.string.scanning)
            scanMessage != null -> scanMessage
            else -> getString(R.string.preview_short)
        }
        play.isEnabled = count > 0
        previous.isEnabled = p?.hasPreviousMediaItem() == true
        next.isEnabled = p?.hasNextMediaItem() == true
        shuffle.isEnabled = count > 1
        queue.isEnabled = count > 0
        picker?.isEnabled = p != null && !scanning
        folder.isEnabled = p != null && !scanning
        play.setImageResource(if(p?.playWhenReady == true) R.drawable.ic_pause else R.drawable.ic_play)
        play.contentDescription = getString(if(p?.playWhenReady == true) R.string.pause else R.string.play)
        shuffle.text = getString(if(p?.shuffleModeEnabled == true) R.string.shuffle_on else R.string.shuffle_off)
        queue.text = getString(R.string.queue_count,count)
        val bytes = p?.mediaMetadata?.artworkData
        if(bytes !== artwork) {
            artwork = bytes
            val bitmap = bytes?.takeIf { it.size <= 8_000_000 }?.let {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(it,0,it.size,bounds)
                var sample = 1
                while(maxOf(bounds.outWidth,bounds.outHeight)/sample > 900) sample *= 2
                BitmapFactory.decodeByteArray(it,0,it.size,BitmapFactory.Options().apply { inSampleSize = sample })
            }
            if(bitmap != null) cover.setImageBitmap(bitmap) else cover.setImageResource(R.mipmap.ic_launcher)
        }
        updateProgress()
    }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
