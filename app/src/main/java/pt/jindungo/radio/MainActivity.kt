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
import android.view.ViewGroup
import com.bumptech.glide.Glide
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
    private lateinit var profileButton: Button
    private var queueList: ListView? = null
    private var queueSignature = ""
    private var localView = false
    private var offlineView = false
    private var localItems: List<MediaItem> = emptyList()
    private lateinit var localPick: Button
    private lateinit var miniCover: ImageView
    private lateinit var subtitle: TextView
    private var metadataOnly = false
    private var selectedMetadata: PublicCatalog.Track? = null
    private var localLoaded = false
    private var selectedSection = 0
    private var catalogRows: List<PublicCatalog.Entry> = emptyList()
    private lateinit var libraryPanel: LinearLayout
    private lateinit var playerView: View
    private lateinit var catalogMessage: TextView
    private lateinit var catalogHeading: TextView
    private lateinit var navButtons: ArrayList<Button>
    private var largeScreen = false
    private var browsing = true
    private var collectionTracks: List<PublicCatalog.Track>? = null
    private var catalogGeneration = 0
    private var catalogTask: java.util.concurrent.Future<*>? = null
    private val catalogWorker = Executors.newSingleThreadExecutor()
    private var catalogState = ""
    private var remoteCover: String? = null
    private var pendingIndex = 0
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
        override fun onEvents(player: Player, events: Player.Events) { refresh() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("radio", MODE_PRIVATE)
        val wide = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val screenW = resources.configuration.screenWidthDp
        val screenH = resources.configuration.screenHeightDp
        val large = wide && screenW >= 760 && screenH >= 400
        largeScreen = large
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(10),dp(6),dp(10),dp(6))
            background = NeonDashboardBackground()
        }
        fun label(value: String, size: Float, color: Int = Color.WHITE) = TextView(this).apply {
            text = value; textSize = size; setTextColor(color); gravity = Gravity.CENTER_VERTICAL
            maxLines = 2; ellipsize = TextUtils.TruncateAt.END
        }
        fun add(row: LinearLayout, view: View, weight: Float = 1f, height: Int = 48) {
            row.addView(view,LinearLayout.LayoutParams(0,dp(height),weight).apply { setMargins(dp(3),dp(2),dp(3),dp(2)) })
        }
        fun panel(view: LinearLayout) { view.background = rounded(Color.argb(175,14,7,10),18); view.setPadding(dp(6),dp(4),dp(6),dp(4)) }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        if(!large) {
            header.addView(ImageView(this).apply { setImageResource(R.mipmap.ic_launcher); contentDescription = "Radio Jindungo" },LinearLayout.LayoutParams(dp(38),dp(38)))
            header.addView(label("RADIO JINDUNGO",if(wide) 16f else 19f).apply {
                setTypeface(null,Typeface.BOLD); maxLines = 1; setPadding(dp(6),0,0,0)
            },LinearLayout.LayoutParams(0,-2,1f))
        } else {
            header.addView(label(getString(R.string.public_artist),14f,muted).apply {
                setPadding(dp(10),0,dp(6),0)
            },LinearLayout.LayoutParams(-2,-2))
        }
        artistLabel = label(prefs.getString("artist","@dj_jindungo") ?: "@dj_jindungo",13f,muted)
        profileButton = button(artistLabel.text.toString()) { chooseArtist() }
        profileButton.background = touch(Color.rgb(79,11,21),14)
        if(wide) header.addView(profileButton,LinearLayout.LayoutParams(if(large) 0 else -2,dp(48),if(large) 1f else 0f))
        if(large) header.addView(button("⇄  " + getString(R.string.change_artist)) { chooseArtist() },LinearLayout.LayoutParams(-2,dp(48)))
        header.addView(button(if(large) "⚙" else getString(R.string.settings)) { showSettings() }.apply { contentDescription = getString(R.string.settings) },LinearLayout.LayoutParams(if(large) dp(48) else -2,dp(48)))
        root.addView(header)
        if(!wide) root.addView(profileButton,LinearLayout.LayoutParams(-1,dp(48)))
        val main = LinearLayout(this).apply { orientation = if(wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
        val nav = LinearLayout(this).apply { orientation = if(large) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL }
        if(large) {
            val brand = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "Radio Jindungo"
                setFallbackArt(this)
            }
            nav.addView(brand,LinearLayout.LayoutParams(-1,0,1f).apply { bottomMargin = dp(4) })
        }
        navButtons = arrayListOf<Button>()
        val navNames = intArrayOf(R.string.songs,R.string.albums,R.string.playlists,R.string.local_player)
        val navIcons = intArrayOf(R.drawable.ic_music_note,R.drawable.ic_album_disc,R.drawable.ic_playlist_lines,R.drawable.ic_offline_folder)
        navNames.forEachIndexed { index,res ->
            val item = button(getString(res)) {
                if(index == 3) openLocalLibrary()
                else {
                    selectedSection = index
                    navButtons.forEachIndexed { i,v -> v.background = touch(if(i == index) red else surface,26) }
                    showCatalogSection(index)
                }
            }
            navButtons.add(item); item.background = touch(if(index == 0) red else surface,26)
            item.setCompoundDrawablesWithIntrinsicBounds(if(large) navIcons[index] else 0,if(large) 0 else navIcons[index],0,0)
            item.compoundDrawablePadding = dp(2)
            item.textSize = if(large) 15f else 11f
            item.gravity = if(large) Gravity.CENTER_VERTICAL or Gravity.START else Gravity.CENTER
            if(large) item.setPadding(dp(12),0,dp(8),0)
            if(large) nav.addView(item,LinearLayout.LayoutParams(-1,dp(48)).apply { bottomMargin = dp(4) })
            else add(nav,item,1f,56)
        }
        if(large) main.addView(nav,LinearLayout.LayoutParams(0,-1,0.19f).apply { rightMargin = dp(6) })
        else root.addView(nav)
        val player = LinearLayout(this).apply { orientation = if(wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; panel(this) }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        cover = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = getString(R.string.no_artwork)
            background = rounded(surface,14); clipToOutline = true
        }
        setFallbackArt(cover)
        val size = if(large) minOf((screenW * 0.18f).toInt(),screenH-180).coerceIn(84,250)
            else if(wide) minOf((screenW * 0.36f).toInt(),screenH-140).coerceIn(64,230)
            else (screenW - 100).coerceIn(130,300)
        left.addView(cover,LinearLayout.LayoutParams(dp(size),dp(size)))
        player.addView(left,if(wide) LinearLayout.LayoutParams(0,-1,if(large) 0.40f else 0.43f) else LinearLayout.LayoutParams(-1,-2))
        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(6),dp(2),dp(6),dp(2)) }
        now = label(getString(R.string.no_track),if(wide) 20f else 25f).apply { setTypeface(null,Typeface.BOLD) }
        detail = label(getString(R.string.catalog_pending),14f,muted).apply { maxLines = 1 }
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
        right.addView(progress,LinearLayout.LayoutParams(-1,dp(28)))
        times = label("0:00 / 0:00",12f,muted).apply { gravity = Gravity.END }
        right.addView(times)
        val controls = LinearLayout(this).apply { gravity = Gravity.CENTER }
        previous = transport(R.drawable.ic_previous,R.string.previous) { controller?.seekToPreviousMediaItem() }
        play = transport(R.drawable.ic_play,R.string.play,true) { togglePlayback() }
        next = transport(R.drawable.ic_next,R.string.next) { controller?.seekToNextMediaItem() }
        val mainPlaySize = if(large && screenW >= 1000) 78 else 60
        add(controls,previous,1f,52)
        controls.addView(play,LinearLayout.LayoutParams(dp(mainPlaySize),dp(mainPlaySize)).apply { setMargins(dp(4),dp(4),dp(4),dp(4)) })
        add(controls,next,1f,52)
        right.addView(controls)
        val options = LinearLayout(this)
        shuffle = button(getString(R.string.shuffle_off)) { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
        queue = button(getString(R.string.queue_count,0)) { showQueue() }
        add(options,shuffle); add(options,queue); right.addView(options)
        player.addView(right,if(wide) LinearLayout.LayoutParams(0,-1,0.60f) else LinearLayout.LayoutParams(-1,-2))
        playerView = ScrollView(this).apply { addView(player); isFillViewport = true; isVerticalScrollBarEnabled = false }
        main.addView(playerView,if(wide) LinearLayout.LayoutParams(0,-1,if(large) 0.54f else 1f) else LinearLayout.LayoutParams(-1,-1))
        libraryPanel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; panel(this) }
        val libraryHeader = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        catalogHeading = label(getString(R.string.songs),17f).apply { setTypeface(null,Typeface.BOLD) }
        libraryHeader.addView(catalogHeading,LinearLayout.LayoutParams(0,-2,1f))
        libraryHeader.addView(button("↻") { if(offlineView) restoreLocal() else if(localView) refresh() else showCatalogSection(selectedSection) }.apply { contentDescription = getString(R.string.refresh_catalog); textSize = 24f },LinearLayout.LayoutParams(dp(48),dp(48)))
        localPick = button("+") { showLocalSources() }.apply { contentDescription = getString(R.string.folder_pick); textSize = 23f; visibility = View.GONE }
        libraryHeader.addView(localPick,LinearLayout.LayoutParams(dp(48),dp(48)))
        libraryPanel.addView(libraryHeader)
        subtitle = label("",12f,Color.rgb(255,115,112)).apply { setPadding(dp(6),0,dp(6),dp(4)); maxLines = 1 }
        libraryPanel.addView(subtitle)
        catalogMessage = label("",13f,muted).apply { maxLines = 4 }
        libraryPanel.addView(catalogMessage)
        queueList = ListView(this).apply {
            divider = null; dividerHeight = dp(5); clipToPadding = false; setPadding(dp(2),dp(2),dp(2),dp(4))
            setOnItemClickListener { _,_,index,_ ->
                if(offlineView) playLocal(index)
                else if(localView) controller?.let { p -> if(index < p.mediaItemCount) { p.seekToDefaultPosition(index); p.play(); showPlayer() } }
                else selectCatalogEntry(index)
            }
        }
        libraryPanel.addView(queueList,LinearLayout.LayoutParams(-1,0,1f))
        main.addView(libraryPanel,when {
            large -> LinearLayout.LayoutParams(0,-1,0.27f).apply { leftMargin = dp(6) }
            wide -> LinearLayout.LayoutParams(0,-1,1f)
            else -> LinearLayout.LayoutParams(-1,-1)
        })
        root.addView(main,LinearLayout.LayoutParams(-1,0,1f))
        val footer = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(0xEA510A15.toInt(),0xDF140407.toInt(),0xED6C0814.toInt())).apply { cornerRadius = dp(18).toFloat(); setStroke(dp(2),Color.rgb(237,45,52)) }; setPadding(dp(8),dp(4),dp(8),dp(4)) }
        if(large) footer.addView(ImageView(this).apply { setFallbackArt(this); scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = "Radio Jindungo" },LinearLayout.LayoutParams(dp(94),dp(52)).apply { rightMargin = dp(12) })
        miniCover = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = rounded(surface,10); clipToOutline = true; setImageResource(R.mipmap.ic_launcher); setOnClickListener { showPlayer() } }
        footer.addView(miniCover,LinearLayout.LayoutParams(dp(44),dp(44)).apply { rightMargin = dp(8) })
        miniTitle = label(getString(R.string.no_track),13f).apply { maxLines = 2; setTypeface(null,Typeface.BOLD); setOnClickListener { showPlayer() } }
        miniArtist = label("",12f,muted).apply { maxLines = 1; setOnClickListener { showPlayer() } }
        footer.addView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(miniTitle); addView(miniArtist) },LinearLayout.LayoutParams(0,-2,1f))
        miniPrevious = transport(R.drawable.ic_previous,R.string.previous) { controller?.seekToPreviousMediaItem() }
        miniPlay = transport(R.drawable.ic_play,R.string.play,true) { togglePlayback() }
        miniNext = transport(R.drawable.ic_next,R.string.next) { controller?.seekToNextMediaItem() }
        listOf(miniPrevious,miniPlay,miniNext).forEach {
            footer.addView(it,LinearLayout.LayoutParams(dp(48),dp(48)).apply { leftMargin = dp(3) })
        }
        root.addView(footer)
        status = label(getString(R.string.catalog_pending),12f,muted).apply { gravity = Gravity.CENTER; maxLines = 1 }
        root.addView(status)
        val container = root
        if(Build.VERSION.SDK_INT >= 30) container.setOnApplyWindowInsetsListener { view,insets ->
            val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout())
            view.setPadding(bars.left + dp(10),bars.top + dp(6),bars.right + dp(10),bars.bottom + dp(6))
            insets
        }
        setContentView(container)
        showCatalogSection(0)
    }

    private fun setFallbackArt(view: ImageView) {
        try {
            val image = assets.open("branding/radio-jindungo.webp").use { android.graphics.drawable.Drawable.createFromStream(it,null) }
            if(image != null) { view.setImageDrawable(image); return }
        } catch (_: java.io.IOException) { }
        view.setImageResource(R.drawable.ic_empty_cover)
    }

    private fun togglePlayback() {
        controller?.let { p ->
            if(p.playWhenReady) p.pause() else if(p.mediaItemCount > 0) {
                if(p.playbackState == Player.STATE_ENDED) p.seekToDefaultPosition(p.currentMediaItemIndex)
                p.play()
            }
        }
    }

    private fun showSettings() {
        AlertDialog.Builder(this).setItems(arrayOf(getString(R.string.language),getString(R.string.change_artist),getString(R.string.local_audio),getString(R.string.catalog_provider))) { _,i ->
            when(i) { 0 -> chooseLanguage(); 1 -> chooseArtist(); 2 -> showLocalSources(); else -> configureProvider() }
        }.show()
    }

    private fun configureProvider() {
        val prefs = getSharedPreferences("radio",MODE_PRIVATE)
        val input = EditText(this).apply {
            setSingleLine(true); inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setText(prefs.getString("catalog_provider","")); hint = "https://"
        }
        val dialog = AlertDialog.Builder(this).setTitle(R.string.catalog_provider)
            .setMessage(R.string.catalog_provider_help).setView(input)
            .setPositiveButton(R.string.save,null).setNegativeButton(android.R.string.cancel,null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val value = input.text.toString().trim()
                if(value.isNotEmpty() && PublicCatalog.endpoint(value) == null) input.error = getString(R.string.catalog_provider_invalid)
                else {
                    prefs.edit().putString("catalog_provider",value).apply()
                    dialog.dismiss(); showCatalogSection(selectedSection)
                }
            }
        }
        dialog.show()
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
        catalogHeading.setText(intArrayOf(R.string.songs,R.string.albums,R.string.playlists)[section])
        navButtons.forEachIndexed { i,v -> v.background = touch(if(i == section) red else surface,26) }
        updatePanels()
        val handle = artistLabel.text.toString()
        val provider = getSharedPreferences("radio",MODE_PRIVATE).getString("catalog_provider","").orEmpty()
        catalogTask?.cancel(true)
        val generation = ++catalogGeneration
        if(provider.isBlank() && (!handle.equals("@dj_jindungo",true) || section == 1)) {
            catalogState = getString(if(section == 1 && handle.equals("@dj_jindungo",true)) R.string.albums_unavailable else R.string.catalog_provider_missing)
            refresh()
            return
        }
        catalogState = getString(R.string.catalog_loading)
        refresh()
        catalogTask = catalogWorker.submit {
            val result = runCatching { if(provider.isBlank()) PublicCatalog.loadArtistMetadata(handle,section) else PublicCatalog.MetadataFeed(PublicCatalog.load(provider,handle,section),"") }
            runOnUiThread {
                if(isDestroyed || generation != catalogGeneration) return@runOnUiThread
                val data = result.getOrNull()
                catalogRows = data?.entries.orEmpty()
                metadataOnly = provider.isBlank()
                subtitle.text = if(data != null && metadataOnly) getString(R.string.catalog_export_date,data.exportedAt.take(10)) else ""
                catalogState = if(result.isFailure) getString(R.string.catalog_load_error)
                    else if(catalogRows.isEmpty()) getString(R.string.catalog_empty) else if(metadataOnly) getString(R.string.metadata_only) else ""
                refresh()
            }
        }
    }

    private fun selectCatalogEntry(index: Int) {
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

    private fun playCatalog(tracks: List<PublicCatalog.Track>,index: Int) {
        if(index !in tracks.indices) return
        if(tracks[index].audio == null) {
            if((controller?.mediaItemCount ?: 0) == 0) { selectedMetadata = tracks[index]; showPlayer(); refresh() }
            Toast.makeText(this,R.string.stream_pending,Toast.LENGTH_LONG).show(); return
        }
        if(controller == null) { Toast.makeText(this,R.string.engine_unavailable,Toast.LENGTH_SHORT).show(); return }
        val playable = tracks.filter { it.audio != null }
        pendingIndex = playable.indexOfFirst { it.id == tracks[index].id }.coerceAtLeast(0)
        pendingItems = playable.map { track ->
            val metadata = MediaMetadata.Builder().setTitle(track.title).setArtist(track.artist)
            track.cover?.let { metadata.setArtworkUri(Uri.parse(it)) }
            MediaItem.Builder().setMediaId("catalog:" + track.id).setUri(requireNotNull(track.audio))
                .setMediaMetadata(metadata.build()).build()
        }
        showPlayer()
        loadPending()
        refresh()
    }

    private data class LibraryRow(val id: String,val title: String,val artist: String,val cover: String?,val marker: String = "›")
    private inner class LibraryAdapter(private val rows: List<LibraryRow>) : BaseAdapter() {
        override fun getCount() = rows.size
        override fun getItem(position: Int) = rows[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = (convertView as? LinearLayout) ?: LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8),dp(6),dp(8),dp(6))
                background = rounded(Color.rgb(32,27,34),16)
                minimumHeight = dp(76)
                addView(ImageView(this@MainActivity).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = rounded(surface,10); clipToOutline = true; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO },LinearLayout.LayoutParams(dp(60),dp(60)))
                val words = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10),0,0,0) }
                words.addView(TextView(this@MainActivity).apply { textSize = 15f; setTextColor(Color.WHITE); maxLines = 2; ellipsize = TextUtils.TruncateAt.END; setTypeface(null,Typeface.BOLD) })
                words.addView(TextView(this@MainActivity).apply { textSize = 12f; setTextColor(muted); maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
                addView(words,LinearLayout.LayoutParams(0,-2,1f))
                addView(TextView(this@MainActivity).apply { textSize = 21f; setTextColor(Color.rgb(255,106,108)); gravity = Gravity.CENTER },LinearLayout.LayoutParams(dp(30),dp(48)))
            }
            val item = rows[position]
            val active = controller?.currentMediaItem?.mediaId?.let { it == item.id || it == "catalog:" + item.id } == true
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
        catalogGeneration++
        catalogTask?.cancel(true)
        offlineView = true
        localView = false
        browsing = true
        localPick.visibility = View.VISIBLE
        navButtons.forEachIndexed { i,v -> v.background = touch(if(i == 3) red else surface,26) }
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
        if(index !in localItems.indices || controller == null) return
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
        val p = controller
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
                    profileButton.text = handle
                    dialog.dismiss()
                    showCatalogSection(selectedSection)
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
        catalogGeneration++
        catalogTask?.cancel(true)
        catalogWorker.shutdownNow()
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
        getSharedPreferences("radio",MODE_PRIVATE).edit()
            .putInt("local_source_mode",requestCode)
            .putString("local_source_uris",org.json.JSONArray(selected.map { it.toString() }).toString()).apply()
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
        p.setMediaItems(items,pendingIndex.coerceIn(items.indices),0L)
        p.prepare()
        p.play()
    }

    private fun refresh() {
        val p = controller
        val count = p?.mediaItemCount ?: 0
        val remote = p?.currentMediaItem?.mediaId?.startsWith("catalog:") == true
        val preview = selectedMetadata.takeIf { count == 0 }
        now.text = p?.mediaMetadata?.title?.toString()?.let { if(remote) it else LocalLibrary.cleanTitle(it) } ?: preview?.title ?: getString(R.string.no_track)
        detail.text = if(count > 0) p?.playerError?.let { getString(R.string.playback_error,it.errorCodeName) }
            ?: p?.mediaMetadata?.artist?.toString() ?: getString(R.string.local_audio)
            else if(preview != null) getString(R.string.stream_pending) else getString(R.string.catalog_pending)
        status.text = when {
            scanning -> getString(R.string.scanning)
            scanMessage != null -> scanMessage
            else -> if(remote) getString(R.string.catalog_native) else if(count > 0) getString(R.string.local_audio) else catalogState
        }
        play.isEnabled = count > 0
        previous.isEnabled = p?.hasPreviousMediaItem() == true
        next.isEnabled = p?.hasNextMediaItem() == true
        shuffle.isEnabled = count > 1
        queue.isEnabled = count > 0
        play.setImageResource(if(p?.playWhenReady == true) R.drawable.ic_pause else R.drawable.ic_play)
        play.contentDescription = getString(if(p?.playWhenReady == true) R.string.pause else R.string.play)
        shuffle.text = getString(if(p?.shuffleModeEnabled == true) R.string.shuffle_on else R.string.shuffle_off)
        queue.text = getString(R.string.queue_count,count)
        miniTitle.text = if(count > 0) now.text else getString(R.string.no_track)
        miniArtist.text = if(count > 0) p?.mediaMetadata?.artist?.toString() ?: getString(R.string.local_player) else ""
        miniPlay.isEnabled = play.isEnabled
        miniPrevious.isEnabled = previous.isEnabled
        miniNext.isEnabled = next.isEnabled
        miniPlay.setImageResource(if(p?.playWhenReady == true) R.drawable.ic_pause else R.drawable.ic_play)
        miniPlay.contentDescription = play.contentDescription
        catalogMessage.text = if(offlineView) (if(scanning) getString(R.string.scanning) else scanMessage.orEmpty()) else if(localView) "" else catalogState
        catalogMessage.visibility = if(catalogMessage.text.isEmpty()) View.GONE else View.VISIBLE
        queueList?.let { list ->
            val rows = if(offlineView) localItems.map { m -> LibraryRow(m.mediaId,m.mediaMetadata.title?.toString().orEmpty(),m.mediaMetadata.artist?.toString() ?: getString(R.string.local_audio),m.mediaMetadata.artworkUri?.toString(),"▶") }
            else if(localView) List(count) { i ->
                val m = p!!.getMediaItemAt(i)
                LibraryRow(m.mediaId,(if(i == p.currentMediaItemIndex) "▶  " else "") + (m.mediaMetadata.title?.toString() ?: getString(R.string.local_audio)),
                    m.mediaMetadata.artist?.toString() ?: getString(R.string.local_audio),m.mediaMetadata.artworkUri?.toString())
            } else collectionTracks?.map { LibraryRow(it.id,it.title,it.artist,it.cover,if(it.audio == null) "·" else "▶") }
                ?: catalogRows.map { LibraryRow(it.id,it.title,it.artist,it.cover,if(selectedSection != 0) "›" else if(it.tracks.firstOrNull()?.audio == null) "·" else "▶") }
            val signature = rows.toString() + "/" + localView + "/" + offlineView + "/" + p?.currentMediaItem?.mediaId
            if(signature != queueSignature) {
                queueSignature = signature
                list.adapter = LibraryAdapter(rows)
            }
        }
        val bytes = p?.mediaMetadata?.artworkData
        val coverUrl = p?.mediaMetadata?.artworkUri?.toString() ?: preview?.cover
        if(coverUrl != remoteCover || bytes !== artwork) {
            remoteCover = coverUrl
            artwork = bytes
            Glide.with(this).clear(cover)
            Glide.with(this).clear(miniCover)
            if(coverUrl != null && bytes == null) {
                Glide.with(this).load(coverUrl).placeholder(R.drawable.ic_empty_cover).error(R.drawable.ic_empty_cover).into(cover)
                if(count > 0) Glide.with(this).load(coverUrl).placeholder(R.mipmap.ic_launcher).error(R.mipmap.ic_launcher).into(miniCover) else miniCover.setImageResource(R.mipmap.ic_launcher)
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
            if(bitmap != null) { cover.setImageBitmap(bitmap); miniCover.setImageBitmap(bitmap) } else { setFallbackArt(cover); miniCover.setImageResource(R.mipmap.ic_launcher) }
        }
        updateProgress()
    }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
