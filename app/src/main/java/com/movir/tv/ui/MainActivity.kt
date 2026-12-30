package com.movir.tv.ui

import android.animation.ValueAnimator
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.movir.tv.R
import com.movir.tv.data.CategoryRow
import com.movir.tv.data.MediaItem
import com.movir.tv.data.TmdbClient
import com.movir.tv.data.WatchStorage
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

class MainActivity : AppCompatActivity() {

    private lateinit var heroBackdrop: ImageView
    private lateinit var heroBrandType: TextView
    private lateinit var heroTitle: TextView
    private lateinit var heroMatch: TextView
    private lateinit var heroYear: TextView
    private lateinit var heroTypeBadge: TextView
    private lateinit var heroOverview: TextView
    private lateinit var btnHeroPlay: Button
    private lateinit var btnHeroDetails: Button
    private lateinit var btnHeroWatchlist: Button
    private lateinit var rowsRecycler: RecyclerView
    private lateinit var loadingSpinner: ProgressBar
    private lateinit var emptyStateText: TextView

    private lateinit var leftRail: LinearLayout
    private lateinit var railBrandLogo: TextView
    private lateinit var railLabels: List<TextView>
    private lateinit var railItems: List<LinearLayout>
    private lateinit var railIndicators: Map<String, View>
    private var isRailExpanded = false
    private var railAnimator: ValueAnimator? = null

    private var allRows: List<CategoryRow> = emptyList()
    private var currentHero: MediaItem? = null
    private var currentFilter: String = "home"

    private val rowAdapter = CategoryRowAdapter(
        onItemClick = { openDetails(it) },
        onItemFocused = { updateHero(it) }
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        heroBackdrop = findViewById(R.id.heroBackdrop)
        heroBrandType = findViewById(R.id.heroBrandType)
        heroTitle = findViewById(R.id.heroTitle)
        heroMatch = findViewById(R.id.heroMatch)
        heroYear = findViewById(R.id.heroYear)
        heroTypeBadge = findViewById(R.id.heroTypeBadge)
        heroOverview = findViewById(R.id.heroOverview)
        btnHeroPlay = findViewById(R.id.btnHeroPlay)
        btnHeroDetails = findViewById(R.id.btnHeroDetails)
        btnHeroWatchlist = findViewById(R.id.btnHeroWatchlist)
        rowsRecycler = findViewById(R.id.rowsRecyclerView)
        loadingSpinner = findViewById(R.id.loadingSpinner)
        emptyStateText = findViewById(R.id.emptyStateText)

        leftRail = findViewById(R.id.leftRail)
        railBrandLogo = findViewById(R.id.railBrandLogo)

        rowsRecycler.layoutManager = LinearLayoutManager(this)
        rowsRecycler.adapter = rowAdapter

        setupNav()
        loadHomeData()
    }

    override fun onResume() {
        super.onResume()
        if (allRows.isNotEmpty()) {
            applyFilter(currentFilter)
        }
        currentHero?.let { updateHeroWatchlistButton(it) }
    }

