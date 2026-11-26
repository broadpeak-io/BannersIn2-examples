package io.broadpeak.examples.pauseads

import android.animation.ValueAnimator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.webkit.WebView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.ui.PlayerView
import org.json.JSONException
import org.json.JSONObject
import tv.broadpeak.simid.controller.CreativeData
import tv.broadpeak.simid.controller.MediaState
import tv.broadpeak.simid.controller.Dimensions
import tv.broadpeak.simid.controller.SimidController
import tv.broadpeak.smartlib.SmartLib
import tv.broadpeak.smartlib.ad.AdBreakData
import tv.broadpeak.smartlib.ad.AdData
import tv.broadpeak.smartlib.ad.AdManager
import tv.broadpeak.smartlib.ad.simid.GenericSimidControllerApi
import tv.broadpeak.smartlib.session.streaming.StreamingSession
import tv.broadpeak.smartlib.session.streaming.StreamingSessionOptions
import java.net.URL

// Create a SIMID controller adapter that extends GenericSimidControllerApi,
// and provide SIMID controller name for logging purpose
class SimidControllerAdapter : GenericSimidControllerApi() {
    override fun getSimidControllerName(): String {
        return "PauseAdsExample"
    }
}

// Pausing the video requests a pause ad; resuming dismisses it.
class PlayerActivity : AppCompatActivity() {

    private var playerContainer: ViewGroup? = null
    private var playerView: PlayerView? = null

    private var player: ExoPlayer? = null

    private var session: StreamingSession? = null

    private var simidControllers: MutableMap<String, SimidController>  = mutableMapOf()
    private var simidWebViews: MutableMap<String, WebView>  = mutableMapOf()

    private var simidControllerAdapter: SimidControllerAdapter? = null

    // Global flag to control animation usage
    private var useAnimations: Boolean = true

    // Pause ads
    private val handler = Handler(Looper.getMainLooper())
    private var pauseAdDelayMs = 0L
    private var creativeParameters: Map<String, String> = emptyMap()
    private var pauseAdRequest: Runnable? = null
    private var activePauseAdBreak: AdBreakData? = null

