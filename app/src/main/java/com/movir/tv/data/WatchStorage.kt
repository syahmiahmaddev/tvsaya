package com.movir.tv.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

object WatchStorage {
    private const val PREFS = "movir_tv_prefs"
    private const val KEY_HISTORY = "watch_history"
    private const val KEY_WATCHLIST = "watchlist"
    private const val KEY_PREFERRED_SERVER = "preferred_server"

    private val gson = Gson()

    fun getPreferredServer(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString(KEY_PREFERRED_SERVER, "vidy") ?: "vidy"
    }

    fun setPreferredServer(context: Context, serverId: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PREFERRED_SERVER, serverId)
            .apply()
    }

    fun getHistory(context: Context): List<WatchHistoryEntry> {
        val json = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_HISTORY, null) ?: return emptyList()
        val type = object : TypeToken<List<WatchHistoryEntry>>() {}.type
        return runCatching { gson.fromJson<List<WatchHistoryEntry>>(json, type) }
            .getOrDefault(emptyList())
            .sortedByDescending { it.updatedAt }
    }

    fun saveHistory(context: Context, entry: WatchHistoryEntry) {
        val current = getHistory(context).toMutableList()
        current.removeAll { it.tmdbId == entry.tmdbId && it.mediaType == entry.mediaType }
        current.add(0, entry.copy(updatedAt = System.currentTimeMillis()))
        val trimmed = current.take(25)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_HISTORY, gson.toJson(trimmed))
            .apply()
    }

    fun getResumeSeconds(context: Context, tmdbId: Int, mediaType: String, season: Int, episode: Int): Int {
        val match = getHistory(context).firstOrNull {
            it.tmdbId == tmdbId && it.mediaType == mediaType && it.season == season && it.episode == episode
        }
        return match?.resumeSec ?: 0
    }

    fun getWatchlist(context: Context): List<MediaItem> {
        val json = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_WATCHLIST, null) ?: return emptyList()
        val type = object : TypeToken<List<MediaItem>>() {}.type
        return runCatching { gson.fromJson<List<MediaItem>>(json, type) }
            .getOrDefault(emptyList())
    }

    fun isInWatchlist(context: Context, tmdbId: Int, mediaType: String): Boolean {
        return getWatchlist(context).any { it.id == tmdbId && it.resolvedType == mediaType }
    }

    fun toggleWatchlist(context: Context, item: MediaItem): Boolean {
        val current = getWatchlist(context).toMutableList()
        val exists = current.any { it.id == item.id && it.resolvedType == item.resolvedType }
        if (exists) {
            current.removeAll { it.id == item.id && it.resolvedType == item.resolvedType }
        } else {
            current.add(0, item)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_WATCHLIST, gson.toJson(current.take(50)))
            .apply()
        return !exists
    }
}