    private fun setupNav() {
        val navSearch = findViewById<LinearLayout>(R.id.navSearch)
        val navHome = findViewById<LinearLayout>(R.id.navHome)
        val navMovies = findViewById<LinearLayout>(R.id.navMovies)
        val navTv = findViewById<LinearLayout>(R.id.navTv)
        val navAnime = findViewById<LinearLayout>(R.id.navAnime)
        val navWatchlist = findViewById<LinearLayout>(R.id.navWatchlist)

        railItems = listOf(navSearch, navHome, navMovies, navTv, navAnime, navWatchlist)
        railLabels = listOf(
            findViewById(R.id.labelSearch),
            findViewById(R.id.labelHome),
            findViewById(R.id.labelMovies),
            findViewById(R.id.labelTv),
            findViewById(R.id.labelAnime),
            findViewById(R.id.labelWatchlist)
        )
        railIndicators = mapOf(
            "home" to findViewById(R.id.indicatorHome),
            "movie" to findViewById(R.id.indicatorMovies),
            "tv" to findViewById(R.id.indicatorTv),
            "anime" to findViewById(R.id.indicatorAnime),
            "watchlist" to findViewById(R.id.indicatorWatchlist)
        )

        railItems.forEach { item ->
            item.setOnFocusChangeListener { _, _ ->
                val anyFocused = railItems.any { it.hasFocus() }
                setRailExpanded(anyFocused)
            }
        }

        navSearch.setOnClickListener {
            startActivity(Intent(this, SearchActivity::class.java))
        }
        navHome.setOnClickListener { applyFilter("home") }
        navMovies.setOnClickListener { applyFilter("movie") }
        navTv.setOnClickListener { applyFilter("tv") }
        navAnime.setOnClickListener { applyFilter("anime") }
        navWatchlist.setOnClickListener { applyFilter("watchlist") }

        btnHeroPlay.setOnClickListener {
            currentHero?.let { item ->
                val historyMatch = WatchStorage.getHistory(this).firstOrNull {
                    it.tmdbId == item.id && it.mediaType == item.resolvedType
                }
                val intent = Intent(this, PlayerActivity::class.java).apply {
                    putExtra(PlayerActivity.EXTRA_TMDB_ID, item.id)
                    putExtra(PlayerActivity.EXTRA_MEDIA_TYPE, item.resolvedType)
                    putExtra(PlayerActivity.EXTRA_TITLE, item.displayTitle)
                    putExtra(PlayerActivity.EXTRA_POSTER, item.posterPath)
                    putExtra(PlayerActivity.EXTRA_BACKDROP, item.backdropPath)
                    if (historyMatch != null) {
                        putExtra(PlayerActivity.EXTRA_SEASON, historyMatch.season)
                        putExtra(PlayerActivity.EXTRA_EPISODE, historyMatch.episode)
                        putExtra(PlayerActivity.EXTRA_SERVER_ID, historyMatch.serverId)
                    }
                }
                startActivity(intent)
            }
        }

        btnHeroDetails.setOnClickListener {
            currentHero?.let { openDetails(it) }
        }

        btnHeroWatchlist.setOnClickListener {
            currentHero?.let { item ->
                WatchStorage.toggleWatchlist(this, item)
                updateHeroWatchlistButton(item)
                if (currentFilter == "watchlist") {
                    applyFilter("watchlist")
                }
            }
        }
    }

    private fun setRailExpanded(expanded: Boolean) {
        if (isRailExpanded == expanded) return
        isRailExpanded = expanded

        val density = resources.displayMetrics.density
        val startW = leftRail.layoutParams.width
        val endW = ((if (expanded) 196 else 68) * density).toInt()

        railAnimator?.cancel()
        railAnimator = ValueAnimator.ofInt(startW, endW).apply {
            duration = 180
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val lp = leftRail.layoutParams
                lp.width = anim.animatedValue as Int
                leftRail.layoutParams = lp
            }
            start()
        }

