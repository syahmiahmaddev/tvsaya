package com.movir.tv.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.movir.tv.R
import com.movir.tv.data.MediaItem
import com.movir.tv.data.TmdbClient
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SearchActivity : AppCompatActivity() {

    private lateinit var btnBack: Button
    private lateinit var searchInput: EditText
    private lateinit var btnSearchSubmit: Button
    private lateinit var sectionHeader: TextView
    private lateinit var resultsGrid: RecyclerView
    private lateinit var loading: ProgressBar
    private lateinit var emptyText: TextView

    private var trendingCache: List<MediaItem> = emptyList()
    private var searchJob: Job? = null

    private val adapter = PosterAdapter(
        onItemClick = { item ->
            val intent = Intent(this, DetailsActivity::class.java).apply {
                putExtra(DetailsActivity.EXTRA_MEDIA_ITEM, item)
            }
            startActivity(intent)
        }
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        setContentView(R.layout.activity_search)

        btnBack = findViewById(R.id.btnBack)
        searchInput = findViewById(R.id.searchInput)
        searchInput.showSoftInputOnFocus = false
        searchInput.setOnClickListener {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT)
        }
        btnSearchSubmit = findViewById(R.id.btnSearchSubmit)
        sectionHeader = findViewById(R.id.searchSectionHeader)
        resultsGrid = findViewById(R.id.searchResultsGrid)
        loading = findViewById(R.id.searchLoading)
        emptyText = findViewById(R.id.searchEmptyText)

        resultsGrid.layoutManager = GridLayoutManager(this, 6)
        resultsGrid.adapter = adapter

        btnBack.setOnClickListener { finish() }
        btnSearchSubmit.setOnClickListener { runSearch(focusResult = true) }

        searchInput.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            ) {
                runSearch(focusResult = true)
                true
            } else {
                false
            }
        }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val query = s?.toString()?.trim().orEmpty()
                searchJob?.cancel()
                if (query.isEmpty()) {
                    showTrending()
                    return
                }
                if (query.length >= 2) {
                    searchJob = lifecycleScope.launch {
                        delay(420)
                        runSearch(focusResult = false)
                    }
                }
            }
        })

        loadTrendingFallback()
        searchInput.requestFocus()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val focused = currentFocus
            if (event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN &&
                (focused == searchInput || focused == btnBack || focused == btnSearchSubmit) &&
                adapter.itemCount > 0
            ) {
                hideKeyboard()
                if (focusFirstResult()) {
                    return true
                }
            }
            if ((event.keyCode == KeyEvent.KEYCODE_ENTER || event.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) &&
                focused == searchInput
            ) {
                runSearch(focusResult = true)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun loadTrendingFallback() {
        lifecycleScope.launch {
            runCatching {
                TmdbClient.fetchCategory(TmdbClient.homeCategories.first()).items
            }.onSuccess { items ->
                trendingCache = items
                if (searchInput.text.toString().trim().isEmpty()) {
                    showTrending()
                }
            }
        }
    }

    private fun showTrending() {
        sectionHeader.text = "Trending Now"
        emptyText.visibility = View.GONE
        adapter.submitList(trendingCache)
    }

    private fun runSearch(focusResult: Boolean) {
        val query = searchInput.text.toString().trim()
        if (query.isEmpty()) {
            showTrending()
            return
        }

        if (focusResult) hideKeyboard()
        loading.visibility = View.VISIBLE
        emptyText.visibility = View.GONE
        sectionHeader.text = "Results for \"$query\""

        searchJob?.cancel()
        searchJob = lifecycleScope.launch {
            runCatching {
                TmdbClient.searchMulti(query)
            }.onSuccess { items ->
                loading.visibility = View.GONE
                adapter.submitList(items)
                if (items.isEmpty()) {
                    emptyText.visibility = View.VISIBLE
                    emptyText.text = "No results found for \"$query\"."
                } else if (focusResult) {
                    focusFirstResult()
                }
            }.onFailure { err ->
                loading.visibility = View.GONE
                emptyText.visibility = View.VISIBLE
                emptyText.text = "Search error: ${err.message}"
            }
        }
    }

    private fun focusFirstResult(): Boolean {
        if (adapter.itemCount == 0) return false
        val target = resultsGrid.layoutManager?.findViewByPosition(0) ?: resultsGrid.getChildAt(0)
        if (target != null && target.requestFocus()) {
            return true
        }
        resultsGrid.post {
            val postedTarget = resultsGrid.layoutManager?.findViewByPosition(0) ?: resultsGrid.getChildAt(0)
            postedTarget?.requestFocus()
        }
        return true
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(searchInput.windowToken, 0)
    }
}
