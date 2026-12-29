package pt.jindungo.radio

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.AudioManager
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
import android.view.ViewGroup
import com.bumptech.glide.Glide
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import java.util.concurrent.Executor

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class MainActivity : Activity(), EmbedMediaService.Controls {
    private var updates: UpdateCenter? = null
    private fun updateCenter(): UpdateCenter = updates ?: UpdateCenter(this).also { updates = it }
    private var controller: MediaController? = null
    private var disconnect: (() -> Unit)? = null
    private var connectionGeneration = 0
    private var pendingItems: List<MediaItem>? = null
    private lateinit var now: TextView
    private lateinit var detail: TextView
    private lateinit var play: ImageButton
    private lateinit var previous: ImageButton
    private lateinit var next: ImageButton
    private lateinit var shuffle: ImageButton
    private lateinit var artistLabel: TextView
    private lateinit var cover: ImageView
    private lateinit var queue: Button
    private lateinit var progress: SeekBar
    private lateinit var status: TextView
    private lateinit var times: TextView
    private lateinit var miniTitle: TextView
    private lateinit var miniArtist: TextView
    private lateinit var miniPlay: ImageButton
    private lateinit var miniPrevious: ImageButton
    private lateinit var miniNext: ImageButton
    private lateinit var profileButton: LinearLayout
    private var queueList: ListView? = null
    private var queueSignature = ""
    private var localView = false
    private var offlineView = false
    private var localItems: List<MediaItem> = emptyList()
    private lateinit var localPick: Button
    private lateinit var miniCover: ImageView
    private lateinit var artistAvatar: ImageView
    private var loadedAvatarHandle: String? = null
    private var liveAvatarHandle: String? = null
    private var liveAvatarUrl: String? = null
    private lateinit var subtitle: TextView
    private var metadataOnly = false
    private var selectedMetadata: PublicCatalog.Track? = null
    private lateinit var playerHost: FrameLayout
    private lateinit var nativePlayer: View
    private var embedPanel: LinearLayout? = null
    private var embedWeb: android.webkit.WebView? = null
    private val retiringEmbeds = mutableSetOf<android.webkit.WebView>()
    private var queuedEmbedLoad: Pair<android.webkit.WebView,String>? = null
    private var embedPageReadyAt: Long? = null
    private var embedTrackId: String? = null
    private var embedState = "unknown"
    private var embedSeenPlaying = false
    private var embedAutoplayPending = false
    private var embedMessage: TextView? = null
    private lateinit var profileHandle: TextView
    private val autoplay = EmbedAutoplay()
    private var embedLastCommand = "none"
    private var embedLastObservation = "none"
    private var embedFailedObservation = "none"
    private var embedFailedCommand = "none"
    private var embedPollBusy = false
    private var embedCommandBusy = false
    private var embedBufferEvents = 0
    private var embedStallEvents = 0
    private var embedLastTransport = "none"
    private var embedPollStarted = 0L
    private var embedPollSequence = 0L
    private var embedCommandSequence = 0L
    private var embedCommandStarted = 0L
    private var embedTracks: List<PublicCatalog.Track> = emptyList()
    private var embedShuffle = false
    private var embedBack: ImageButton? = null
    private var embedNext: ImageButton? = null
    private var embedRandom: ImageButton? = null
    private var localLoaded = false
    private var selectedSection = 0
    private var catalogRows: List<PublicCatalog.Entry> = emptyList()
    private lateinit var libraryPanel: LinearLayout
    private lateinit var playerView: View
    private lateinit var catalogMessage: TextView
    private var albumFallback: LinearLayout? = null
    private var pendingAlbumArtist: String? = null
    private var localAlbumCatalog = false
    private lateinit var catalogHeading: TextView
    private lateinit var navButtons: ArrayList<Button>
    private var largeScreen = false
    private var compactDashboard = false
    private var browsing = true
    private var collectionTracks: List<PublicCatalog.Track>? = null
    private var catalogGeneration = 0
    private var catalogTask: java.util.concurrent.Future<*>? = null
    private val catalogWorker = Executors.newSingleThreadExecutor()
    private var catalogState = ""
    private var catalogLoading = false
    private var catalogLoaded = 0
    private var catalogTotal = 0
    private var catalogQueueGeneration = -1
    private lateinit var catalogProgress: ProgressBar
    private var remoteCover: String? = null
    private var pendingIndex = 0
    private val worker = Executors.newSingleThreadExecutor()
    private var scanGeneration = 0
    private var scanning = false
    private var scanMessage: String? = null
    private var artwork: ByteArray? = null
    private var seeking = false
    private val timer = Handler(Looper.getMainLooper())
    private var activityVisible = false
    private var nativeSpectrum: SpectrumView? = null
    private var embedSpectrum: SpectrumView? = null
    private var spectrumEnabled = false
    private val spectrumCapture = SpectrumCapture {
        Toast.makeText(this,R.string.spectrum_unavailable,Toast.LENGTH_SHORT).show()
    }
    private fun changeVolume(direction: Int) {
        try {
            val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if(audio.isVolumeFixed) {
                Toast.makeText(this,R.string.volume_fixed,Toast.LENGTH_SHORT).show()
                return
            }
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,direction,AudioManager.FLAG_SHOW_UI)
        } catch(_: RuntimeException) {
            Toast.makeText(this,R.string.volume_fixed,Toast.LENGTH_SHORT).show()
        }
    }
    private fun volumeButton(up: Boolean) = transport(
        if(up) R.drawable.ic_volume_up else R.drawable.ic_volume_down,
        if(up) R.string.volume_up else R.string.volume_down
    ) { changeVolume(if(up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER) }.apply { isEnabled = true }

    private fun spectrumStrip(embedded: Boolean): View {
        val bars = SpectrumView(this)
        if(embedded) embedSpectrum = bars else nativeSpectrum = bars
        val toggle = button("EQ") { toggleSpectrum() }.apply {
            contentDescription = getString(R.string.spectrum_toggle)
            textSize = 10f; minHeight = 0; minimumHeight = 0
            minWidth = 0; minimumWidth = 0
        }
        return LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(bars,LinearLayout.LayoutParams(0,dp(22),1f).apply { rightMargin = dp(4) })
            addView(toggle,LinearLayout.LayoutParams(dp(44),dp(32)))
        }
    }
    private fun toggleSpectrum() {
        if(spectrumEnabled) { setSpectrumEnabled(false); return }
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            setSpectrumEnabled(true)
        } else AlertDialog.Builder(this).setTitle(R.string.spectrum_toggle)
            .setMessage(R.string.spectrum_permission)
            .setPositiveButton(android.R.string.ok) { _,_ ->
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),94)
            }
            .setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun setSpectrumEnabled(enabled: Boolean) {
        spectrumEnabled = enabled
        getSharedPreferences("radio",MODE_PRIVATE).edit().putBoolean("spectrum_enabled",enabled).apply()
        spectrumCapture.resetFailure()
        refreshSpectrum()
        Toast.makeText(this,if(enabled) R.string.spectrum_enabled else R.string.spectrum_disabled,Toast.LENGTH_SHORT).show()
    }
    override fun onRequestPermissionsResult(requestCode: Int,permissions: Array<out String>,grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode,permissions,grantResults)
        if(requestCode == 94 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) setSpectrumEnabled(true)
    }
    private fun refreshSpectrum() {
        val view = if(embedWeb != null) embedSpectrum.takeIf { embedState == "playing" }
            else nativeSpectrum.takeIf { controller?.isPlaying == true && selectedMetadata == null }
        val allowed = activityVisible && spectrumEnabled &&
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        spectrumCapture.update(view?.takeIf { allowed && it.isShown && it.isAttachedToWindow })
    }
    private val tick = object : Runnable {
        override fun run() {
            if(activityVisible) { updateProgress(); refreshSpectrum() }
            pollEmbed()
            if(activityVisible || embedWeb != null) timer.postDelayed(this, if(embedAutoplayPending) 750L else 1500L)
        }
    }
    private val red = Color.rgb(209, 32, 39)
    private val surface = Color.rgb(24, 21, 25)
    private val muted = Color.rgb(182, 180, 187)
    private fun rounded(color: Int, radius: Int = 14) = GradientDrawable().apply {
        colors = if(color == red) intArrayOf(Color.rgb(255,49,46),Color.rgb(210,5,20),Color.rgb(96,0,9)) else intArrayOf(color,Color.argb(225,9,6,9)); orientation = GradientDrawable.Orientation.TOP_BOTTOM; cornerRadius = dp(radius).toFloat(); setStroke(dp(if(color == red) 2 else 1), if (color == red) Color.rgb(255,96,88) else Color.rgb(82,38,44))
    }
    private fun touch(color: Int, radius: Int = 14) =
        RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), rounded(color, radius), null)
    private fun button(value: String, action: () -> Unit) = Button(this).apply {
        text = value; textSize = 13f; isAllCaps = false; setTypeface(null,Typeface.BOLD)
        setTextColor(Color.WHITE); background = touch(surface,26)
        minimumHeight = dp(48); minHeight = dp(48)
        setPadding(dp(6), 0, dp(6), 0)
        setOnClickListener { action() }
    }
    private fun neonCircle() = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(Color.rgb(211,15,27),Color.rgb(100,0,12),Color.rgb(22,4,9))).apply {
        shape = GradientDrawable.OVAL
        setStroke(dp(2),Color.rgb(255,77,70))
    }
    private fun transport(icon: Int, description: Int, primary: Boolean = false, action: () -> Unit) =
        ImageButton(this).apply {
            setImageResource(icon); scaleType = ImageView.ScaleType.CENTER
            contentDescription = getString(description); background = if(primary) RippleDrawable(ColorStateList.valueOf(0x44FFFFFF),neonCircle(),null) else touch(surface,26)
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
        override fun onEvents(player: Player, events: Player.Events) {
            if(selectedMetadata != null && player.playWhenReady && player.mediaItemCount > 0) {
                closeSunoEmbed(); selectedMetadata = null; embedTracks = emptyList()
            }
            refresh()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        spectrumEnabled = getSharedPreferences("radio",MODE_PRIVATE).getBoolean("spectrum_enabled",false) &&
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        buildUi(false,resources.configuration)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        buildUi(true,newConfig)
    }

    // Keep the live WebView and selection; rebuild only the surrounding views.
    private fun buildUi(reflow: Boolean, config: Configuration) {
        val retainedPanel = if(reflow) embedPanel else null
        val retainedHeading = if(reflow) catalogHeading.text.toString() else null
        val retainedSubtitle = if(reflow) subtitle.text.toString() else ""
        val first = if(reflow) queueList?.firstVisiblePosition ?: 0 else 0
        val top = if(reflow) queueList?.getChildAt(0)?.top ?: 0 else 0
        if(reflow) {
            spectrumCapture.stop()
            retainedPanel?.let { (it.parent as? ViewGroup)?.removeView(it) }
            loadedAvatarHandle = null; remoteCover = null; artwork = null; queueSignature = ""
        }
        val prefs = getSharedPreferences("radio", MODE_PRIVATE)
        val wide = config.orientation == Configuration.ORIENTATION_LANDSCAPE
        val screenW = config.screenWidthDp
        val screenH = config.screenHeightDp
        val metrics = DashboardLayout.metrics(screenW,screenH,wide)
        val large = metrics.threeColumns
        compactDashboard = metrics.compact
        largeScreen = large
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(4),dp(3),dp(4),dp(3))
            background = NeonDashboardBackground()
        }
        fun label(value: String, size: Float, color: Int = Color.WHITE) = TextView(this).apply {
            text = value; textSize = size; setTextColor(color); gravity = Gravity.CENTER_VERTICAL
            maxLines = 2; ellipsize = TextUtils.TruncateAt.END
        }
        fun add(row: LinearLayout, view: View, weight: Float = 1f, height: Int = 48) {
            row.addView(view,LinearLayout.LayoutParams(0,dp(height),weight).apply { setMargins(dp(3),dp(2),dp(3),dp(2)) })
        }
        fun panel(view: LinearLayout) { view.background = rounded(Color.argb(150,14,7,10),14); view.setPadding(dp(4),dp(3),dp(4),dp(3)) }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val headerHeight = metrics.headerHeight
        val footerHeight = metrics.footerHeight
        header.addView(ImageView(this).apply { setImageResource(R.mipmap.ic_launcher); scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = "Radio Jindungo" },LinearLayout.LayoutParams(dp(if(wide) 32 else 36),dp(if(wide) 32 else 36)))
        header.addView(label("RADIO JINDUNGO",if(wide) 14f else 17f).apply {
            setTypeface(null,Typeface.BOLD); maxLines = 1; setPadding(dp(5),0,0,0)
        },LinearLayout.LayoutParams(0,-2,1f))
        artistLabel = label(RadioPreferences.artistHandle(prefs.getString("artist",RadioPreferences.DEFAULT_ARTIST).orEmpty()) ?: RadioPreferences.DEFAULT_ARTIST,13f,muted)
        artistAvatar = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP; background = rounded(surface,12); clipToOutline = true
            setImageResource(R.drawable.ic_artist_avatar); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        profileHandle = label(artistLabel.text.toString(),if(wide) 12f else 13f).apply {
            maxLines = 1; setTypeface(null,Typeface.BOLD); gravity = Gravity.CENTER
        }
        profileButton = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; background = touch(Color.rgb(79,11,21),10)
            setPadding(dp(6),0,dp(6),0)
            addView(artistAvatar,LinearLayout.LayoutParams(dp(36),dp(36)).apply { rightMargin = dp(6) })
            addView(profileHandle,LinearLayout.LayoutParams(0,-2,1f))
            setOnClickListener { chooseArtist() }
        }
        refreshArtistAvatar()
        if(wide) header.addView(profileButton,LinearLayout.LayoutParams(dp((screenW * 0.23f).toInt().coerceIn(118,210)),dp(headerHeight)).apply { rightMargin = dp(4) })
        if(wide) listOf(volumeButton(false),volumeButton(true)).forEach {
            header.addView(it,LinearLayout.LayoutParams(dp(48),dp(headerHeight)).apply { rightMargin = dp(3) })
        }
        header.addView(button(if(wide) "⚙" else getString(R.string.settings)) { showSettings() }.apply {
            contentDescription = getString(R.string.settings); background = touch(surface,10)
        },LinearLayout.LayoutParams(if(wide) dp(48) else -2,dp(headerHeight)))
        root.addView(header,LinearLayout.LayoutParams(-1,dp(headerHeight)))
        if(!wide) root.addView(profileButton,LinearLayout.LayoutParams(-1,dp(48)))
        val main = LinearLayout(this).apply { orientation = if(wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
        val nav = LinearLayout(this).apply { orientation = if(large) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL; gravity = if(large) Gravity.TOP else Gravity.CENTER_VERTICAL }
        if(large && metrics.brandHeight > 0) {
            val brand = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "Radio Jindungo"
                setFallbackArt(this)
            }
            nav.addView(brand,LinearLayout.LayoutParams(-1,dp(metrics.brandHeight)).apply { bottomMargin = dp(4) })
        }
        navButtons = arrayListOf<Button>()
        val navNames = intArrayOf(R.string.songs,R.string.albums,R.string.playlists,R.string.local_player)
        val navIcons = intArrayOf(R.drawable.ic_music_note,R.drawable.ic_album_disc,R.drawable.ic_playlist_lines,R.drawable.ic_offline_folder)
        navNames.forEachIndexed { index,res ->
            val item = button(if(index == 3) "LOCAL" else getString(res)) {
                if(index == 3) openLocalLibrary()
                else {
                    selectedSection = index
                    navButtons.forEachIndexed { i,v -> v.background = touch(if(i == index) red else surface,10) }
                    showCatalogSection(index)
                }
            }
            navButtons.add(item); item.background = touch(if(index == 0) red else surface,10)
            val navIcon = getDrawable(navIcons[index])!!.mutate().apply { setBounds(0,0,dp(if(wide) 18 else 15),dp(if(wide) 18 else 15)) }
            item.setCompoundDrawables(navIcon,null,null,null)
            item.compoundDrawablePadding = dp(4)
            item.textSize = if(compactDashboard) 11f else if(large) 13f else 10f
            item.maxLines = 2
            item.gravity = if(large) Gravity.CENTER_VERTICAL or Gravity.START else Gravity.CENTER
            item.setPadding(dp(if(large) 7 else 3),0,dp(3),0)
            if(large) nav.addView(item,LinearLayout.LayoutParams(-1,dp(metrics.navHeight)).apply { bottomMargin = dp(3) })
            else add(nav,item,1f,48)
        }
        // SUNO is an external shortcut, not a catalog section. Keep it
        // outside navButtons so the four existing selection indices stay intact.
        val sunoShortcut = button("SUNO") { openSuno() }.apply {
            contentDescription = "SUNO"
            background = touch(Color.rgb(79,11,21),10)
            textSize = if(compactDashboard) 11f else 13f
            maxLines = 1
            minWidth = 0
            minimumWidth = 0
            gravity = Gravity.CENTER
            setPadding(dp(3),0,dp(3),0)
        }
        if(large) {
            nav.addView(sunoShortcut,LinearLayout.LayoutParams(-1,dp(metrics.navHeight)).apply { bottomMargin = dp(3) })
            main.addView(ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = false; addView(nav,FrameLayout.LayoutParams(-1,-2)) },LinearLayout.LayoutParams(dp(metrics.navWidth),-1).apply { rightMargin = dp(4) })
        } else {
            root.addView(nav)
            // Portrait has a horizontal navigation row, so place SUNO below it
            // rather than squeezing the original four touch targets.
            val shortcutRow = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(sunoShortcut,LinearLayout.LayoutParams(0,dp(metrics.navHeight),1f))
                listOf(volumeButton(false),volumeButton(true)).forEach {
                    addView(it,LinearLayout.LayoutParams(dp(48),dp(metrics.navHeight)).apply { leftMargin = dp(3) })
                }
            }
            root.addView(shortcutRow,LinearLayout.LayoutParams(-1,dp(metrics.navHeight)).apply { setMargins(dp(3),dp(2),dp(3),dp(3)) })
        }
        val player = LinearLayout(this).apply { orientation = if(wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; panel(this) }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        cover = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = getString(R.string.no_artwork)
            background = rounded(surface,14); clipToOutline = true
        }
        setFallbackArt(cover)
        val size = (screenW - 100).coerceIn(130,300)
        // The cover is bounded by the measured column, not by raw screen pixels.
        if(wide) { cover.adjustViewBounds = true; cover.background = null; cover.clipToOutline = false; left.addView(cover,LinearLayout.LayoutParams(-1,-1)) }
        else left.addView(cover,LinearLayout.LayoutParams(dp(size),dp(size)))
        player.addView(left,if(wide) LinearLayout.LayoutParams(0,-1,0.37f) else LinearLayout.LayoutParams(-1,-2))
        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(6),dp(2),dp(6),dp(2)) }
        now = label(getString(R.string.no_track),if(compactDashboard) 15f else if(wide) 19f else 24f).apply { setTypeface(null,Typeface.BOLD) }
        detail = label(getString(R.string.catalog_pending),if(compactDashboard) 11f else 13f,muted).apply { maxLines = if(wide) 1 else 2 }
        right.addView(now); right.addView(detail)
        progress = SeekBar(this).apply {
            max = 1000; isEnabled = false; progressTintList = ColorStateList.valueOf(Color.rgb(255,39,43)); progressBackgroundTintList = ColorStateList.valueOf(Color.rgb(85,67,71)); thumbTintList = ColorStateList.valueOf(Color.WHITE)
            contentDescription = getString(R.string.seek)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(bar: SeekBar) { seeking = true }
                override fun onProgressChanged(bar: SeekBar,value: Int,fromUser: Boolean) {}
                override fun onStopTrackingTouch(bar: SeekBar) {
                    controller?.let { p -> if(p.duration > 0 && p.isCurrentMediaItemSeekable) p.seekTo(p.duration * bar.progress / 1000L) }
                    seeking = false
                }
            })
        }
        right.addView(progress,LinearLayout.LayoutParams(-1,dp(if(compactDashboard) 24 else 28)))
        right.addView(spectrumStrip(false),LinearLayout.LayoutParams(-1,dp(32)))
        times = label("0:00 / 0:00",12f,muted).apply { gravity = Gravity.END }
        right.addView(times)
        val controls = LinearLayout(this).apply { gravity = Gravity.CENTER }
        previous = transport(R.drawable.ic_previous,R.string.previous) { stepTrack(-1) }
        play = transport(R.drawable.ic_play,R.string.play,true) { togglePlayback() }
        next = transport(R.drawable.ic_next,R.string.next) { stepTrack(1) }
        val mainPlaySize = metrics.playSize
        add(controls,previous,1f,48)
        controls.addView(play,LinearLayout.LayoutParams(dp(mainPlaySize),dp(mainPlaySize)).apply { setMargins(dp(2),dp(1),dp(2),dp(1)) })
        add(controls,next,1f,48)
        if(wide) { previous.background = touch(Color.TRANSPARENT,8); next.background = touch(Color.TRANSPARENT,8) }
        right.addView(controls)
        val options = LinearLayout(this)
        shuffle = transport(R.drawable.ic_shuffle,R.string.shuffle_off) { toggleShuffle() }
        queue = button(getString(R.string.queue_count,0)) { showQueue() }
        if(wide) {
            queue.textSize = 11f
            shuffle.background = touch(surface,10); queue.background = touch(surface,10)
        }
        options.gravity = Gravity.CENTER
        options.addView(shuffle,LinearLayout.LayoutParams(dp(48),dp(48)).apply { rightMargin = dp(4) })
        add(options,queue,1f,48); right.addView(options)
        player.addView(right,if(wide) LinearLayout.LayoutParams(0,-2,0.63f) else LinearLayout.LayoutParams(-1,-2))
        nativePlayer = if(wide) player else ScrollView(this).apply { addView(player); isFillViewport = true; isVerticalScrollBarEnabled = false }
        playerHost = FrameLayout(this).apply { addView(nativePlayer,FrameLayout.LayoutParams(-1,-1)) }
        playerView = playerHost
        main.addView(playerView,if(wide) LinearLayout.LayoutParams(0,-1,0.64f) else LinearLayout.LayoutParams(-1,-1))
        libraryPanel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; panel(this) }
        val libraryHeader = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        catalogHeading = label(getString(R.string.songs),if(compactDashboard) 14f else 17f).apply { setTypeface(null,Typeface.BOLD); maxLines = 1 }
        libraryHeader.addView(catalogHeading,LinearLayout.LayoutParams(0,-2,1f))
        libraryHeader.addView(button("↻") { if(offlineView) restoreLocal() else if(localView) refresh() else showCatalogSection(selectedSection) }.apply { contentDescription = getString(R.string.refresh_catalog); textSize = 24f },LinearLayout.LayoutParams(dp(48),dp(48)))
        localPick = button("+") { showLocalSources() }.apply { contentDescription = getString(R.string.folder_pick); textSize = 23f; visibility = View.GONE }
        libraryHeader.addView(localPick,LinearLayout.LayoutParams(dp(48),dp(48)))
        libraryPanel.addView(libraryHeader)
        subtitle = label("",11f,Color.rgb(255,115,112)).apply { setPadding(dp(3),0,dp(3),dp(2)); maxLines = 1; visibility = View.VISIBLE }
        libraryPanel.addView(subtitle)
        catalogMessage = label("",if(wide) 11f else 13f,muted).apply { maxLines = if(wide) 2 else 4 }
        libraryPanel.addView(catalogMessage)
        albumFallback = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            addView(button(getString(R.string.album_source)) { configureAlbumSource() },
                LinearLayout.LayoutParams(0,dp(48),1f).apply { rightMargin = dp(3) })
            addView(button(getString(R.string.album_import)) { pickAlbumManifest() },
                LinearLayout.LayoutParams(0,dp(48),1f))
        }
        libraryPanel.addView(albumFallback)
        catalogProgress = ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true; visibility = View.GONE
            progressTintList = ColorStateList.valueOf(red)
            indeterminateTintList = ColorStateList.valueOf(red)
        }
        libraryPanel.addView(catalogProgress,LinearLayout.LayoutParams(-1,dp(8)))
        queueList = ListView(this).apply {
            divider = null; dividerHeight = dp(2); clipToPadding = false; setPadding(dp(1),dp(1),dp(1),dp(2)); isVerticalScrollBarEnabled = true
            setOnItemClickListener { _,_,index,_ ->
                if(offlineView) playLocal(index)
                else if(localView) controller?.let { p -> if(index < p.mediaItemCount) { p.seekToDefaultPosition(index); p.play(); showPlayer() } }
                else selectCatalogEntry(index)
            }
        }
        libraryPanel.addView(queueList,LinearLayout.LayoutParams(-1,0,1f))
        main.addView(libraryPanel,when {
            large -> LinearLayout.LayoutParams(0,-1,0.36f).apply { leftMargin = dp(4) }
            wide -> LinearLayout.LayoutParams(0,-1,1f)
            else -> LinearLayout.LayoutParams(-1,-1)
        })
        root.addView(main,LinearLayout.LayoutParams(-1,0,1f))
        val footer = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(0xEA510A15.toInt(),0xDF140407.toInt(),0xED6C0814.toInt())).apply { cornerRadius = dp(18).toFloat(); setStroke(dp(2),Color.rgb(237,45,52)) }; setPadding(dp(4),0,dp(4),0) }
        miniCover = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = rounded(surface,10); clipToOutline = true; setImageResource(R.drawable.ic_empty_cover); setOnClickListener { showPlayer() } }
        footer.addView(miniCover,LinearLayout.LayoutParams(dp(if(wide) 36 else 44),dp(if(wide) 36 else 44)).apply { rightMargin = dp(5) })
        miniTitle = label(getString(R.string.no_track),13f).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setTypeface(null,Typeface.BOLD); setOnClickListener { showPlayer() } }
        miniArtist = label("",12f,muted).apply { maxLines = 1; setOnClickListener { showPlayer() } }
        footer.addView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(miniTitle); addView(miniArtist) },LinearLayout.LayoutParams(0,-2,1f))
        miniPrevious = transport(R.drawable.ic_previous,R.string.previous) { stepTrack(-1) }
        miniPlay = transport(R.drawable.ic_play,R.string.play,true) { togglePlayback(false) }
        miniNext = transport(R.drawable.ic_next,R.string.next) { stepTrack(1) }
        listOf(miniPrevious,miniPlay,miniNext).forEach {
            footer.addView(it,LinearLayout.LayoutParams(dp(48),dp(48)).apply { leftMargin = dp(3) })
        }
        root.addView(footer,LinearLayout.LayoutParams(-1,dp(footerHeight)).apply { topMargin = dp(3) })
        status = label(getString(R.string.catalog_pending),12f,muted).apply { gravity = Gravity.CENTER; maxLines = 1; visibility = View.GONE }
        // Status belongs to the library or player, never a duplicate line below the footer.
        val container = root
        if(Build.VERSION.SDK_INT >= 30) container.setOnApplyWindowInsetsListener { view,insets ->
            val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout())
            view.setPadding(bars.left + dp(4),bars.top + dp(3),bars.right + dp(4),bars.bottom + dp(3))
            insets
        }
        if(retainedPanel != null) {
            nativePlayer.visibility = View.GONE
            playerHost.addView(retainedPanel,FrameLayout.LayoutParams(-1,-1))
        }
        setContentView(container)
        if(reflow) {
            catalogHeading.text = retainedHeading.orEmpty(); subtitle.text = retainedSubtitle
            localPick.visibility = if(offlineView) View.VISIBLE else View.GONE
            navButtons.forEachIndexed { i,v -> v.background = touch(if(i == (if(offlineView) 3 else selectedSection)) red else surface,10) }
            updatePanels(); refresh()
            queueList?.setSelectionFromTop(first,top)
        } else showCatalogSection(0)
    }

    private fun setFallbackArt(view: ImageView) {
        try {
            val image = assets.open("branding/radio-jindungo.webp").use { android.graphics.drawable.Drawable.createFromStream(it,null) }
            if(image != null) { view.setImageDrawable(image); return }
        } catch (_: java.io.IOException) { }
        view.setImageResource(R.drawable.ic_empty_cover)
    }

    private fun togglePlayback(revealPlayer: Boolean = true) {
        val preview = selectedMetadata
        if(preview != null && SunoEmbed.url(preview.id) != null) {
            if(embedTrackId == preview.id) {
                if(revealPlayer) showPlayer()
                if(embedState == "playing" || embedAutoplayPending) requestEmbedPause() else requestEmbedPlay()
            } else showSunoEmbed(preview,revealPlayer)
            return
        }
        controller?.let { p ->
            if(p.playWhenReady) p.pause() else if(p.mediaItemCount > 0) {
                if(p.playbackState == Player.STATE_ENDED) p.seekToDefaultPosition(p.currentMediaItemIndex)
                p.play()
            }
        }
    }

    private fun stepTrack(direction: Int) {
        val selected = selectedMetadata
        if(selected == null) {
            if(direction < 0) controller?.seekToPreviousMediaItem() else controller?.seekToNextMediaItem()
            return
        }
        val index = embedTracks.indexOfFirst { it.id == selected.id }
        val nextIndex = EmbedSelection.nextIndex(embedTracks.size,index,direction,embedShuffle)
        if(nextIndex == null) return
        playCatalog(embedTracks,nextIndex,revealPlayer=false)
    }

    private fun toggleShuffle() {
        if(selectedMetadata != null) { embedShuffle = !embedShuffle; refresh() }
        else controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    }

    private fun finishRetirement(web: android.webkit.WebView) {
        if(!retiringEmbeds.remove(web)) return
        web.stopLoading(); web.onPause()
        (web.parent as? ViewGroup)?.removeView(web)
        web.destroy()
        if(retiringEmbeds.isEmpty()) {
            val queued = queuedEmbedLoad
            queuedEmbedLoad = null
            if(queued != null && embedWeb === queued.first && !isDestroyed && !isFinishing)
                queued.first.loadUrl(queued.second)
        }
    }

    private fun retireEmbed(web: android.webkit.WebView, id: String?) {
        retiringEmbeds.add(web)
        // Explicitly stop the old audio before the next provider document is
        // loaded. The deadline also handles a non-responsive renderer.
        timer.postDelayed({ finishRetirement(web) },400L)
        if(id != null && SunoEmbed.isExactPlayer(web.url.orEmpty(),id)) {
            web.evaluateJavascript(EmbedControl.RETIRE) { finishRetirement(web) }
        } else finishRetirement(web)
    }

    private fun closeSunoEmbed(keepMediaSession: Boolean = false) {
        if(!keepMediaSession) EmbedMediaService.clear(this,this)
        spectrumCapture.stop()
        embedSpectrum = null
        val web = embedWeb
        val oldId = embedTrackId
        queuedEmbedLoad = null
        embedPageReadyAt = null
        embedWeb = null
        embedTrackId = null
        embedState = "unknown"; embedSeenPlaying = false; embedAutoplayPending = false; embedMessage = null
        autoplay.cancel(); embedPollBusy = false; embedCommandBusy = false
        embedPollSequence++; embedPollStarted = 0L; embedBufferEvents = 0; embedStallEvents = 0
        embedCommandSequence++; embedCommandStarted = 0L
        embedBack = null; embedNext = null; embedRandom = null
        if(web != null) retireEmbed(web,oldId)
        embedPanel?.let { playerHost.removeView(it) }
        embedPanel = null
        if(::nativePlayer.isInitialized) nativePlayer.visibility = View.VISIBLE
    }

    // The provider-owned player occupies the centre column; its own Play,
    // Pause and seek remain visible and are controlled exclusively by Suno.
    private fun showSunoEmbed(track: PublicCatalog.Track,revealPlayer: Boolean = true) {
        val url = SunoEmbed.url(track.id) ?: return
        if(embedTrackId == track.id) { if(revealPlayer) showPlayer(); if(embedState != "playing") requestEmbedPlay(); return }
        closeSunoEmbed(keepMediaSession = true)
        controller?.pause()
        embedAutoplayPending = true
        embedLastCommand = "none"; embedLastObservation = "none"
        embedFailedObservation = "none"; embedFailedCommand = "none"
        autoplay.start(android.os.SystemClock.elapsedRealtime())
        val message = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 12f
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(6),dp(2),dp(6),dp(2))
            text = getString(R.string.embed_inline_notice)
        }
        val web = android.webkit.WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            // A user selected a track or pressed a transport button explicitly.
            // Do not disable any Suno access restriction or supply credentials.
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this,false)
            setOnTouchListener { _,event ->
                if(event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
                    autoplay.cancel(); embedAutoplayPending = false
                    embedPollSequence++; embedPollBusy = false
                    embedCommandSequence++; embedCommandBusy = false
                    syncEmbedMedia()
                }
                false
            }
            webViewClient = object : android.webkit.WebViewClient() {
                override fun shouldOverrideUrlLoading(view: android.webkit.WebView,request: android.webkit.WebResourceRequest): Boolean {
                    if(!request.isForMainFrame) return false
                    return !SunoEmbed.isExactPlayer(request.url.toString(),track.id)
                }
                @Suppress("DEPRECATION")
                override fun shouldOverrideUrlLoading(view: android.webkit.WebView,url: String): Boolean =
                    !SunoEmbed.isExactPlayer(url,track.id)
                override fun onPageCommitVisible(view: android.webkit.WebView,url: String) {
                    if(embedWeb === view && SunoEmbed.isExactPlayer(url,track.id)) {
                        if(embedPageReadyAt == null) embedPageReadyAt = android.os.SystemClock.elapsedRealtime()
                        pollEmbed()
                    }
                }
                override fun onPageFinished(view: android.webkit.WebView,url: String) {
                    if(embedWeb === view && SunoEmbed.isExactPlayer(url,track.id)) {
                        if(embedPageReadyAt == null) embedPageReadyAt = android.os.SystemClock.elapsedRealtime()
                        pollEmbed()
                    }
                }
                override fun onReceivedError(view: android.webkit.WebView,request: android.webkit.WebResourceRequest,error: android.webkit.WebResourceError) {
                    if(request.isForMainFrame && embedWeb === view) { embedAutoplayPending = false; autoplay.cancel(); embedState = "unknown"; message.setText(R.string.embed_unavailable); syncEmbedMedia() }
                }
                override fun onReceivedHttpError(view: android.webkit.WebView,request: android.webkit.WebResourceRequest,errorResponse: android.webkit.WebResourceResponse) {
                    if(request.isForMainFrame && embedWeb === view) { embedAutoplayPending = false; autoplay.cancel(); embedState = "unknown"; message.setText(R.string.embed_unavailable); syncEmbedMedia() }
                }
            }
        }
        val controls = LinearLayout(this).apply { gravity = Gravity.CENTER }
        val back = transport(R.drawable.ic_previous,R.string.previous) { stepTrack(-1) }
        val forward = transport(R.drawable.ic_next,R.string.next) { stepTrack(1) }
        val random = transport(R.drawable.ic_shuffle,R.string.shuffle_off) { toggleShuffle() }
        val stop = button(getString(R.string.embed_stop)) { closeSunoEmbed(); refresh() }
        listOf(back,random,forward).forEach { controls.addView(it,LinearLayout.LayoutParams(0,dp(48),1f)) }
        controls.addView(stop,LinearLayout.LayoutParams(0,dp(48),1.4f))
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(Color.argb(150,14,7,10),14)
            setPadding(dp(3),dp(3),dp(3),dp(3))
            addView(message,LinearLayout.LayoutParams(-1,-2))
            addView(web,LinearLayout.LayoutParams(-1,0,1f))
            addView(spectrumStrip(true),LinearLayout.LayoutParams(-1,dp(32)))
            addView(controls,LinearLayout.LayoutParams(-1,dp(48)))
        }
        embedPanel = panel; embedWeb = web; embedTrackId = track.id; embedMessage = message
        embedBack = back; embedNext = forward; embedRandom = random
        nativePlayer.visibility = View.GONE
        playerHost.addView(panel,FrameLayout.LayoutParams(-1,-1))
        if(revealPlayer) showPlayer()
        if(retiringEmbeds.isEmpty()) web.loadUrl(url)
        else queuedEmbedLoad = web to url
        refresh()
    }

    private fun activeEmbed(): android.webkit.WebView? {
        val web = embedWeb ?: return null
        val id = embedTrackId ?: return null
        return web.takeIf { SunoEmbed.isExactPlayer(it.url.orEmpty(),id) }
    }

    // Only operate on the provider's existing media element or explicitly
    // labelled, visible playback control. No media URLs, network inspection,
    // injected bridges, hidden content or access credentials are read.
    private fun requestEmbedPlay() {
        if(embedWeb == null) return
        val web = activeEmbed()
        if(embedState == "ended") {
            web?.evaluateJavascript(EmbedControl.RESET_END, null)
            embedState = "unknown"
        }
        autoplay.start(android.os.SystemClock.elapsedRealtime())
        embedAutoplayPending = true
        embedMessage?.setText(R.string.embed_starting)
        syncEmbedMedia()
        pollEmbed()
    }

    private fun attemptEmbedPlay(web: android.webkit.WebView) {
        if(embedCommandBusy) return
        val nowMs = android.os.SystemClock.elapsedRealtime()
        val pageReadyAt = embedPageReadyAt ?: return
        if(nowMs - pageReadyAt < 750L || !autoplay.shouldAttempt(nowMs)) return
        autoplay.recordAttempt(nowMs)
        embedCommandBusy = true
        embedCommandStarted = nowMs
        val sequence = ++embedCommandSequence
        web.evaluateJavascript(EmbedControl.PLAY) { result ->
            if(embedWeb !== web || sequence != embedCommandSequence) return@evaluateJavascript
            embedCommandBusy = false
            if(activeEmbed() !== web) return@evaluateJavascript
            embedLastCommand = result?.trim('"') ?: "unknown"
            // Do not toggle a second time after dispatch; await actual playback.
            if(embedLastCommand in listOf("button-requested","icon-requested","media-requested")) autoplay.markDispatched()
            if(embedLastCommand == "blocked") {
                embedFailedObservation = embedLastObservation; embedFailedCommand = embedLastCommand
                autoplay.cancel(); embedAutoplayPending = false
                embedMessage?.setText(R.string.embed_manual_play)
                refresh()
            }
        }
    }

    private fun requestEmbedPause() {
        autoplay.cancel(); embedAutoplayPending = false
        embedPollSequence++; embedPollBusy = false
        embedCommandSequence++; embedCommandBusy = false
        syncEmbedMedia()
        val web = activeEmbed() ?: return
        web.evaluateJavascript(EmbedControl.PAUSE) { if(embedWeb === web) pollEmbed() }
    }

    private fun pollEmbed() {
        val now = android.os.SystemClock.elapsedRealtime()
        // Check the deadline even when JS does not return a valid observation.
        if(embedAutoplayPending && autoplay.expired(now)) {
            embedFailedObservation = embedLastObservation
            embedFailedCommand = if(embedPageReadyAt == null) "page-timeout" else "startup-timeout:" + embedLastCommand
            embedAutoplayPending = false; autoplay.cancel()
            embedCommandSequence++; embedCommandBusy = false
            embedMessage?.setText(R.string.embed_manual_play)
            refresh()
        }
        val web = activeEmbed() ?: return
        if(embedCommandBusy) {
            if(now - embedCommandStarted < 6000L) return
            // Delivery is uncertain; never repeat a possibly dispatched toggle.
            embedCommandSequence++
            embedCommandBusy = false
            autoplay.cancel()
            embedAutoplayPending = false
            embedFailedCommand = "command-timeout"
            embedFailedObservation = embedLastObservation
            embedMessage?.setText(R.string.embed_manual_play)
            refresh()
        }
        if(embedPollBusy && now - embedPollStarted < 5000L) return
        embedPollBusy = true
        embedPollStarted = now
        val sequence = ++embedPollSequence
        web.evaluateJavascript(EmbedControl.STATE) { result ->
            if(embedWeb !== web || sequence != embedPollSequence) return@evaluateJavascript
            embedPollBusy = false
            if(activeEmbed() !== web) return@evaluateJavascript
            val observation = result?.trim('"').orEmpty()
            val parts = observation.split('|')
            val state = parts.firstOrNull().orEmpty()
            embedLastObservation = observation.take(400)
            embedBufferEvents = parts.firstOrNull { it.startsWith("waits=") }?.substringAfter("=")?.toIntOrNull() ?: embedBufferEvents
            embedStallEvents = parts.firstOrNull { it.startsWith("stalls=") }?.substringAfter("=")?.toIntOrNull() ?: embedStallEvents
            if(state !in listOf("playing","paused","ended","loading","unknown","blocked")) return@evaluateJavascript
            val changed = state != embedState
            val wasPending = embedAutoplayPending
            embedState = state
            if(state == "playing") {
                val position = parts.firstOrNull { it.startsWith("pos=") }?.substringAfter("=")?.toLongOrNull() ?: -1L
                val nowMs = android.os.SystemClock.elapsedRealtime()
                if(!embedAutoplayPending || autoplay.observePlaying(nowMs,position) || autoplay.expired(nowMs)) {
                    autoplay.cancel(); embedAutoplayPending = false
                }
                embedSeenPlaying = true
                embedMessage?.setText(R.string.embed_playing)
            } else if(state == "blocked") {
                embedFailedObservation = embedLastObservation; embedFailedCommand = embedLastCommand
                autoplay.cancel(); embedAutoplayPending = false
                embedMessage?.setText(R.string.embed_manual_play)
            } else if(state == "ended" && (embedSeenPlaying || embedAutoplayPending)) {
                autoplay.cancel(); embedAutoplayPending = false
                embedSeenPlaying = false
                val index = embedTracks.indexOfFirst { it.id == embedTrackId }
                if(EmbedSelection.canStep(embedTracks.size,index,1,embedShuffle)) { stepTrack(1); return@evaluateJavascript }
                // End of queue: do not leave the provider repeating the last track.
                web.evaluateJavascript(EmbedControl.PAUSE, null)
            } else if(embedAutoplayPending) {
                autoplay.observeInterrupted()
                val nowMs = android.os.SystemClock.elapsedRealtime()
                if(autoplay.expired(nowMs)) {
                    embedFailedObservation = embedLastObservation; embedFailedCommand = embedLastCommand
                    autoplay.cancel(); embedAutoplayPending = false
                    embedMessage?.setText(R.string.embed_manual_play)
                } else {
                    embedMessage?.setText(R.string.embed_starting)
                    val ready = parts.firstOrNull { it.startsWith("ready=") }?.substringAfter("=")?.toIntOrNull() ?: -1
                    val oneAudio = parts.contains("audio=1")
                    val network = parts.firstOrNull { it.startsWith("network=") }?.substringAfter("=")?.toIntOrNull() ?: -1
                    val position = parts.firstOrNull { it.startsWith("pos=") }?.substringAfter("=")?.toLongOrNull() ?: -1L
                    val paused = state == "paused" || state == "loading"
                    val canResume = paused && oneAudio && (ready >= 1 || network in 1..2) && parts.contains("paused=1")
                    val explicitAtZero = state == "paused" && parts.contains("play=1") &&
                        !parts.contains("pause=1") && ready < 1 && position <= 0L &&
                        (parts.contains("audio=0") || (oneAudio && parts.contains("paused=1")))
                    if(autoplay.canRecover(nowMs,canResume)) {
                        autoplay.markRecovery()
                        embedCommandBusy = true
                        embedCommandStarted = nowMs
                        val commandSequence = ++embedCommandSequence
                        web.evaluateJavascript(EmbedControl.RECOVER) { outcome ->
                            if(embedWeb !== web || commandSequence != embedCommandSequence) return@evaluateJavascript
                            embedCommandBusy = false
                            if(activeEmbed() !== web) return@evaluateJavascript
                            embedLastCommand = "recovery:" + outcome?.trim('"').orEmpty()
                        }
                    } else if(autoplay.canRetryStart(nowMs,explicitAtZero)) {
                        autoplay.recordStartRetry(nowMs)
                        embedCommandBusy = true
                        embedCommandStarted = nowMs
                        val commandSequence = ++embedCommandSequence
                        web.evaluateJavascript(EmbedControl.RETRY_START) { outcome ->
                            if(embedWeb !== web || commandSequence != embedCommandSequence) return@evaluateJavascript
                            embedCommandBusy = false
                            if(activeEmbed() !== web) return@evaluateJavascript
                            embedLastCommand = "start-retry:" + outcome?.trim('"').orEmpty()
                        }
                    } else attemptEmbedPlay(web)
                }
            }
            syncEmbedMedia()
            if(changed || wasPending != embedAutoplayPending) refresh()
        }
    }

    private fun syncEmbedMedia() {
        val track = selectedMetadata ?: return
        if(embedWeb == null || embedTrackId != track.id) return
        val index = embedTracks.indexOfFirst { it.id == track.id }
        EmbedMediaService.publish(this,this,EmbedMediaState(track.id,track.title,track.artist,track.cover,
            embedState,embedAutoplayPending,
            EmbedSelection.canStep(embedTracks.size,index,-1,embedShuffle),
            EmbedSelection.canStep(embedTracks.size,index,1,embedShuffle)),activityVisible)
    }

    override fun onEmbedMediaCommand(command: String) {
        if(isDestroyed || embedWeb == null) return
        embedLastTransport = command
        when(command) {
            EmbedMediaService.PLAY -> if(embedState != "playing" && !embedAutoplayPending) requestEmbedPlay()
            EmbedMediaService.PAUSE -> requestEmbedPause()
            EmbedMediaService.PREVIOUS -> stepTrack(-1)
            EmbedMediaService.NEXT -> stepTrack(1)
            EmbedMediaService.STOP -> { closeSunoEmbed(); refresh() }
        }
    }

    private fun fitDialog(dialog: AlertDialog) {
        val available = window.decorView.width.takeIf { it > 0 } ?: dp(resources.configuration.screenWidthDp)
        dialog.window?.apply {
            setGravity(Gravity.CENTER)
            setLayout((available - dp(32)).coerceAtLeast(dp(180)).coerceAtMost(dp(480)),ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    private fun dialogInput(input: EditText): View {
        input.minimumWidth = 0
        input.minWidth = 0
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16),dp(4),dp(16),dp(4))
            addView(input,LinearLayout.LayoutParams(-1,-2))
        }
    }

    private fun showEmbedDiagnostics() {
        val report = "Radio Jindungo " + packageManager.getPackageInfo(packageName,0).versionName.orEmpty() + "\n" +
            "State: " + embedState + "\n" +
            "Attempts: " + autoplay.attempts + "\n" +
            "Last command: " + embedLastCommand + "\n" +
            "Last system transport: " + embedLastTransport + "\n" +
            "Buffer waits: " + embedBufferEvents + " / stalls: " + embedStallEvents + "\n" +
            "Observation: " + embedLastObservation + "\n" +
            "Playing observed: " + embedSeenPlaying + "\n" +
            "Last failure command: " + embedFailedCommand + "\n" +
            "Last failure observation: " + embedFailedObservation + "\nCatalog: " + catalogLoaded + "/" + catalogTotal + "\nLoading: " + catalogLoading
        val dialog = AlertDialog.Builder(this).setTitle(R.string.embed_diagnostics)
            .setMessage(report).setPositiveButton(android.R.string.ok,null)
            .setNeutralButton(R.string.embed_copy) { _,_ ->
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Radio Jindungo",report))
            }.create()
        dialog.show(); fitDialog(dialog)
    }

    // Explicit user action only; do not redirect playback or transfer credentials.
    private fun openSuno() {
        val app = packageManager.getLaunchIntentForPackage("com.suno.android")
        if(app != null) {
            try {
                startActivity(app)
                return
            } catch (_: android.content.ActivityNotFoundException) {
                // App removed/disabled after resolution; use the official site.
            } catch (_: SecurityException) {
                // Launch not allowed on this device; use the official site.
            }
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://suno.com/")))
        } catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(this,R.string.open_suno_unavailable,Toast.LENGTH_LONG).show()
        } catch (_: SecurityException) {
            Toast.makeText(this,R.string.open_suno_unavailable,Toast.LENGTH_LONG).show()
        }
    }

    @Suppress("DEPRECATION")
    private fun showAboutVersion() {
        val info = packageManager.getPackageInfo(packageName,0)
        val code = if(Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        val version = info.versionName.orEmpty().ifBlank { code.toString() }
        val message = getString(R.string.about_installed,version,code) + "\n\n" +
            getString(R.string.about_credits)
        val dialog = AlertDialog.Builder(this)
            .setTitle("RADIO JINDUNGO — Car Edition")
            .setIcon(R.mipmap.ic_launcher)
            .setMessage(message)
            .setPositiveButton(android.R.string.ok,null)
            .setNeutralButton("GitHub") { _,_ ->
                try {
                    startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/DanBar1971/radio-jindungo")))
                } catch (_: android.content.ActivityNotFoundException) {
                    Toast.makeText(this,R.string.about_link_unavailable,Toast.LENGTH_LONG).show()
                } catch (_: SecurityException) {
                    Toast.makeText(this,R.string.about_link_unavailable,Toast.LENGTH_LONG).show()
                }
            }.create()
        dialog.show(); fitDialog(dialog)
    }

    private fun showSettings() {
        AlertDialog.Builder(this).setItems(arrayOf(getString(R.string.update_title),getString(R.string.language),getString(R.string.change_artist),getString(R.string.local_audio),getString(R.string.catalog_provider),getString(R.string.album_source),getString(R.string.embed_diagnostics),getString(R.string.about_version))) { _,i ->
            when(i) { 0 -> updateCenter().show(); 1 -> chooseLanguage(); 2 -> chooseArtist(); 3 -> showLocalSources(); 4 -> configureProvider(); 5 -> configureAlbumSource(); 6 -> showEmbedDiagnostics(); 7 -> showAboutVersion() }
        }.show()
    }

    private fun albumManifestFile(handle: String): android.util.AtomicFile {
        val artist = requireNotNull(RadioPreferences.artistHandle(handle)).lowercase(Locale.ROOT)
        return android.util.AtomicFile(java.io.File(filesDir,"album_manifest_" + artist + ".json"))
    }

    @Suppress("DEPRECATION")
    private fun pickAlbumManifest() {
        val handle = RadioPreferences.artistHandle(artistLabel.text.toString()) ?: return
        val prefs = getSharedPreferences("radio",MODE_PRIVATE)
        // Do not silently override an explicitly configured online source.
        if(!prefs.getString("album_source","").isNullOrBlank() ||
            !prefs.getString("catalog_provider","").isNullOrBlank()) {
            Toast.makeText(this,R.string.album_import_source_conflict,Toast.LENGTH_LONG).show()
            return
        }
        pendingAlbumArtist = handle
        try {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/json"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },93)
        } catch (_: RuntimeException) {
            pendingAlbumArtist = null
            Toast.makeText(this,R.string.album_import_failed,Toast.LENGTH_LONG).show()
        }
    }

    private fun importAlbumManifest(handle: String,uri: Uri) {
        worker.execute {
            val result = runCatching {
                require(uri.scheme == "content")
                val json = requireNotNull(contentResolver.openInputStream(uri)).use(AlbumMetadata::readManifest)
                val entries = AlbumMetadata.parseManifest(json,handle)
                json to entries.size
            }
            runOnUiThread {
                if(isDestroyed || isFinishing) return@runOnUiThread
                val imported = result.getOrNull()
                if(imported == null || !artistLabel.text.toString().equals(handle,true)) {
                    Toast.makeText(this,R.string.album_import_failed,Toast.LENGTH_LONG).show()
                    return@runOnUiThread
                }
                AlertDialog.Builder(this).setTitle(R.string.album_import)
                    .setMessage(getString(R.string.album_import_confirm,imported.second,handle))
                    .setNegativeButton(android.R.string.cancel,null)
                    .setPositiveButton(R.string.save) { _,_ ->
                        worker.execute {
                            val saved = runCatching {
                                val file = albumManifestFile(handle)
                                val out = file.startWrite()
                                try {
                                    out.write(imported.first.toByteArray(Charsets.UTF_8))
                                    file.finishWrite(out)
                                } catch (e: Exception) {
                                    file.failWrite(out)
                                    throw e
                                }
                            }.isSuccess
                            runOnUiThread {
                                if(isDestroyed || isFinishing) return@runOnUiThread
                                Toast.makeText(this,if(saved) R.string.album_import_saved else R.string.album_import_failed,Toast.LENGTH_LONG).show()
                                if(saved && selectedSection == 1 && !offlineView && !localView &&
                                    artistLabel.text.toString().equals(handle,true)) showCatalogSection(1)
                            }
                        }
                    }.show()
            }
        }
    }

    private fun configureAlbumSource() {
        val prefs = getSharedPreferences("radio",MODE_PRIVATE)
        val input = EditText(this).apply {
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setText(prefs.getString("album_source",""))
            hint = "https://"
        }
        val dialog = AlertDialog.Builder(this).setTitle(R.string.album_source)
            .setMessage(R.string.album_source_help).setView(dialogInput(input))
            .setPositiveButton(R.string.save,null).setNegativeButton(android.R.string.cancel,null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val value = input.text.toString().trim()
                val endpoint = PublicCatalog.endpoint(value)
                if(value.isEmpty() || endpoint != null) {
                    prefs.edit().putString("album_source",endpoint.orEmpty()).apply()
                    dialog.dismiss()
                    if(selectedSection == 1 && !offlineView && !localView) showCatalogSection(1)
                } else input.error = getString(R.string.catalog_provider_invalid)
            }
        }
        dialog.show(); fitDialog(dialog)
    }

    private fun configureProvider() {
        val prefs = getSharedPreferences("radio",MODE_PRIVATE)
        val input = EditText(this).apply {
            setSingleLine(true); inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setText(PublicCatalog.endpoint(prefs.getString("catalog_provider","").orEmpty()) ?: RadioPreferences.profileUrl(artistLabel.text.toString()) ?: RadioPreferences.DEFAULT_PROFILE_URL); hint = RadioPreferences.DEFAULT_PROFILE_URL
        }
        val dialog = AlertDialog.Builder(this).setTitle(R.string.catalog_provider)
            .setMessage(R.string.catalog_provider_help).setView(dialogInput(input))
            .setPositiveButton(R.string.save,null).setNegativeButton(android.R.string.cancel,null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val value = input.text.toString().trim()
                val profile = RadioPreferences.profileHandle(value)
                val endpoint = PublicCatalog.endpoint(value)
                if(profile != null) {
                    // A public profile is an artist selection, not a JSON/audio provider.
                    prefs.edit().putString("artist",profile).remove("catalog_provider").apply()
                    if(!artistLabel.text.toString().equals(profile,true)) { closeSunoEmbed(); selectedMetadata = null; embedTracks = emptyList() }
                    artistLabel.text = profile; profileHandle.text = profile; refreshArtistAvatar()
                    dialog.dismiss(); showCatalogSection(selectedSection)
                } else if(value.isEmpty() || endpoint != null) {
                    prefs.edit().putString("catalog_provider",endpoint.orEmpty()).apply()
                    dialog.dismiss(); showCatalogSection(selectedSection)
                } else input.error = getString(R.string.catalog_provider_invalid)
            }
        }
        dialog.show(); fitDialog(dialog)
    }

    private fun updatePanels() {
        playerView.visibility = if(largeScreen || !browsing) View.VISIBLE else View.GONE
        libraryPanel.visibility = if(largeScreen || browsing) View.VISIBLE else View.GONE
    }
    private fun showPlayer() {
        browsing = false
        updatePanels()
    }

    private fun showCatalogSection(section: Int) {
        localView = false
        offlineView = false
        localPick.visibility = View.GONE
        metadataOnly = false
        subtitle.text = ""
        browsing = true
        selectedSection = section
        collectionTracks = null
        catalogRows = emptyList()
        localAlbumCatalog = false
        catalogLoading = false; catalogLoaded = 0; catalogTotal = 0
        catalogHeading.setText(intArrayOf(R.string.songs,R.string.albums,R.string.playlists)[section])
        navButtons.forEachIndexed { i,v -> v.background = touch(if(i == section) red else surface,10) }
        updatePanels()
        val handle = artistLabel.text.toString()
        val prefs = getSharedPreferences("radio",MODE_PRIVATE)
        val provider = PublicCatalog.endpoint(prefs.getString("catalog_provider","").orEmpty()).orEmpty()
        val albumSource = if(section == 1) PublicCatalog.endpoint(prefs.getString("album_source","").orEmpty()).orEmpty() else ""
        catalogTask?.cancel(true)
        val generation = ++catalogGeneration
        val localAlbumFile = if(section == 1 && albumSource.isBlank() && provider.isBlank())
            albumManifestFile(handle).takeIf { it.baseFile.exists() } else null
        localAlbumCatalog = localAlbumFile != null
        if(provider.isBlank() && albumSource.isBlank() && section == 1 && localAlbumFile == null) {
            catalogState = getString(R.string.albums_unavailable)
            refresh()
            return
        }
        catalogLoading = true
        catalogState = getString(R.string.catalog_loading)
        refresh()
        catalogTask = catalogWorker.submit {
            val result = runCatching {
                if(localAlbumFile != null) {
                    val json = localAlbumFile.openRead().use(AlbumMetadata::readManifest)
                    SunoPublicProfile.Result(AlbumMetadata.parseManifest(json,handle),null)
                }
                else if(albumSource.isNotBlank()) SunoPublicProfile.Result(PublicCatalog.load(albumSource,handle,1,albumMetadata=true),null)
                else if(provider.isBlank()) SunoPublicProfile.load(handle,section) { page ->
                    runOnUiThread {
                        if(isDestroyed || generation != catalogGeneration) return@runOnUiThread
                        catalogLoaded = page.loaded; catalogTotal = page.total
                        catalogRows = page.entries; metadataOnly = true
                        subtitle.text = getString(R.string.live_profile_count,catalogRows.size)
                        if(liveAvatarHandle != handle || liveAvatarUrl != page.avatar) {
                            liveAvatarHandle = handle; liveAvatarUrl = page.avatar
                            loadedAvatarHandle = null; refreshArtistAvatar()
                        }
                        extendCatalogQueue(generation)
                        refresh()
                    }
                } else SunoPublicProfile.Result(PublicCatalog.load(provider,handle,section),null)
            }
            runOnUiThread {
                if(isDestroyed || generation != catalogGeneration) return@runOnUiThread
                val data = result.getOrNull()
                catalogLoading = false
                if(data != null) catalogRows = data.entries
                metadataOnly = albumSource.isNotBlank() || provider.isBlank()
                extendCatalogQueue(generation)
                subtitle.text = if(data != null && localAlbumCatalog) getString(R.string.album_local_count,catalogRows.size)
                    else if(data != null && metadataOnly) getString(R.string.live_profile_count,catalogRows.size) else ""
                if(data != null && metadataOnly && albumSource.isBlank() && localAlbumFile == null) {
                    liveAvatarHandle = handle
                    liveAvatarUrl = data.avatar
                    loadedAvatarHandle = null
                    refreshArtistAvatar()
                }
                catalogState = if(result.isFailure) getString(if(localAlbumFile != null) R.string.album_import_failed else if(provider.isBlank() && albumSource.isBlank()) R.string.live_profile_failed else R.string.catalog_load_error)
                    else if(catalogRows.isEmpty()) getString(R.string.catalog_empty) else if(metadataOnly) getString(R.string.metadata_only) else ""
                refresh()
            }
        }
    }

    private fun extendCatalogQueue(generation: Int) {
        if(catalogQueueGeneration != generation || selectedSection != 0 || selectedMetadata == null) return
        val tracks = catalogRows.mapNotNull { it.tracks.firstOrNull() }.filter { it.audio == null && SunoEmbed.url(it.id) != null }
        if(tracks.any { it.id == selectedMetadata?.id }) embedTracks = tracks
    }

    private fun selectCatalogEntry(index: Int) {
        catalogQueueGeneration = if(selectedSection == 0 && collectionTracks == null) catalogGeneration else -1
        val members = collectionTracks
        if(members != null) {
            if(index in members.indices) playCatalog(members,index)
            return
        }
        val entry = catalogRows.getOrNull(index) ?: return
        if(selectedSection == 0) {
            val tracks = catalogRows.mapNotNull { it.tracks.firstOrNull() }
            val selected = tracks.indexOfFirst { it.id == entry.tracks.first().id }
            if(selected >= 0) playCatalog(tracks,selected)
        } else {
            collectionTracks = entry.tracks
            catalogHeading.text = entry.title
            refresh()
        }
    }

    private fun playCatalog(tracks: List<PublicCatalog.Track>,index: Int,revealPlayer: Boolean = true) {
        if(index !in tracks.indices) return
        if(tracks[index].audio == null) {
            controller?.pause(); pendingItems = null
            selectedMetadata = tracks[index]
            embedTracks = tracks.filter { it.audio == null && SunoEmbed.url(it.id) != null }
            if(SunoEmbed.url(tracks[index].id) != null) showSunoEmbed(tracks[index],revealPlayer)
            else { closeSunoEmbed(); refresh() }
            return
        }
        closeSunoEmbed(); selectedMetadata = null; embedTracks = emptyList()
        val playable = tracks.filter { it.audio != null }
        pendingIndex = playable.indexOfFirst { it.id == tracks[index].id }.coerceAtLeast(0)
        pendingItems = playable.map { track ->
            val metadata = MediaMetadata.Builder().setTitle(track.title).setArtist(track.artist)
            track.cover?.let { metadata.setArtworkUri(Uri.parse(it)) }
            MediaItem.Builder().setMediaId("catalog:" + track.id).setUri(requireNotNull(track.audio))
                .setMediaMetadata(metadata.build()).build()
        }
        if(revealPlayer) showPlayer()
        loadPending()
        refresh()
    }

    private data class LibraryRow(val id: String,val title: String,val artist: String,val cover: String?,val marker: String = "›")
    private inner class LibraryAdapter(private val rows: List<LibraryRow>) : BaseAdapter() {
        fun sameIds(other: List<LibraryRow>) = rows.size == other.size && rows.indices.all { rows[it].id == other[it].id }
        override fun getCount() = rows.size
        override fun getItem(position: Int) = rows[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = (convertView as? LinearLayout) ?: LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4),dp(3),dp(4),dp(3))
                background = rounded(Color.rgb(32,27,34),12)
                minimumHeight = dp(if(largeScreen) 52 else 72)
                addView(ImageView(this@MainActivity).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = rounded(surface,10); clipToOutline = true; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO },LinearLayout.LayoutParams(dp(if(largeScreen) 42 else 60),dp(if(largeScreen) 42 else 60)))
                val words = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(5),0,0,0) }
                words.addView(TextView(this@MainActivity).apply { textSize = if(largeScreen) 12f else 15f; setTextColor(Color.WHITE); maxLines = 2; ellipsize = TextUtils.TruncateAt.END; setTypeface(null,Typeface.BOLD) })
                words.addView(TextView(this@MainActivity).apply { textSize = if(largeScreen) 10f else 12f; setTextColor(muted); maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
                addView(words,LinearLayout.LayoutParams(0,-2,1f))
                addView(TextView(this@MainActivity).apply { textSize = 21f; setTextColor(Color.rgb(255,106,108)); gravity = Gravity.CENTER },LinearLayout.LayoutParams(dp(if(largeScreen) 14 else 26),dp(48)))
            }
            val item = rows[position]
            val active = if(selectedMetadata != null) selectedMetadata?.id == item.id else controller?.currentMediaItem?.mediaId?.let { it == item.id || it == "catalog:" + item.id } == true
            row.background = if(active) GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(0xF5A00C1C.toInt(),0xE43C050C.toInt())).apply { cornerRadius = dp(12).toFloat(); setStroke(dp(2),Color.rgb(255,57,51)) } else rounded(Color.argb(220,23,17,21),12)
            val image = row.getChildAt(0) as ImageView
            val words = row.getChildAt(1) as LinearLayout
            (words.getChildAt(0) as TextView).text = item.title
            (words.getChildAt(1) as TextView).text = item.artist
            (row.getChildAt(2) as TextView).text = item.marker
            Glide.with(this@MainActivity).load(item.cover).placeholder(R.drawable.ic_empty_cover)
                .error(R.drawable.ic_empty_cover).fallback(R.drawable.ic_empty_cover).into(image)
            return row
        }
    }

    private fun openLocalLibrary() {
        catalogLoading = false
        catalogGeneration++
        catalogTask?.cancel(true)
        offlineView = true
        localView = false
        browsing = true
        localPick.visibility = View.VISIBLE
        navButtons.forEachIndexed { i,v -> v.background = touch(if(i == 3) red else surface,10) }
        catalogHeading.setText(R.string.local_player)
        subtitle.setText(R.string.offline_library)
        updatePanels()
        if(!localLoaded && !scanning) restoreLocal() else refresh()
    }

    private fun restoreLocal() {
        if(scanning) return
        val prefs = getSharedPreferences("radio",MODE_PRIVATE)
        val mode = prefs.getInt("local_source_mode",0)
        val values = runCatching { org.json.JSONArray(prefs.getString("local_source_uris","[]")) }.getOrNull()
        val uris = if(values == null) emptyList() else (0 until values.length()).mapNotNull { i ->
            runCatching { Uri.parse(values.getString(i)) }.getOrNull()?.takeIf { it.scheme == "content" }
        }
        if(mode !in 7..8 || uris.isEmpty()) {
            localLoaded = true
            localItems = emptyList()
            scanMessage = getString(R.string.offline_choose)
            refresh()
            return
        }
        scanLocal(mode,uris)
    }

    private fun playLocal(index: Int) {
        if(index !in localItems.indices) return
        closeSunoEmbed(); selectedMetadata = null; embedTracks = emptyList()
        pendingIndex = index
        pendingItems = localItems
        showPlayer()
        loadPending()
        refresh()
    }

    private fun showLocalSources() {
        if(scanning) return
        AlertDialog.Builder(this).setTitle(R.string.local_audio)
            .setItems(arrayOf(getString(R.string.folder_pick),getString(R.string.local_pick))) { _,index ->
                if(index == 0) startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                },8) else startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    type = "audio/*"; addCategory(Intent.CATEGORY_OPENABLE)
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                },7)
            }.show()
    }

    private fun showQueue() {
        val p = controller ?: return
        catalogLoading = false; catalogGeneration++; catalogTask?.cancel(true)
        localView = true
        offlineView = false
        localPick.visibility = View.GONE
        subtitle.text = ""
        browsing = true
        catalogHeading.setText(R.string.queue_title)
        updatePanels()
        refresh()
    }

    private fun updateProgress() {
        val p = controller.takeIf { selectedMetadata == null }
        val duration = p?.duration ?: 0L
        val position = p?.currentPosition ?: 0L
        progress.isEnabled = duration > 0 && p?.isCurrentMediaItemSeekable == true
        if (!seeking) progress.progress = if(duration > 0) (position.coerceIn(0,duration)*1000/duration).toInt() else 0
        times.text = formatTime(position) + " / " + formatTime(duration)
    }

    private fun formatTime(value: Long): String {
        val sec = value.coerceAtLeast(0L) / 1000
        return String.format(Locale.ROOT,"%d:%02d",sec/60,sec%60)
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

    private fun refreshArtistAvatar() {
        val handle = artistLabel.text.toString()
        if(::profileHandle.isInitialized) profileHandle.text = handle
        if(::profileButton.isInitialized) profileButton.contentDescription = handle + " · " + getString(R.string.change_artist)
        if(handle == loadedAvatarHandle) return
        loadedAvatarHandle = handle
        artistAvatar.contentDescription = handle
        Glide.with(this).clear(artistAvatar)
        artistAvatar.setImageResource(R.drawable.ic_artist_avatar)
        (liveAvatarUrl.takeIf { liveAvatarHandle == handle } ?: ArtistProfile.avatarUrl(handle))?.let { url ->
            Glide.with(this).load(url).circleCrop().placeholder(R.drawable.ic_artist_avatar).error(R.drawable.ic_artist_avatar).into(artistAvatar)
        }
    }

    private fun chooseArtist() {
        val prefs = getSharedPreferences("radio", MODE_PRIVATE)
        val input = EditText(this).apply { setSingleLine(true); setText(RadioPreferences.profileUrl(artistLabel.text.toString()) ?: RadioPreferences.DEFAULT_PROFILE_URL); hint = RadioPreferences.DEFAULT_PROFILE_URL }
        val dialog = AlertDialog.Builder(this).setTitle(R.string.change_artist).setView(dialogInput(input))
            .setPositiveButton(R.string.save, null).setNegativeButton(android.R.string.cancel, null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val handle = RadioPreferences.artistHandle(input.text.toString())
                if (handle == null) input.error = getString(R.string.invalid_artist)
                else {
                    prefs.edit().putString("artist", handle).apply()
                    if(!artistLabel.text.toString().equals(handle,true)) { closeSunoEmbed(); selectedMetadata = null; embedTracks = emptyList() }
                    artistLabel.text = handle
                    profileHandle.text = handle
                    refreshArtistAvatar()
                    dialog.dismiss()
                    showCatalogSection(selectedSection)
                }
            }
        }
        dialog.show(); fitDialog(dialog)
    }

    override fun onStart() {
        super.onStart()
        activityVisible = true
        syncEmbedMedia()
        timer.removeCallbacks(tick)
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
        activityVisible = false
        spectrumCapture.stop()
        // Home and screen lock are not explicit Stop. Keep the existing public
        // player while Android retains this Activity; the provider/OS may suspend it.
        if(embedWeb == null) timer.removeCallbacks(tick)
        ++connectionGeneration
        controller?.removeListener(listener)
        controller = null
        disconnect?.invoke()
        disconnect = null
        super.onStop()
    }

    @Deprecated("Compatibility with pre-Android 12 root back navigation")
    override fun onBackPressed() {
        if(isTaskRoot && (embedWeb != null || controller?.playWhenReady == true)) moveTaskToBack(true)
        else super.onBackPressed()
    }

    override fun onDestroy() {
        updates?.close(); updates = null
        timer.removeCallbacks(tick)
        spectrumCapture.stop()
        closeSunoEmbed()
        retiringEmbeds.toList().forEach { finishRetirement(it) }
        scanGeneration++
        catalogGeneration++
        catalogTask?.cancel(true)
        catalogWorker.shutdownNow()
        worker.shutdownNow()
        super.onDestroy()
    }

    @Deprecated("Compatibility with Android's document picker")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode == UpdateCenter.PICK_APK || requestCode == UpdateCenter.ALLOW_INSTALL) {
            updateCenter().handleResult(requestCode,resultCode,data)
            return
        }
        if(requestCode == 93) {
            val handle = pendingAlbumArtist
            pendingAlbumArtist = null
            if(resultCode == RESULT_OK && handle != null && data?.data != null)
                importAlbumManifest(handle,requireNotNull(data.data))
            return
        }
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
        getSharedPreferences("radio",MODE_PRIVATE).edit()
            .putInt("local_source_mode",requestCode)
            .putString("local_source_uris",org.json.JSONArray(selected.map { it.toString() }).toString()).apply()
        localLoaded = true
        openLocalLibrary()
        if(!scanning) scanLocal(requestCode,selected)
    }

    private fun scanLocal(mode: Int,selected: List<Uri>) {
        val generation = ++scanGeneration
        scanning = true; scanMessage = null; refresh()
        worker.execute {
            val result = runCatching {
                val tracks = if(mode == 8) LocalLibrary.folderTracks(contentResolver,selected.first())
                    else selected.mapNotNull { LocalLibrary.fileTrack(contentResolver,it) }
                tracks.sortedWith { x,y -> LocalLibrary.compareNames(x.name,y.name) }.map { track ->
                    val metadata = MediaMetadata.Builder().setTitle(LocalLibrary.cleanTitle(track.name))
                    val mmr = android.media.MediaMetadataRetriever()
                    try {
                        mmr.setDataSource(this,track.uri)
                        mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }?.let { metadata.setTitle(it) }
                        mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }?.let { metadata.setArtist(it) }
                        val bytes = mmr.embeddedPicture
                        if(bytes != null && bytes.size <= 8_000_000) {
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
                            var sample = 1
                            while(maxOf(bounds.outWidth,bounds.outHeight)/sample > 360) sample *= 2
                            BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply { inSampleSize = sample })?.let { bmp ->
                                try {
                                    val artDir = java.io.File(cacheDir,"local-covers").apply { mkdirs() }
                                    val key = java.security.MessageDigest.getInstance("SHA-256").digest(track.uri.toString().toByteArray()).joinToString("") { "%02x".format(it) }
                                    val art = java.io.File(artDir,key + ".jpg")
                                    art.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG,85,it) }
                                    metadata.setArtworkUri(Uri.fromFile(art))
                                } finally { bmp.recycle() }
                            }
                        }
                    } catch (_: Exception) {} finally { runCatching { mmr.release() } }
                    MediaItem.Builder().setUri(track.uri).setMediaId(track.uri.toString()).setMediaMetadata(metadata.build()).build()
                }
            }
            runOnUiThread {
                if(isDestroyed || generation != scanGeneration) return@runOnUiThread
                scanning = false
                localLoaded = true
                localItems = result.getOrNull().orEmpty()
                scanMessage = if(localItems.isEmpty()) getString(if(result.isFailure) R.string.folder_error else R.string.empty_folder) else null
                refresh()
            }
        }
    }

    private fun loadPending() {
        val p = controller ?: return
        val items = pendingItems ?: return
        pendingItems = null
        selectedMetadata = null
        p.repeatMode = Player.REPEAT_MODE_OFF
        p.setMediaItems(items,pendingIndex.coerceIn(items.indices),0L)
        p.prepare()
        p.play()
    }

    private fun refresh() {
        syncEmbedMedia()
        val preview = selectedMetadata
        val p = controller.takeIf { preview == null }
        val count = p?.mediaItemCount ?: 0
        val remote = p?.currentMediaItem?.mediaId?.startsWith("catalog:") == true
        now.text = if(count > 0) p?.mediaMetadata?.title?.toString()?.let { if(remote) it else LocalLibrary.cleanTitle(it) } ?: getString(R.string.no_track) else preview?.title ?: getString(R.string.no_track)
        detail.text = if(count > 0) p?.playerError?.let { getString(R.string.playback_error,it.errorCodeName) }
            ?: p?.mediaMetadata?.artist?.toString() ?: getString(R.string.local_audio)
            else if(preview != null) preview.artist else if(catalogRows.isNotEmpty()) getString(R.string.embed_catalog_notice) else getString(R.string.catalog_pending)
        status.text = when {
            scanning -> getString(R.string.scanning)
            scanMessage != null -> scanMessage
            else -> if(remote) getString(R.string.catalog_native) else if(count > 0) getString(R.string.local_audio) else catalogState
        }
        val canEmbed = preview?.let { SunoEmbed.url(it.id) != null } == true
        play.isEnabled = count > 0 || canEmbed
        val previewIndex = embedTracks.indexOfFirst { it.id == preview?.id }
        val canBack = if(canEmbed) EmbedSelection.canStep(embedTracks.size,previewIndex,-1,embedShuffle) else p?.hasPreviousMediaItem() == true
        val canNext = if(canEmbed) EmbedSelection.canStep(embedTracks.size,previewIndex,1,embedShuffle) else p?.hasNextMediaItem() == true
        val shuffleOn = if(canEmbed) embedShuffle else p?.shuffleModeEnabled == true
        previous.isEnabled = canBack
        next.isEnabled = canNext
        shuffle.isEnabled = if(canEmbed) embedTracks.size > 1 else count > 1
        embedBack?.isEnabled = canBack; embedNext?.isEnabled = canNext
        embedRandom?.apply { isEnabled = embedTracks.size > 1; background = touch(if(shuffleOn) red else surface,10); contentDescription = getString(if(shuffleOn) R.string.shuffle_on else R.string.shuffle_off) }
        listOfNotNull(embedBack,embedNext,embedRandom).forEach { it.alpha = if(it.isEnabled) 1f else 0.4f }
        queue.isEnabled = count > 0
        val playing = if(canEmbed) embedState == "playing" || embedAutoplayPending else p?.playWhenReady == true
        play.setImageResource(if(playing) R.drawable.ic_pause else R.drawable.ic_play)
        play.contentDescription = getString(if(playing) R.string.pause else if(canEmbed) R.string.embed_play else R.string.play)
        shuffle.contentDescription = getString(if(shuffleOn) R.string.shuffle_on else R.string.shuffle_off)
        shuffle.background = touch(if(shuffleOn) red else surface,10)
        shuffle.alpha = if(shuffle.isEnabled) 1f else 0.40f
        queue.text = getString(R.string.queue_count,count)
        val footerTitle = if(count > 0) now.text.toString() else preview?.title ?: getString(R.string.no_track)
        val footerArtist = if(count > 0) p?.mediaMetadata?.artist?.toString() ?: getString(R.string.local_player)
            else if(preview != null) preview.artist + " · " + getString(if(embedAutoplayPending) R.string.embed_starting else if(playing) R.string.embed_playing else if(canEmbed) R.string.embed_play else R.string.stream_pending) else ""
        if(miniTitle.text.toString() != footerTitle) miniTitle.text = footerTitle
        if(miniArtist.text.toString() != footerArtist) miniArtist.text = footerArtist
        miniPlay.isEnabled = play.isEnabled
        miniPrevious.isEnabled = previous.isEnabled
        miniNext.isEnabled = next.isEnabled
        miniPlay.setImageResource(if(playing) R.drawable.ic_pause else R.drawable.ic_play)
        miniPlay.contentDescription = play.contentDescription
        listOf(play,previous,next,miniPlay,miniPrevious,miniNext).forEach { it.alpha = if(it.isEnabled) 1f else 0.40f }
        val loading = catalogLoading && !offlineView && !localView
        catalogProgress.visibility = if(loading) View.VISIBLE else View.GONE
        if(loading) {
            catalogProgress.isIndeterminate = catalogTotal <= 0
            if(catalogTotal > 0) { catalogProgress.max = catalogTotal; catalogProgress.progress = catalogLoaded }
        }
        catalogMessage.text = if(offlineView) (if(scanning) getString(R.string.scanning) else scanMessage.orEmpty()) else if(localView) ""
            else if(loading && catalogTotal > 0) getString(R.string.catalog_progress_count,catalogLoaded,catalogTotal)
            else if(loading) getString(R.string.catalog_loading)
            else if(catalogState == getString(R.string.live_profile_failed)) catalogState
            else if(localAlbumCatalog && catalogRows.isNotEmpty()) getString(R.string.album_import_notice)
            else if(metadataOnly && catalogRows.isNotEmpty()) getString(R.string.embed_catalog_notice) else catalogState
        albumFallback?.visibility = if(selectedSection == 1 && !offlineView && !localView &&
            !loading && collectionTracks == null && catalogRows.isEmpty()) View.VISIBLE else View.GONE
        catalogMessage.visibility = if(catalogMessage.text.isEmpty()) View.GONE else View.VISIBLE
        queueList?.let { list ->
            val rows = if(offlineView) localItems.map { m -> LibraryRow(m.mediaId,m.mediaMetadata.title?.toString().orEmpty(),m.mediaMetadata.artist?.toString() ?: getString(R.string.local_audio),m.mediaMetadata.artworkUri?.toString(),"▶") }
            else if(localView) List(count) { i ->
                val m = p!!.getMediaItemAt(i)
                LibraryRow(m.mediaId,(if(i == p.currentMediaItemIndex) "▶  " else "") + (m.mediaMetadata.title?.toString() ?: getString(R.string.local_audio)),
                    m.mediaMetadata.artist?.toString() ?: getString(R.string.local_audio),m.mediaMetadata.artworkUri?.toString())
            } else collectionTracks?.map { LibraryRow(it.id,it.title,it.artist,it.cover,if(it.audio == null) "·" else "▶") }
                ?: catalogRows.map { LibraryRow(it.id,it.title,it.artist,it.cover,if(selectedSection != 0) "›" else if(it.tracks.firstOrNull()?.audio == null) "·" else "▶") }
            val signature = rows.toString() + "/" + localView + "/" + offlineView + "/" + p?.currentMediaItem?.mediaId + "/" + preview?.id
            if(signature != queueSignature) {
                val sameLibrary = (list.adapter as? LibraryAdapter)?.let { it.sameIds(rows) } == true
                val first = list.firstVisiblePosition
                val top = list.getChildAt(0)?.top ?: 0
                queueSignature = signature
                list.adapter = LibraryAdapter(rows)
                if(sameLibrary && first < rows.size) list.setSelectionFromTop(first,top)
            }
        }
        val bytes = if(count > 0) p?.mediaMetadata?.artworkData else null
        val coverUrl = if(count > 0) p?.mediaMetadata?.artworkUri?.toString() else preview?.cover
        if(coverUrl != remoteCover || bytes !== artwork) {
            remoteCover = coverUrl
            artwork = bytes
            Glide.with(this).clear(cover)
            Glide.with(this).clear(miniCover)
            if(coverUrl != null && bytes == null) {
                Glide.with(this).load(coverUrl).placeholder(R.drawable.ic_empty_cover).error(R.drawable.ic_empty_cover).into(cover)
                Glide.with(this).load(coverUrl).placeholder(R.drawable.ic_empty_cover).error(R.drawable.ic_empty_cover).into(miniCover)
                updateProgress()
                return
            }
            val bitmap = bytes?.takeIf { it.size <= 8_000_000 }?.let {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(it,0,it.size,bounds)
                var sample = 1
                while(maxOf(bounds.outWidth,bounds.outHeight)/sample > 900) sample *= 2
                BitmapFactory.decodeByteArray(it,0,it.size,BitmapFactory.Options().apply { inSampleSize = sample })
            }
            if(bitmap != null) { cover.setImageBitmap(bitmap); miniCover.setImageBitmap(bitmap) } else { setFallbackArt(cover); miniCover.setImageResource(R.drawable.ic_empty_cover) }
        }
        updateProgress()
    }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