        railBrandLogo.text = if (expanded) "MOVIR TV" else "M"
        val labelVis = if (expanded) View.VISIBLE else View.GONE
        railLabels.forEach { it.visibility = labelVis }
    }

    private fun updateRailIndicators(activeFilter: String) {
        railIndicators.forEach { (key, view) ->
            view.visibility = if (key == activeFilter) View.VISIBLE else View.INVISIBLE
        }
    }

    private fun loadHomeData() {
        loadingSpinner.visibility = View.VISIBLE
        emptyStateText.visibility = View.GONE

        lifecycleScope.launch {
            runCatching {
                TmdbClient.fetchAllHomeCategories()
            }.onSuccess { rows ->
                loadingSpinner.visibility = View.GONE
                allRows = rows.map { row ->
                    if (row.id == "trending") {
                        row.copy(items = row.items.mapIndexed { idx, media ->
                            if (idx < 10) media.copy(rankNumber = idx + 1) else media
                        })
                    } else {
                        row
                    }
                }
                applyFilter(currentFilter)
                btnHeroPlay.requestFocus()
            }.onFailure { err ->
                loadingSpinner.visibility = View.GONE
                emptyStateText.visibility = View.VISIBLE
                emptyStateText.text = "Failed to load catalog: ${err.message}"
            }
        }
    }

    private fun applyFilter(filter: String) {
        currentFilter = filter
        updateRailIndicators(filter)
        emptyStateText.visibility = View.GONE

        val historyItems = WatchStorage.getHistory(this).map { entry ->
            val pct = if (entry.resumeSec > 0) {
                min(92, max(14, entry.resumeSec / 35))
            } else {
                25
            }
            val badge = if (entry.mediaType == "tv") "S${entry.season}:E${entry.episode}" else "Resume"
            MediaItem(
                id = entry.tmdbId,
                title = if (entry.mediaType == "movie") entry.title else null,
                name = if (entry.mediaType == "tv") entry.title else null,
                posterPath = entry.posterPath,
                backdropPath = entry.backdropPath,
                mediaType = entry.mediaType,
                progressPercent = pct,
                resumeBadge = badge
            )
        }

        val displayRows = when (filter) {
            "movie" -> allRows.mapNotNull { row ->
                val filtered = row.items.filter { it.resolvedType == "movie" }
                if (filtered.isNotEmpty()) row.copy(items = filtered) else null
            }
            "tv" -> allRows.mapNotNull { row ->
                val filtered = row.items.filter { it.resolvedType == "tv" }
                if (filtered.isNotEmpty()) row.copy(items = filtered) else null
            }
            "anime" -> allRows.filter { it.id == "anime" }
            "watchlist" -> {
                val wl = WatchStorage.getWatchlist(this)
                if (wl.isNotEmpty()) listOf(CategoryRow("watchlist", "My List", wl)) else emptyList()
            }
            else -> {
                buildList {
                    if (historyItems.isNotEmpty()) {
                        add(CategoryRow("continue", "Continue Watching", historyItems))
                    }
                    addAll(allRows)
                }
            }
        }

        rowAdapter.submitRows(displayRows)

        val firstItem = displayRows.firstOrNull()?.items?.firstOrNull()
        if (firstItem != null) {
            updateHero(firstItem)
        } else if (filter == "watchlist") {
            emptyStateText.visibility = View.VISIBLE
            emptyStateText.text = "Your My List is empty. Add movies or shows from Details."
        }
    }

    private fun updateHero(item: MediaItem) {
        currentHero = item
        val isTv = item.resolvedType == "tv"
        heroBrandType.text = if (isTv) "SERIES" else "FILM"
        heroTitle.text = item.displayTitle
        heroTypeBadge.text = if (isTv) "SERIES" else "MOVIE"

        if (item.voteAverage > 0) {
            heroMatch.visibility = View.VISIBLE
            heroMatch.text = String.format(Locale.US, "★ %.1f", item.voteAverage)
        } else {
            heroMatch.visibility = View.GONE
        }

        if (item.year.isNotBlank()) {
            heroYear.visibility = View.VISIBLE
            heroYear.text = item.year
        } else {
            heroYear.visibility = View.GONE
        }

        heroOverview.text = item.overview?.takeIf { it.isNotBlank() }
            ?: "Stream instantly in HD with Ad-Shield & multi-server failover."

        val hasResume = WatchStorage.getHistory(this).any {
            it.tmdbId == item.id && it.mediaType == item.resolvedType && it.resumeSec > 0
        }
        btnHeroPlay.text = if (hasResume) "▶  Resume" else "▶  Play"
        updateHeroWatchlistButton(item)

        Glide.with(this)
            .load(item.backdropUrl)
            .transition(DrawableTransitionOptions.withCrossFade(350))
            .centerCrop()
            .into(heroBackdrop)
    }

    private fun updateHeroWatchlistButton(item: MediaItem) {
        val inList = WatchStorage.isInWatchlist(this, item.id, item.resolvedType)
        btnHeroWatchlist.text = if (inList) "✓  My List" else "+  My List"
    }

    private fun openDetails(item: MediaItem) {
        val intent = Intent(this, DetailsActivity::class.java).apply {
            putExtra(DetailsActivity.EXTRA_MEDIA_ITEM, item)
        }
        startActivity(intent)
    }
}
