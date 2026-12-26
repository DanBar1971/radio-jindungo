package pt.jindungo.radio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import java.lang.ref.WeakReference

/**
 * System media-session bridge for the existing public WebView player.
 * The Activity remains the owner of the actual audio. If it dies, release
 * the session rather than pretending to play or restarting hidden media.
 * All access occurs on the application main thread.
 */
class EmbedMediaService : Service() {
    interface Controls { fun onEmbedMediaCommand(command: String) }

    companion object {
        const val PLAY = "play"
        const val PAUSE = "pause"
        const val PREVIOUS = "previous"
        const val NEXT = "next"
        const val STOP = "stop"
        private const val CHANNEL = "rj_embed_media"
        private const val NOTIFICATION_ID = 372
        private var owner = WeakReference<Controls>(null)
        private var latest: EmbedMediaState? = null
        private var instance: EmbedMediaService? = null
        private var requested = false

        fun publish(context: Context, target: Controls, state: EmbedMediaState, allowStart: Boolean) {
            owner = WeakReference(target)
            latest = state
            instance?.let { it.render(state); return }
            if (!allowStart || requested || !state.canPause) return
            try {
                requested = true
                // Only request from the visible Activity. The service promotes
                // itself immediately; no attempt to evade background-start limits.
                context.startService(Intent(context, EmbedMediaService::class.java))
            } catch (_: RuntimeException) {
                requested = false
            }
        }

        fun clear(context: Context, target: Controls) {
            if (owner.get() !== target) return
            owner.clear()
            latest = null
            requested = false
            instance?.deactivate()
            context.stopService(Intent(context, EmbedMediaService::class.java))
        }

        private fun command(value: String) {
            val state = latest ?: return
            if ((value == PREVIOUS && !state.previous) || (value == NEXT && !state.next)) return
            owner.get()?.onEmbedMediaCommand(value)
        }
    }

    private lateinit var session: MediaSession
    private lateinit var notifications: NotificationManager
    private var rjArtwork: Bitmap? = null
    private val handler = Handler(Looper.getMainLooper())
    private var displayed: EmbedMediaState? = null
    private var foreground = false
    private val idle = Runnable {
        if (latest?.canPause != true) stopSelf()
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        // The system player needs local artwork; remote cover URIs may not load.
        rjArtwork = BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher)
        notifications = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.embed_media_channel), NotificationManager.IMPORTANCE_LOW)
        )
        session = MediaSession(this, "RadioJindungoPublic").apply {
            @Suppress("DEPRECATION")
            setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
            setSessionActivity(openApp())
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = command(PLAY)
                override fun onPause() = command(PAUSE)
                override fun onSkipToPrevious() = command(PREVIOUS)
                override fun onSkipToNext() = command(NEXT)
                override fun onStop() = command(STOP)
            }, handler)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val state = latest
        if (state == null || owner.get() == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        render(state)
        when (intent?.action) {
            PLAY -> command(PLAY)
            PAUSE -> command(PAUSE)
            PREVIOUS -> command(PREVIOUS)
            NEXT -> command(NEXT)
            STOP -> command(STOP)
        }
        return START_NOT_STICKY
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(this, 370,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun action(value: String, icon: Int, label: Int, code: Int): Notification.Action =
        Notification.Action.Builder(icon, getString(label),
            PendingIntent.getService(this, code, Intent(this, EmbedMediaService::class.java).setAction(value),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).build()

    private fun render(state: EmbedMediaState) {
        if (foreground && state == displayed) return
        val previousDisplay = displayed
        displayed = state
        val phase = state.phase
        val playback = when (phase) {
            EmbedMediaState.Phase.PLAYING -> PlaybackState.STATE_PLAYING
            EmbedMediaState.Phase.BUFFERING -> PlaybackState.STATE_BUFFERING
            EmbedMediaState.Phase.PAUSED -> PlaybackState.STATE_PAUSED
            EmbedMediaState.Phase.ENDED -> PlaybackState.STATE_STOPPED
        }
        var actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP
        if (state.previous) actions = actions or PlaybackState.ACTION_SKIP_TO_PREVIOUS
        if (state.next) actions = actions or PlaybackState.ACTION_SKIP_TO_NEXT
        // Keep metadata stable across buffering and pause transitions.
        if(previousDisplay == null || !state.sameTrack(previousDisplay)) {
        val meta = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, state.id)
            .putString(MediaMetadata.METADATA_KEY_TITLE, state.title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, state.artist)
        // Consistent Radio Jindungo branding on lock-screen/system controls.
        // Keep individual song covers inside the app, not in this system tile.
        rjArtwork?.let {
            meta.putBitmap(MediaMetadata.METADATA_KEY_ART, it)
            meta.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it)
            meta.putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON, it)
        }
        session.setMetadata(meta.build())
        }
        session.setPlaybackState(PlaybackState.Builder().setActions(actions)
            .setState(playback, PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                if (phase == EmbedMediaState.Phase.PLAYING) 1f else 0f).build())
        session.isActive = true
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        builder.setSmallIcon(R.drawable.ic_rj_notification)
            .setLargeIcon(rjArtwork)
            .setContentTitle(state.title).setContentText(state.artist)
            .setContentIntent(openApp()).setOnlyAlertOnce(true).setShowWhen(false)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setOngoing(state.canPause)
        val compact = mutableListOf<Int>()
        var count = 0
        if (state.previous) {
            compact.add(count++)
            builder.addAction(action(PREVIOUS, R.drawable.ic_previous, R.string.previous, 371))
        }
        compact.add(count++)
        builder.addAction(if (state.canPause) action(PAUSE, R.drawable.ic_pause, R.string.pause, 372)
            else action(PLAY, R.drawable.ic_play, R.string.play, 373))
        if (state.next) {
            compact.add(count)
            builder.addAction(action(NEXT, R.drawable.ic_next, R.string.next, 374))
        }
        builder.setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken)
            .setShowActionsInCompactView(*compact.toIntArray()))
        val notification = builder.build()
        if (!foreground) {
            try {
                startForeground(NOTIFICATION_ID, notification)
                foreground = true
            } catch (_: RuntimeException) {
                deactivate()
                stopSelf()
                return
            }
        } else updateMediaNotification(notification)
        handler.removeCallbacks(idle)
        // Keep paused controls for a short time, not an indefinite idle FGS.
        if (!state.canPause) handler.postDelayed(idle, 5 * 60 * 1000L)
    }

    // This notification carries MediaStyle and the active MediaSession token.
    // Android 13 exempts genuine media-session notifications from POST_NOTIFICATIONS:
    // https://developer.android.com/develop/ui/compose/notifications/notification-permission#exemptions
    // Keep the lint exception scoped to this call only; no general notification exemption.
    @android.annotation.SuppressLint("NotificationPermission")
    private fun updateMediaNotification(notification: Notification) {
        notifications.notify(NOTIFICATION_ID, notification)
    }

    private fun deactivate() {
        session.isActive = false
        displayed = null
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE)
        else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        foreground = false
        notifications.cancel(NOTIFICATION_ID)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        command(STOP)
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        deactivate()
        session.release()
        if (instance === this) { instance = null; requested = false }
        super.onDestroy()
    }
}
