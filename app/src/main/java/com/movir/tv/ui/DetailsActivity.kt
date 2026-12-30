package com.movir.tv.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.movir.tv.R
import com.movir.tv.data.MediaItem
import com.movir.tv.data.TmdbClient
import com.movir.tv.data.WatchStorage
import com.movir.tv.player.StreamServers
import kotlinx.coroutines.launch
import java.util.Locale

class DetailsActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_MEDIA_ITEM = "extra_media_item"
    }

    private lateinit var item: MediaItem
    private var selectedSeason = 1
    private var selectedEpisode = 1
    private var bestServerId = "vidy"
    private var serverIndex = 0

    private lateinit var detailsBackdrop: ImageView
    private lateinit var detailsPoster: ImageView
    private lateinit var detailsBrandType: TextView
    private lateinit var detailsTitle: TextView
    private lateinit var detailsMeta: TextView
    private lateinit var detailsOverview: TextView
    private lateinit var serverHealthStatus: TextView
    private lateinit var btnPlayNow: Button
    private lateinit var btnWatchlist: Button
    private lateinit var btnServerCycle: Button
    private lateinit var episodesSection: LinearLayout
    private lateinit var seasonsContainer: LinearLayout
    private lateinit var episodesRecycler: RecyclerView
    private lateinit var recommendationsSection: LinearLayout
    private lateinit var recommendationsRecycler: RecyclerView

    private val episodeAdapter = EpisodeAdapter { ep ->
        selectedSeason = ep.seasonNumber
        selectedEpisode = ep.episodeNumber
        launchPlayer(ep.seasonNumber, ep.episodeNumber)
    }

    private val recommendationsAdapter = PosterAdapter(
        onItemClick = { rec ->
            val intent = Intent(this, DetailsActivity::class.java).apply {
                putExtra(EXTRA_MEDIA_ITEM, rec)
            }
            startActivity(intent)
        }
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_details)

        @Suppress("DEPRECATION")
        val passed = intent.getSerializableExtra(EXTRA_MEDIA_ITEM) as? MediaItem
        if (passed == null) {
            finish()
            return
        }
        item = passed

        detailsBackdrop = findViewById(R.id.detailsBackdrop)
        detailsPoster = findViewById(R.id.detailsPoster)
        detailsBrandType = findViewById(R.id.detailsBrandType)
        detailsTitle = findViewById(R.id.detailsTitle)
        detailsMeta = findViewById(R.id.detailsMeta)
        detailsOverview = findViewById(R.id.detailsOverview)
        serverHealthStatus = findViewById(R.id.serverHealthStatus)
        btnPlayNow = findViewById(R.id.btnPlayNow)
        btnWatchlist = findViewById(R.id.btnWatchlist)
        btnServerCycle = findViewById(R.id.btnServerCycle)
        episodesSection = findViewById(R.id.episodesSection)
        seasonsContainer = findViewById(R.id.seasonsContainer)
        episodesRecycler = findViewById(R.id.episodesRecyclerView)
        recommendationsSection = findViewById(R.id.recommendationsSection)
        recommendationsRecycler = findViewById(R.id.recommendationsRecyclerView)

        episodesRecycler.layoutManager =
            LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        episodesRecycler.adapter = episodeAdapter

        recommendationsRecycler.layoutManager =
            LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        recommendationsRecycler.adapter = recommendationsAdapter

        findViewById<Button>(R.id.btnDetailsBack).setOnClickListener { finish() }
        btnPlayNow.setOnClickListener { launchPlayer(selectedSeason, selectedEpisode) }
        btnWatchlist.setOnClickListener {
            val added = WatchStorage.toggleWatchlist(this, item)
            updateWatchlistButton(added)
        }
        btnServerCycle.setOnClickListener {
            val servers = StreamServers.ALL
            serverIndex = (serverIndex + 1) % servers.size
            val chosen = servers[serverIndex]
            bestServerId = chosen.id
            btnServerCycle.text = "Server: ${chosen.name}"
        }

        val historyMatch = WatchStorage.getHistory(this).firstOrNull {
            it.tmdbId == item.id && it.mediaType == item.resolvedType
        }
        if (historyMatch != null) {
            selectedSeason = historyMatch.season
            selectedEpisode = historyMatch.episode
        }

        bindBasicInfo()
        updateWatchlistButton(WatchStorage.isInWatchlist(this, item.id, item.resolvedType))
        loadFullDetails()
        loadRecommendations()
        probeServers()
    }

    private fun bindBasicInfo() {
        val isTv = item.resolvedType == "tv"
        detailsBrandType.text = if (isTv) "SERIES" else "FILM"
        detailsTitle.text = item.displayTitle
        val typeLabel = if (isTv) "SERIES" else "MOVIE"
        val rating = if (item.voteAverage > 0) String.format(Locale.US, "★ %.1f", item.voteAverage) else ""
        val genres = item.genres?.joinToString(" • ") { it.name } ?: ""
        detailsMeta.text = listOf(rating, item.year, typeLabel, genres)
            .filter { it.isNotBlank() }
            .joinToString("   •   ")
        detailsOverview.text = item.overview?.takeIf { it.isNotBlank() } ?: "No synopsis available."

        val historyMatch = WatchStorage.getHistory(this).firstOrNull {
            it.tmdbId == item.id && it.mediaType == item.resolvedType
        }
        btnPlayNow.text = when {
            historyMatch != null && isTv -> "▶  Resume S${historyMatch.season}:E${historyMatch.episode}"
            historyMatch != null && historyMatch.resumeSec > 0 -> "▶  Resume"
            else -> "▶  Play"
        }

        Glide.with(this)
            .load(item.backdropUrl)
            .transition(DrawableTransitionOptions.withCrossFade(300))
            .centerCrop()
            .into(detailsBackdrop)
        Glide.with(this)
            .load(item.posterUrl)
            .transition(DrawableTransitionOptions.withCrossFade(250))
            .centerCrop()
            .into(detailsPoster)

        btnPlayNow.requestFocus()
    }

    private fun updateWatchlistButton(inList: Boolean) {
        btnWatchlist.text = if (inList) "✓  In My List" else "+  My List"
    }

    private fun loadFullDetails() {
        lifecycleScope.launch {
            runCatching {
                TmdbClient.getDetails(item.id, item.resolvedType)
            }.onSuccess { full ->
                item = full
                bindBasicInfo()
                if (full.resolvedType == "tv") {
                    val seasons = full.seasons?.filter { it.seasonNumber >= 1 }.orEmpty()
                    if (seasons.isNotEmpty()) {
                        episodesSection.visibility = View.VISIBLE
                        val initialSeason = seasons.firstOrNull { it.seasonNumber == selectedSeason }?.seasonNumber
                            ?: seasons.first().seasonNumber
                        selectedSeason = initialSeason
                        buildSeasonButtons(seasons.map { it.seasonNumber })
                        loadSeason(initialSeason)
                    }
                }
            }
        }
    }

    private fun buildSeasonButtons(seasonNumbers: List<Int>) {
        seasonsContainer.removeAllViews()
        seasonNumbers.forEach { sNum ->
            val isSelected = sNum == selectedSeason
            val btn = Button(this).apply {
                text = "Season $sNum"
                isAllCaps = false
                textSize = 13f
                setTextColor(
                    ContextCompat.getColor(
                        this@DetailsActivity,
                        if (isSelected) R.color.bg_dark else R.color.text_primary
                    )
                )
                setBackgroundResource(if (isSelected) R.drawable.btn_tv_primary else R.drawable.btn_tv_secondary)
                isFocusable = true
                minWidth = 0
                minHeight = 0
                setPadding(36, 12, 36, 12)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    92
                ).apply { marginEnd = 14 }
                layoutParams = lp
                setOnClickListener {
                    selectedSeason = sNum
                    buildSeasonButtons(seasonNumbers)
                    loadSeason(sNum)
                }
            }
            seasonsContainer.addView(btn)
        }
    }

    private fun loadSeason(seasonNumber: Int) {
        lifecycleScope.launch {
            runCatching {
                TmdbClient.getSeasonEpisodes(item.id, seasonNumber)
            }.onSuccess { eps ->
                episodeAdapter.submitList(eps)
                if (eps.isNotEmpty() && eps.none { it.episodeNumber == selectedEpisode }) {
                    selectedEpisode = eps.first().episodeNumber
                }
            }
        }
    }

    private fun loadRecommendations() {
        lifecycleScope.launch {
            runCatching {
                TmdbClient.getRecommendations(item.id, item.resolvedType)
            }.onSuccess { recs ->
                if (recs.isNotEmpty()) {
                    recommendationsSection.visibility = View.VISIBLE
                    recommendationsAdapter.submitList(recs)
                }
            }
        }
    }

    private fun probeServers() {
        lifecycleScope.launch {
            val healthList = StreamServers.probeAll(item.id, item.resolvedType, selectedSeason, selectedEpisode)
            val healthy = healthList.filter { it.isHealthy }
            if (healthy.isNotEmpty()) {
                val top = healthy.first()
                bestServerId = top.server.id
                serverIndex = StreamServers.ALL.indexOfFirst { it.id == bestServerId }.coerceAtLeast(0)
                btnServerCycle.text = "Server: ${top.server.name}"
                val names = healthy.joinToString("  •  ") { "${it.server.name} (${it.latencyMs}ms)" }
                serverHealthStatus.text = "● Ready: $names"
                serverHealthStatus.setTextColor(ContextCompat.getColor(this@DetailsActivity, R.color.accent_green))
            } else {
                serverHealthStatus.text = "● Servers busy — Auto-Failover ready"
            }
        }
    }

    private fun launchPlayer(season: Int, episode: Int) {
        val intent = Intent(this, PlayerActivity::class.java).apply {
            putExtra(PlayerActivity.EXTRA_TMDB_ID, item.id)
            putExtra(PlayerActivity.EXTRA_MEDIA_TYPE, item.resolvedType)
            putExtra(PlayerActivity.EXTRA_TITLE, item.displayTitle)
            putExtra(PlayerActivity.EXTRA_POSTER, item.posterPath)
            putExtra(PlayerActivity.EXTRA_BACKDROP, item.backdropPath)
            putExtra(PlayerActivity.EXTRA_SEASON, season)
            putExtra(PlayerActivity.EXTRA_EPISODE, episode)
            putExtra(PlayerActivity.EXTRA_SERVER_ID, bestServerId)
        }
        startActivity(intent)
    }
}
