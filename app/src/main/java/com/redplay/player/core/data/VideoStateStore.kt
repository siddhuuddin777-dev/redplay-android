package com.redplay.player.core.data

import android.content.Context
import com.redplay.player.core.model.DecoderChoice
import com.redplay.player.core.model.VideoPlaybackState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * Lightweight atomic JSON store for per-video resume position, watched progress,
 * audio/subtitle track memory, subtitle timing offset, and preferred decoder.
 */
class VideoStateStore(context: Context) {
    private val file = File(context.filesDir, "video_states.json")
    private val tempFile = File(context.filesDir, "video_states.json.tmp")
    private val mutex = Mutex()

    private val _states = MutableStateFlow<Map<String, VideoPlaybackState>>(emptyMap())
    val states: StateFlow<Map<String, VideoPlaybackState>> = _states.asStateFlow()

    private val _lastPlayedUri = MutableStateFlow<String?>(null)
    val lastPlayedUri: StateFlow<String?> = _lastPlayedUri.asStateFlow()

    @Volatile
    private var loaded = false

    suspend fun ensureLoaded() {
        if (loaded) return
        mutex.withLock {
            if (loaded) return
            val (map, lastUri) = withContext(Dispatchers.IO) { readFromDisk() }
            _states.value = map
            _lastPlayedUri.value = lastUri
            loaded = true
        }
    }

    fun getState(key: String): VideoPlaybackState? = _states.value[key]

    suspend fun setLastPlayedUri(uri: String) {
        ensureLoaded()
        mutex.withLock {
            if (_lastPlayedUri.value == uri) return
            _lastPlayedUri.value = uri
            val snapshot = _states.value
            withContext(Dispatchers.IO) { writeToDisk(snapshot, uri) }
        }
    }

    suspend fun updateState(key: String, markAsLastPlayed: Boolean = false, transform: (VideoPlaybackState) -> VideoPlaybackState) {
        ensureLoaded()
        mutex.withLock {
            val current = _states.value[key] ?: VideoPlaybackState()
            val updated = transform(current)
            val newMap = _states.value.toMutableMap().apply {
                put(key, updated)
                // Keep the state store lean (most recent 1000 videos)
                if (size > 1000) {
                    val oldestKey = entries.minByOrNull { it.value.lastPlayedAtMs }?.key
                    if (oldestKey != null) remove(oldestKey)
                }
            }
            _states.value = newMap
            val lastUri = if (markAsLastPlayed) key else _lastPlayedUri.value
            if (markAsLastPlayed) _lastPlayedUri.value = key
            withContext(Dispatchers.IO) { writeToDisk(newMap, lastUri) }
        }
    }

    private fun readFromDisk(): Pair<Map<String, VideoPlaybackState>, String?> {
        if (!file.exists()) return emptyMap<String, VideoPlaybackState>() to null
        return runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val lastUri = root.optString(KEY_LAST_PLAYED_URI).takeIf { it.isNotEmpty() }
            val result = mutableMapOf<String, VideoPlaybackState>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (key == KEY_LAST_PLAYED_URI) continue
                val obj = root.optJSONObject(key) ?: continue
                result[key] = VideoPlaybackState(
                    positionMs = obj.optLong("pos", 0L),
                    durationMs = obj.optLong("dur", 0L),
                    lastPlayedAtMs = obj.optLong("at", 0L),
                    audioTrackId = obj.optString("audioId").takeIf { it.isNotEmpty() },
                    audioLanguage = obj.optString("audioLang").takeIf { it.isNotEmpty() },
                    subtitleTrackId = obj.optString("subId").takeIf { it.isNotEmpty() },
                    subtitleLanguage = obj.optString("subLang").takeIf { it.isNotEmpty() },
                    subtitleDelayMs = obj.optLong("subDelay", 0L),
                    externalSubtitleUri = obj.optString("extSub").takeIf { it.isNotEmpty() },
                    playbackSpeed = obj.optDouble("speed", 1.0).toFloat(),
                    decoderChoice = obj.optString("decoder")
                        .takeIf { it.isNotEmpty() }
                        ?.let { runCatching { DecoderChoice.valueOf(it) }.getOrNull() },
                    completed = obj.optBoolean("done", false),
                )
            }
            result to lastUri
        }.getOrDefault(emptyMap<String, VideoPlaybackState>() to null)
    }

    private fun writeToDisk(map: Map<String, VideoPlaybackState>, lastUri: String?) {
        runCatching {
            val root = JSONObject()
            if (!lastUri.isNullOrEmpty()) root.put(KEY_LAST_PLAYED_URI, lastUri)
            for ((key, state) in map) {
                val obj = JSONObject().apply {
                    put("pos", state.positionMs)
                    put("dur", state.durationMs)
                    put("at", state.lastPlayedAtMs)
                    state.audioTrackId?.let { put("audioId", it) }
                    state.audioLanguage?.let { put("audioLang", it) }
                    state.subtitleTrackId?.let { put("subId", it) }
                    state.subtitleLanguage?.let { put("subLang", it) }
                    if (state.subtitleDelayMs != 0L) put("subDelay", state.subtitleDelayMs)
                    state.externalSubtitleUri?.let { put("extSub", it) }
                    if (state.playbackSpeed != 1.0f) put("speed", state.playbackSpeed.toDouble())
                    state.decoderChoice?.let { put("decoder", it.name) }
                    if (state.completed) put("done", true)
                }
                root.put(key, obj)
            }
            tempFile.writeText(root.toString(), Charsets.UTF_8)
            if (!tempFile.renameTo(file)) {
                file.writeText(root.toString(), Charsets.UTF_8)
                tempFile.delete()
            }
        }
    }

    companion object {
        private const val KEY_LAST_PLAYED_URI = "__last_played_uri__"
    }
}
