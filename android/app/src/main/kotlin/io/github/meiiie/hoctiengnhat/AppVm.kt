package io.github.meiiie.hoctiengnhat

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.meiiie.hoctiengnhat.audio.Engine
import io.github.meiiie.hoctiengnhat.audio.Player
import io.github.meiiie.hoctiengnhat.audio.Recorder
import io.github.meiiie.hoctiengnhat.data.*
import kotlinx.coroutines.*

class AppVm(app: Application) : AndroidViewModel(app) {
    val repo = Repo(app)
    private val store = Store(app.filesDir)
    val player = Player(app)
    val recorder = Recorder()
    val engine = Engine(app)

    var study by mutableStateOf<Study?>(null); private set
    var failed by mutableStateOf(false); private set
    /** Bumped on every state change so screens reading it recompose. */
    var rev by mutableIntStateOf(0); private set
    val stack = mutableStateListOf("home")
    private var saveJob: Job? = null

    init { load() }

    fun load() {
        failed = false
        viewModelScope.launch {
            try {
                val st = withContext(Dispatchers.IO) { store.load() }
                val words = repo.words(repo.levels)
                val s = Study(st, words, { touch() })
                s.unlock()
                study = s
            } catch (e: Exception) { failed = true }
        }
    }

    fun touch() { rev++; scheduleSave() }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(600)
            flush()
        }
    }

    suspend fun flush() {
        val s = study ?: return
        val json = s.st.toJson()
        val day = java.time.LocalDate.now().toString()
        withContext(Dispatchers.IO) { store.save(json, day) }
    }

    fun saveNow() { viewModelScope.launch { saveJob?.cancel(); flush() } }

    // ---------- navigation ----------
    val route: String get() = stack.last()
    fun go(r: String) { stack.add(r) }
    fun back(): Boolean { if (stack.size > 1) { stack.removeAt(stack.size - 1); return true }; return false }
    fun home() { while (stack.size > 1) stack.removeAt(stack.size - 1) }

    // ---------- backup ----------
    fun exportJson(): String { val s = study!!; s.st.toJson(); return org.json.JSONObject().put("app", "hoc-tieng-nhat").put("schema", SCHEMA)
        .put("exported", java.time.Instant.now().toString()).put("data", s.st.root).toString(1) }

    /** Replaces progress with the backup text; returns false when unusable. */
    suspend fun importJson(text: String): Boolean {
        val st = State.parse(text) ?: return false
        withContext(Dispatchers.IO) { store.snapshotBeforeImport() }
        val s = Study(st, study!!.words, { touch() })
        s.unlock()
        study = s; touch(); flush()
        return true
    }

    override fun onCleared() { player.release(); engine.close(); runBlocking { withTimeoutOrNull(1500) { flush() } } }
}
