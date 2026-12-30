package com.movir.tv.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.KeyEvent
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.movir.tv.R
import com.movir.tv.data.WatchHistoryEntry
import com.movir.tv.data.WatchStorage
import com.movir.tv.player.AdShield
import com.movir.tv.player.ServerHealth
import com.movir.tv.player.StreamServer
import com.movir.tv.player.StreamServers
import com.movir.tv.player.SubtitleRepository
import com.movir.tv.player.SubtitleTrack
import kotlinx.coroutines.launch

class PlayerActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_TMDB_ID = "extra_tmdb_id"
        const val EXTRA_MEDIA_TYPE = "extra_media_type"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_POSTER = "extra_poster"
        const val EXTRA_BACKDROP = "extra_backdrop"
        const val EXTRA_SEASON = "extra_season"
        const val EXTRA_EPISODE = "extra_episode"
        const val EXTRA_SERVER_ID = "extra_server_id"
        private const val FAILOVER_TIMEOUT_MS = 12000L
    }

    private var tmdbId = 0
    private var mediaType = "movie"
    private var title = ""
    private var posterPath: String? = null
    private var backdropPath: String? = null
    private var season = 1
    private var episode = 1

    private var healthyQueue: List<StreamServer> = StreamServers.ALL
    private var currentServerIndex = 0
    private var adsBlockedCount = 0
    private var usingNativeExo = false
    private var videoPlayingInWebView = false
    private var currentStreamUrl: String? = null

    private val sniffedSubtitles = mutableListOf<SubtitleTrack>()
    private var externalSubtitles: List<SubtitleTrack> = emptyList()
    private var availableSubtitles: List<SubtitleTrack> = emptyList()
    private var selectedSubtitle: SubtitleTrack? = null
    private var userDisabledSubtitle = false

    private lateinit var webView: WebView
    private lateinit var exoPlayerView: PlayerView
    private lateinit var loadingOverlay: LinearLayout
    private lateinit var loadingText: TextView
    private lateinit var playerHud: LinearLayout
    private lateinit var playerTitle: TextView
    private lateinit var adBlockedBadge: TextView
    private lateinit var btnSubtitle: Button
    private lateinit var btnNextEpisode: Button
    private lateinit var serverButtonsRow: LinearLayout

    private var exoPlayer: ExoPlayer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val failoverRunnable = Runnable {
        if (!usingNativeExo && !videoPlayingInWebView) {
            triggerAutoFailover("Server tiada stream — menukar ke server lain...")
        }
    }
    private val statusPollRunnable = Runnable {
        checkWebViewPlaybackState()
    }
    private val hideHudRunnable = Runnable {
        playerHud.visibility = View.GONE
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)

        tmdbId = intent.getIntExtra(EXTRA_TMDB_ID, 0)
        mediaType = intent.getStringExtra(EXTRA_MEDIA_TYPE) ?: "movie"
        title = intent.getStringExtra(EXTRA_TITLE) ?: "Now Playing"
        posterPath = intent.getStringExtra(EXTRA_POSTER)
        backdropPath = intent.getStringExtra(EXTRA_BACKDROP)
        season = intent.getIntExtra(EXTRA_SEASON, 1)
        episode = intent.getIntExtra(EXTRA_EPISODE, 1)
        val initialServerId = intent.getStringExtra(EXTRA_SERVER_ID)
            ?: WatchStorage.getPreferredServer(this)

        webView = findViewById(R.id.playerWebView)
        exoPlayerView = findViewById(R.id.exoPlayerView)
        loadingOverlay = findViewById(R.id.playerLoadingOverlay)
        loadingText = findViewById(R.id.playerLoadingText)
        playerHud = findViewById(R.id.playerHud)
        playerTitle = findViewById(R.id.playerTitle)
        adBlockedBadge = findViewById(R.id.adBlockedBadge)
        btnSubtitle = findViewById(R.id.btnSubtitle)
        btnNextEpisode = findViewById(R.id.btnNextEpisode)
        serverButtonsRow = findViewById(R.id.serverButtonsRow)

        exoPlayerView.setShowSubtitleButton(true)
        findViewById<Button>(R.id.btnPlayerBack).setOnClickListener { finish() }
        btnSubtitle.setOnClickListener { showSubtitlePickerDialog() }

        if (mediaType == "tv") {
            btnNextEpisode.visibility = View.VISIBLE
            btnNextEpisode.setOnClickListener {
                episode += 1
                updateTitle()
                startSmartPlayback(initialServerId)
            }
        }

        updateTitle()
        setupBackNavigation()
        setupShieldedWebView()
        startSmartPlayback(initialServerId)
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!dismissControlsIfVisible()) {
                    finish()
                }
            }
        })
    }

    private fun dismissControlsIfVisible(): Boolean {
        val hudVisible = playerHud.visibility == View.VISIBLE
        val exoControlsVisible = usingNativeExo && exoPlayerView.isControllerFullyVisible
        if (hudVisible || exoControlsVisible) {
            toggleHud(false)
            if (usingNativeExo) {
                exoPlayerView.hideController()
            }
            return true
        }
        return false
    }

    private fun updateTitle() {
        playerTitle.text = if (mediaType == "tv") {
            "$title  •  S${season} E${episode}"
        } else {
            title
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupShieldedWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = false
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            userAgentString =
                "Mozilla/5.0 (Linux; Android 13; Android TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                // Layer 1: Kill all popups / new tabs
                incrementBlockedCount()
                return false
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val url = request?.url?.toString() ?: return false
                val activeHost = Uri.parse(view?.url ?: "").host
                if (!AdShield.isAllowedNavigation(url, activeHost)) {
                    incrementBlockedCount()
                    return true // Block off-domain redirect
                }
                return false
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val url = request?.url?.toString() ?: return null
                // Layer 2: Block ad & tracker domains at network level
                if (AdShield.isBlockedRequest(url)) {
                    mainHandler.post { incrementBlockedCount() }
                    return AdShield.emptyResponse()
                }
                // Layer 4: Sniff direct .m3u8 HLS stream for 0%-ad native ExoPlayer
                if (!usingNativeExo && AdShield.isMediaStreamUrl(url)) {
                    mainHandler.post { switchToNativeExoPlayer(url) }
                }
                // Sniff .vtt / .srt subtitle tracks from embed server
                if (AdShield.isSubtitleUrl(url)) {
                    mainHandler.post { onSubtitleUrlSniffed(url) }
                }
                return null
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                videoPlayingInWebView = false
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                loadingOverlay.visibility = View.GONE
                // Layer 3: Inject overlay & window.open killer
                view?.evaluateJavascript(AdShield.ANTI_AD_JS, null)
                // Keep failover active until real video playback or native HLS stream starts
                mainHandler.removeCallbacks(statusPollRunnable)
                mainHandler.postDelayed(statusPollRunnable, 1500)
            }
        }
    }

    private fun startSmartPlayback(preferredId: String) {
        releaseExoPlayer()
        usingNativeExo = false
        currentStreamUrl = null
        sniffedSubtitles.clear()
        externalSubtitles = emptyList()
        availableSubtitles = emptyList()
        selectedSubtitle = null
        userDisabledSubtitle = false
        updateSubtitleButtonLabel()

        exoPlayerView.visibility = View.GONE
        webView.visibility = View.VISIBLE
        loadingOverlay.visibility = View.VISIBLE
        loadingText.text = "Checking stable servers (Vidy priority)..."

        fetchSubtitlesForCurrentMedia()

        lifecycleScope.launch {
            val healthResults = StreamServers.probeAll(tmdbId, mediaType, season, episode)
            val onlyHealthy = healthResults.filter { it.isHealthy }.map { it.server }
            healthyQueue = if (onlyHealthy.isNotEmpty()) onlyHealthy else StreamServers.ALL

            val preferredIdx = healthyQueue.indexOfFirst { it.id == preferredId }
            currentServerIndex = if (preferredIdx >= 0) preferredIdx else 0

            renderHealthyServerButtons(healthResults)
            loadCurrentServer()
        }
    }

    private fun renderHealthyServerButtons(healthResults: List<ServerHealth>) {
        serverButtonsRow.removeAllViews()
        val label = TextView(this).apply {
            text = "Stabil Servers: "
            textSize = 12f
            setTextColor(ContextCompat.getColor(this@PlayerActivity, R.color.text_secondary))
        }
        serverButtonsRow.addView(label)

        val visibleServers = healthResults.filter { it.isHealthy }.ifEmpty { healthResults }
        visibleServers.forEach { health ->
            val btn = Button(this).apply {
                text = "🟢 ${health.server.name} (${health.latencyMs}ms)"
                isAllCaps = false
                textSize = 12f
                setTextColor(ContextCompat.getColor(this@PlayerActivity, R.color.text_primary))
                setBackgroundResource(R.drawable.btn_tv_secondary)
                isFocusable = true
                setPadding(24, 6, 24, 6)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    84
                ).apply { marginEnd = 12 }
                layoutParams = lp
                setOnClickListener {
                    val idx = healthyQueue.indexOfFirst { it.id == health.server.id }
                    if (idx >= 0) {
                        currentServerIndex = idx
                        usingNativeExo = false
                        releaseExoPlayer()
                        exoPlayerView.visibility = View.GONE
                        webView.visibility = View.VISIBLE
                        loadCurrentServer()
                    }
                }
            }
            serverButtonsRow.addView(btn)
        }
    }

    private fun loadCurrentServer() {
        val server = healthyQueue.getOrElse(currentServerIndex) { StreamServers.ALL.first() }
        WatchStorage.setPreferredServer(this, server.id)

        val resumeSec = WatchStorage.getResumeSeconds(this, tmdbId, mediaType, season, episode)
        val url = server.buildUrl(tmdbId, mediaType, season, episode, resumeSec)

        loadingOverlay.visibility = View.VISIBLE
        loadingText.text = "Loading ${server.name} (${server.tag}) • Ad-Shield Active"
        videoPlayingInWebView = false

        mainHandler.removeCallbacks(statusPollRunnable)
        mainHandler.removeCallbacks(failoverRunnable)
        mainHandler.postDelayed(failoverRunnable, FAILOVER_TIMEOUT_MS)

        saveWatchHistory(server.id, resumeSec)
        webView.loadUrl(url)
    }

    private fun checkWebViewPlaybackState() {
        if (usingNativeExo || videoPlayingInWebView || isFinishing || isDestroyed) return
        webView.evaluateJavascript(AdShield.CHECK_PLAYER_STATUS_JS) { raw ->
            val status = raw?.trim('"')
            when (status) {
                "QR_VERIFY" -> {
                    // Pause auto-failover so the user has time to scan the QR verification
                    mainHandler.removeCallbacks(failoverRunnable)
                    loadingOverlay.visibility = View.GONE
                    mainHandler.postDelayed(statusPollRunnable, 2000)
                }
                "BOT_CHECK" -> {
                    mainHandler.removeCallbacks(failoverRunnable)
                    triggerAutoFailover("Server memerlukan semakan robot — menukar server...")
                }
                "PLAYING" -> {
                    videoPlayingInWebView = true
                    mainHandler.removeCallbacks(failoverRunnable)
                }
                else -> {
                    mainHandler.postDelayed(statusPollRunnable, 2000)
                }
            }
        }
    }

    private fun triggerAutoFailover(reason: String) {
        if (currentServerIndex + 1 < healthyQueue.size) {
            currentServerIndex += 1
            loadingText.text = reason
            loadCurrentServer()
        } else {
            loadingOverlay.visibility = View.GONE
        }
    }

    private fun switchToNativeExoPlayer(streamUrl: String) {
        if (usingNativeExo) return
        usingNativeExo = true
        currentStreamUrl = streamUrl
        mainHandler.removeCallbacks(statusPollRunnable)
        mainHandler.removeCallbacks(failoverRunnable)

        // Stop WebView completely so zero background ads run
        webView.stopLoading()
        webView.loadUrl("about:blank")
        webView.visibility = View.GONE

        exoPlayerView.visibility = View.VISIBLE
        loadingOverlay.visibility = View.GONE

        val player = ExoPlayer.Builder(this).build().also { exoPlayer = it }
        exoPlayerView.player = player
        if (selectedSubtitle == null && !userDisabledSubtitle) {
            selectedSubtitle = pickDefaultSubtitle(availableSubtitles)
        }
        updateSubtitleButtonLabel()
        configurePlayerTextTrack(player, selectedSubtitle != null)
        player.setMediaItem(buildExoMediaItem(streamUrl, selectedSubtitle))
        val resumeSec = WatchStorage.getResumeSeconds(this, tmdbId, mediaType, season, episode)
        if (resumeSec > 10) {
            player.seekTo(resumeSec * 1000L)
        }
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                // Fall back to shielded WebView if direct HLS fails
                usingNativeExo = false
                currentStreamUrl = null
                releaseExoPlayer()
                exoPlayerView.visibility = View.GONE
                webView.visibility = View.VISIBLE
                triggerAutoFailover("HLS fallback — switching server...")
            }
        })
        player.prepare()
        player.playWhenReady = true
    }

    private fun fetchSubtitlesForCurrentMedia() {
        lifecycleScope.launch {
            val fetched = SubtitleRepository.fetchExternalSubtitles(tmdbId, mediaType, season, episode)
            externalSubtitles = fetched
            rebuildAvailableSubtitles()
        }
    }

    private fun onSubtitleUrlSniffed(url: String) {
        if (sniffedSubtitles.any { it.url == url }) return
        val track = SubtitleRepository.fromSniffedUrl(url, sniffedSubtitles.size + 1)
        sniffedSubtitles.add(track)
        rebuildAvailableSubtitles()
    }

    private fun rebuildAvailableSubtitles() {
        availableSubtitles = SubtitleRepository.mergeTracks(sniffedSubtitles, externalSubtitles)
        if (selectedSubtitle == null && !userDisabledSubtitle && availableSubtitles.isNotEmpty()) {
            val autoTrack = pickDefaultSubtitle(availableSubtitles)
            if (autoTrack != null) {
                selectedSubtitle = autoTrack
                updateSubtitleButtonLabel()
                if (usingNativeExo) {
                    applySubtitleSelection(autoTrack)
                }
            }
        }
    }

    private fun pickDefaultSubtitle(tracks: List<SubtitleTrack>): SubtitleTrack? {
        return tracks.firstOrNull { it.language == "ms" }
            ?: tracks.firstOrNull { it.language == "en" }
            ?: tracks.firstOrNull()
    }

    private fun buildExoMediaItem(streamUrl: String, subtitle: SubtitleTrack?): ExoMediaItem {
        val builder = ExoMediaItem.Builder().setUri(streamUrl)
        if (subtitle != null) {
            val subConfig = ExoMediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitle.url))
                .setMimeType(subtitle.mimeType)
                .setLanguage(subtitle.language)
                .setLabel(subtitle.label)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            builder.setSubtitleConfigurations(listOf(subConfig))
        }
        return builder.build()
    }

    private fun configurePlayerTextTrack(player: ExoPlayer, enabled: Boolean) {
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !enabled)
            .build()
    }

    private fun applySubtitleSelection(track: SubtitleTrack?) {
        selectedSubtitle = track
        userDisabledSubtitle = (track == null)
        updateSubtitleButtonLabel()

        val player = exoPlayer ?: return
        val streamUrl = currentStreamUrl ?: return
        val pos = player.currentPosition
        val playWhenReady = player.playWhenReady

        configurePlayerTextTrack(player, track != null)
        player.setMediaItem(buildExoMediaItem(streamUrl, track), pos)
        player.prepare()
        player.playWhenReady = playWhenReady
    }

    private fun updateSubtitleButtonLabel() {
        val current = selectedSubtitle
        btnSubtitle.text = if (current != null) {
            "CC: ${current.language.uppercase()}"
        } else {
            "CC: Off"
        }
    }

    private fun showSubtitlePickerDialog() {
        if (!usingNativeExo && availableSubtitles.isEmpty()) {
            Toast.makeText(
                this,
                "Mod WebView: guna butang CC di player atau tunggu stream native.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val labels = mutableListOf("Off (Tiada Subtitle)")
        availableSubtitles.forEach { labels.add(it.label) }

        val checkedIdx = selectedSubtitle?.let { sel ->
            val idx = availableSubtitles.indexOfFirst { it.id == sel.id }
            if (idx >= 0) idx + 1 else 0
        } ?: 0

        AlertDialog.Builder(this)
            .setTitle("Pilih Subtitle (CC)")
            .setSingleChoiceItems(labels.toTypedArray(), checkedIdx) { dialog, which ->
                val chosen = if (which == 0) null else availableSubtitles.getOrNull(which - 1)
                applySubtitleSelection(chosen)
                dialog.dismiss()
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun incrementBlockedCount() {
        adsBlockedCount += 1
        adBlockedBadge.text = "🛡️ $adsBlockedCount Ads Blocked"
    }

    private fun saveWatchHistory(serverId: String, resumeSec: Int) {
        WatchStorage.saveHistory(
            this,
            WatchHistoryEntry(
                tmdbId = tmdbId,
                mediaType = mediaType,
                title = title,
                posterPath = posterPath,
                backdropPath = backdropPath,
                season = season,
                episode = episode,
                resumeSec = resumeSec,
                serverId = serverId
            )
        )
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_DPAD_UP) {
            toggleHud(true)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun toggleHud(show: Boolean) {
        mainHandler.removeCallbacks(hideHudRunnable)
        if (show) {
            playerHud.visibility = View.VISIBLE
            findViewById<Button>(R.id.btnPlayerBack).requestFocus()
            mainHandler.postDelayed(hideHudRunnable, 7000)
        } else {
            playerHud.visibility = View.GONE
        }
    }

    private fun releaseExoPlayer() {
        exoPlayer?.let { p ->
            val sec = (p.currentPosition / 1000L).toInt()
            if (sec > 10) {
                val server = healthyQueue.getOrElse(currentServerIndex) { StreamServers.ALL.first() }
                saveWatchHistory(server.id, sec)
            }
            p.release()
        }
        exoPlayer = null
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        releaseExoPlayer()
        webView.destroy()
        super.onDestroy()
    }
}