    // Back dismisses the pause ad (and leaves the video paused)
    private val dismissOnBack = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            Log.d(TAG, "Back pressed: dismissing the pause ad")
            endPauseAd()
        }
    }

    companion object {
        private const val TAG = "PauseAds"

        private const val ANIMATION_DURATION_MS = 300L
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_player)

        playerContainer = findViewById(R.id.playerContainer)
        playerView = findViewById(R.id.playerView)
        onBackPressedDispatcher.addCallback(this, dismissOnBack)

        val b = intent.extras ?: Bundle()
        val inputUrl = b.getString("url") ?: BuildConfig.STREAM_URL.takeIf { it.isNotBlank() } ?: return

        // Settings: delay (seconds) and ap.<name> (creative ad parameters). Defaults come from local.properties,
        // the launch extras override them
        val parameters = mutableMapOf<String, String>()
        JSONObject(BuildConfig.AD_PARAMETERS).let { json -> json.keys().forEach { parameters[it] = json.getString(it) } }
        b.keySet().filter { it.startsWith("ap.") && it.length > 3 }.forEach { parameters[it.removePrefix("ap.")] = b.getString(it).orEmpty() }
        creativeParameters = parameters
        (b.getString("delay") ?: BuildConfig.PAUSE_AD_DELAY).toDoubleOrNull()?.let { if (it > 0) pauseAdDelayMs = (it * 1000).toLong() }
        Log.d(TAG, "Pause ad delay: ${pauseAdDelayMs / 1000.0}s, ad parameters: $creativeParameters")

        player = ExoPlayer.Builder(this).build()

        player!!.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                error.printStackTrace()
            }

            // Pausing requests a pause ad; resuming dismisses it
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (playWhenReady) {
                    onVideoPlay()
                } else if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                    onVideoPaused()
                }
            }
        })

        // Attach player to the view
        playerView?.player = player

        initSmartLib(inputUrl)
        loadStream(inputUrl)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        simidControllers.forEach { (key, controller) ->  controller.reset() }
        simidControllers.clear()
        session?.stopStreamingSession()
        player?.stop()
        player?.release()
        if (session != null) SmartLib.getInstance().release()
    }

    // The Play/Pause keys work at any time. OK and the arrows go to the player controls, or to the creative
    // while a pause ad is shown (it has the focus): only the Play keys resume then.
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val p = player ?: return super.onKeyDown(keyCode, event)
        when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> if (p.playWhenReady) p.pause() else p.play()
            KeyEvent.KEYCODE_MEDIA_PLAY -> p.play()
            KeyEvent.KEYCODE_MEDIA_PAUSE -> p.pause()
            else -> return super.onKeyDown(keyCode, event)
        }
        return true
    }

    @OptIn(UnstableApi::class)
    private fun loadStream(url: String) {
        val result = session!!.getURL(url)

        val streamUrl = if (result != null && !result.isError) result.url else url

        player?.let { sPlayer ->

            val item = MediaItem.Builder()
                .setUri(streamUrl.toUri())
                .build()

            // Create the source
            val dataSourceFactory: DataSource.Factory = DefaultDataSource.Factory(this)
            val source: MediaSource = if (streamUrl.contains("m3u8")) {
                HlsMediaSource.Factory(dataSourceFactory).createMediaSource(item)
            } else {
                DashMediaSource.Factory(dataSourceFactory).createMediaSource(item)
            }

            sPlayer.setMediaSource(source)
            sPlayer.prepare()
            sPlayer.playWhenReady = true
        }
    }

    private fun initSmartLib(url: String) {
        val domain = URL(url).host

        SmartLib.getInstance().init(applicationContext, "", "", domain)

        session = SmartLib.getInstance().createStreamingSession()
        session?.let { sSession ->
            sSession.activateAdvertising()

            // Trackers are sent explicitly when the creative is shown (see showSimidWebView)
            sSession.setOption(StreamingSessionOptions.AD_TRACKERS_NON_LINEAR_AUTO_SEND, false)

            // Ad event callbacks can be invoked off the UI thread: everything is handled on the UI thread, in order
            sSession.setAdEventsListener(object : AdManager.AdEventsListener {
                override fun onPrepareAdBreak(adBreak: AdBreakData) {
                    Log.d(TAG, "onPrepareAdBreak: ${adBreak.id}")
                }

                override fun onAdBreakBegin(adBreakData: AdBreakData) {
                    runOnUiThread {
                        Log.d(TAG, "onAdBreakBegin: ${adBreakData.id} ${adBreakData.ooba?.name}")
                        if (adBreakData.ooba?.name == "pause") {
                            activePauseAdBreak = adBreakData
                            dismissOnBack.isEnabled = true
                        }
                    }
                }

                override fun onPrepareAd(adData: AdData, adBreakData: AdBreakData) {
                    runOnUiThread {
                        Log.d(TAG, "onAdPrepare: ${adData.adId}")

                        if (adData.nonLinearIframeResources.isNotEmpty()) {
                            val iframeResource = adData.nonLinearIframeResources[0]
                            loadSimid(adData.adId, iframeResource.url, injectParameters(iframeResource.parameters), iframeResource.clickURL, (adData.duration.toFloat() / 1000.0F))
                        }
                    }
                }

                override fun onAdBegin(adData: AdData, adBreakData: AdBreakData) {
                    runOnUiThread {
                        Log.d(TAG, "onAdBegin: ${adData.adId} ${adData.startPosition} ${adData.duration} ${adData.index}/${adBreakData.ads.size}")

                        simidControllers[adData.adId]?.start()
                    }
                }

                override fun onAdSkippable(adData: AdData, adBreakData: AdBreakData, adSkippablePosition: Long, adEndPosition: Long, adBreakEndPosition: Long) {
                    Log.d(TAG, "onAdSkippable: $adSkippablePosition $adEndPosition $adBreakEndPosition")
                }

                override fun onAdEnd(adData: AdData, adBreakData: AdBreakData) {
                    runOnUiThread {
                        Log.d(TAG, "onAdEnd: ${adData.adId}")

                        val simidController = simidControllers[adData.adId]
                        if (simidController != null) {
                            simidController.reset()
                            simidControllers.remove(adData.adId)
                            removeWebView(adData.adId)
                        }
                    }
                }

                override fun onAdBreakEnd(adBreakData: AdBreakData) {
                    Log.d(TAG, "onAdBreakEnd: ${adBreakData.id}")
                }
            })

            simidControllerAdapter = SimidControllerAdapter()

            sSession.attachPlayer(player!!)

            // Attach SimidController adapter to the session
            sSession.attachSimidController(simidControllerAdapter)
        }
    }

    private fun loadSimid(adId: String, creativeUri: String, adParameters: String, clickThruUrl: String?, duration: Float) {

        if (playerContainer == null) {
            return
        }

        // Consider player container dimensions as initial creative dimensions.
        // The WebView lays out in dp, and so does the creative: the sizes are given in dp
        val density = resources.displayMetrics.density
        val playerDimensions: Dimensions = Dimensions(0, 0, (playerContainer!!.width / density).toInt(), (playerContainer!!.height / density).toInt())

        Log.d(TAG, "Load SIMID: ${playerDimensions.toString()} $creativeUri $duration")

        val creativeData = CreativeData(adParameters, clickThruUrl)
        val simidController = SimidController(this, applicationContext, playerDimensions, playerDimensions, creativeUri, creativeData, duration)

        simidController.let { controller ->
            controller.onMessageReceived { message -> simidControllerAdapter?.onMessageReceived(message) }
            controller.onMessageSent { message -> simidControllerAdapter?.onMessageSent(message) }

            controller.onAddSimid { webView -> addSimidWebView(adId, webView) }
            controller.onShowSimid { show -> showSimidWebView(adId, show) }
            controller.onResizeSimid { dimensions -> resizeSimid(adId, dimensions) }
            controller.onResizePlayer { dimensions -> resizePlayer(dimensions) }
            controller.onGetMediaState { getMediaState() }
            controller.onPauseMedia { pauseMedia() }
            controller.onPlayMedia { playMedia() }
            controller.onOpenPage { uri -> openPage(uri) }
            controller.onComplete { skipped -> runOnUiThread { completeAd(adId, skipped) } }
            controller.onError { messageType, errorCode, errorMessage -> onError(messageType, errorCode, errorMessage) }
            Log.d(TAG, "Load SIMID controller v${controller.getVersion()} and creative from $creativeUri")

            simidControllers[adId] = controller

            controller.load(false)
        }
    }

    private fun getMediaState(): MediaState {
        return MediaState(
            "",
            player?.currentPosition!!.toFloat() / 1000.0F,
            player?.duration!!.toFloat() / 1000.0F,
            false,
            player?.isDeviceMuted,
            player?.playWhenReady == false,
            player?.volume,
            true
        )
    }

    private fun addSimidWebView(adId: String, webView: WebView): Boolean {
        simidWebViews[adId] = webView
        playerContainer?.addView(webView)
        return true
    }

    private fun removeWebView(adId: String) {
        val webView = simidWebViews.remove(adId)
        webView?.let {
            playerContainer?.removeView(webView)
        }
    }

    private fun showSimidWebView(adId: String, show: Boolean) {
        val webView = simidWebViews[adId]
        webView?.let {
            runOnUiThread {
                webView.visibility = if (show) View.VISIBLE else View.GONE
                if (show) {
                    if (activePauseAdBreak != null) {
                        // Creatives handle keys themselves (resume, discard...): they need the focus
                        webView.isFocusable = true
                        webView.requestFocus()
                    }
                    Log.d(TAG, "sendTracker('impression') + sendTracker('creativeView') for $adId")
                    session?.sendTracker("impression", adId)
                    session?.sendTracker("creativeView", adId)
                }
            }
        }
    }

    // The creative works in dp, the views in pixels
    private fun toPixels(d: Dimensions): Dimensions {
        val density = resources.displayMetrics.density
        return Dimensions((d.x * density).toInt(), (d.y * density).toInt(), (d.width * density).toInt(), (d.height * density).toInt())
    }

    private fun resizeSimid(adId: String, dimensions: Dimensions): Boolean {
        Log.d(TAG, "Resize SIMID: ${dimensions.toString()}")

        val webView = simidWebViews[adId] ?: return false

        // Check if requested SIMID dimensions is not outside original player dimensions
        val px = toPixels(dimensions)
        val widthFits = px.x + px.width <= playerContainer!!.width + 1
        val heightFits = px.y + px.height <= playerContainer!!.height + 1
        if (!widthFits || !heightFits) {
            return false
        }

        resizeView(webView, px, false)
        return true
    }

    private fun resizePlayer(dimensions: Dimensions): Boolean {
        Log.d(TAG, "Resize player: ${dimensions.toString()}")
        val playerView = playerView ?: return false
        resizeView(playerView, toPixels(dimensions), useAnimations)
        return true
    }

    private fun resizeView(view: View, dimensions: Dimensions, animate: Boolean) {
        runOnUiThread {
            if (!animate) {
                // Instant resize without animation
                (view.layoutParams as ViewGroup.MarginLayoutParams).apply {
                    leftMargin = dimensions.x
                    topMargin = dimensions.y
                    width = dimensions.width
                    height = dimensions.height
                }
                view.requestLayout()
            } else {
                // Animated resize
                val fromX = view.left
                val fromY = view.top
                val fromWidth = view.width
                val fromHeight = view.height

                ValueAnimator.ofFloat(0f, 1f).apply {
                    this.duration = ANIMATION_DURATION_MS
                    this.interpolator = AccelerateDecelerateInterpolator()
                    addUpdateListener { va ->
                        val f = va.animatedFraction
                        (view.layoutParams as ViewGroup.MarginLayoutParams).apply {
                            leftMargin = (fromX + (dimensions.x - fromX) * f).toInt()
                            topMargin = (fromY + (dimensions.y - fromY) * f).toInt()
                            width = (fromWidth + (dimensions.width - fromWidth) * f).toInt()
                            height = (fromHeight + (dimensions.height - fromHeight) * f).toInt()
                        }
                        view.requestLayout()
                    }
                }.start()
            }
        }
    }

    private fun pauseMedia(): Boolean {
        Log.d(TAG, "Pause media")
        runOnUiThread {
            player?.pause()
        }
        return true
    }

    private fun playMedia(): Boolean {
        Log.d(TAG, "Play media")
        runOnUiThread {
            player?.play()
        }
        return true
    }

    private fun openPage(uri: String) {
        // There is no browser to open on a TV: the viewer's intent is logged and nothing else happens
        Log.d(TAG, "Open page: $uri (not supported on TV, ignored)")
    }

    private fun completeAd(adId: String, skipped: Boolean) {
        Log.d(TAG, "Complete ad $adId, skipped: $skipped")
        // Skipping a pause ad means the viewer discarded it: close the break but stay paused
        if (skipped && activePauseAdBreak != null) {
            endPauseAd()
        }
    }

    private fun onError(messageType: String, errorCode: Int, errorMessage: String) {
        Log.e(TAG, "Error: message=$messageType errorCode=$errorCode errorMessage=$errorMessage")
    }

    // ---- Pause ads lifecycle ----------------------------------------------

    private fun onVideoPaused() {
        // The end of the stream and pauses caused by the ad itself (e.g. navigation) are not user pauses
        if (session == null || activePauseAdBreak != null || player?.playbackState == Player.STATE_ENDED) return
        cancelPauseAdRequest()
        if (pauseAdDelayMs > 0) {
            Log.d(TAG, "Video paused: requesting the pause ad in ${pauseAdDelayMs / 1000.0}s")
            pauseAdRequest = Runnable { requestPauseAd() }.also { handler.postDelayed(it, pauseAdDelayMs) }
        } else {
            Log.d(TAG, "Video paused")
            requestPauseAd()
        }
    }

    private fun requestPauseAd() {
        pauseAdRequest = null
        if (session == null || player?.playWhenReady == true) return // resumed or stopped in the meantime
        Log.d(TAG, "requestOutOfBandAds('pause')")
        try {
            // autoBegin=true: SmartLib begins the break as soon as the ad arrives
            session!!.requestOutOfBandAds("pause", 0f, true, HashMap())
        } catch (e: Exception) {
            Log.e(TAG, "requestOutOfBandAds failed (is this a broadpeak.io service URL?): ${e.cause?.message ?: e.message}")
        }
    }

    private fun onVideoPlay() {
        cancelPauseAdRequest() // resumed before the delay elapsed: no pause ad
        endPauseAd()
    }

    private fun cancelPauseAdRequest() {
        pauseAdRequest?.let { handler.removeCallbacks(it) }
        pauseAdRequest = null
    }

    private fun endPauseAd() {
        val adBreak = activePauseAdBreak ?: return
        Log.d(TAG, "Pause ad dismissed: endOutOfBandAdBreak")
        session?.endOutOfBandAdBreak(adBreak.id)
        activePauseAdBreak = null
        dismissOnBack.isEnabled = false
        // Back to the player: the next OK shows its controls again
        playerView?.hideController()
        playerView?.requestFocus()
    }

    // The creative's adParameters is a JSON string: merge the extra key-value pairs into it
    private fun injectParameters(adParameters: String): String {
        if (creativeParameters.isEmpty()) return adParameters
        val params = try {
            JSONObject(adParameters)
        } catch (e: JSONException) {
            Log.w(TAG, "adParameters is not valid JSON: starting from an empty object")
            JSONObject()
        }
        creativeParameters.forEach { (name, value) ->
            Log.d(TAG, "Injecting $name = $value into adParameters")
            params.put(name, value)
        }
        return params.toString()
    }
}
