package au.cardprice.scanner

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import au.cardprice.scanner.camera.SetCode
import au.cardprice.scanner.data.CardInfo
import au.cardprice.scanner.data.PriceHistory
import au.cardprice.scanner.data.PricePoint
import au.cardprice.scanner.data.Printing
import au.cardprice.scanner.data.SearchHit
import au.cardprice.scanner.data.TrollToad
import au.cardprice.scanner.data.TrollToadPrice
import au.cardprice.scanner.data.YgoApi
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate

enum class Screen { Scan, Result, SearchResults }

enum class Range(val label: String, val days: Long) {
    M1("1M", 30), M3("3M", 90), M6("6M", 180), Y1("1Y", 365)
}

sealed interface TtState {
    data object Loading : TtState
    data class Found(val price: TrollToadPrice) : TtState
    data object NotFound : TtState
    data object Failed : TtState
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val historyStore = PriceHistory(app)

    var screen by mutableStateOf(Screen.Scan)
        private set
    private var cameFromSearch = false

    var detectedCode by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    var card by mutableStateOf<CardInfo?>(null)
        private set
    var printings by mutableStateOf<List<Printing>>(emptyList())
        private set
    var selected by mutableStateOf(0)
        private set
    var range by mutableStateOf(Range.M3)

    var history by mutableStateOf<List<PricePoint>>(emptyList())
        private set
    var historySource by mutableStateOf("")
        private set
    var historyLoading by mutableStateOf(false)
        private set
    var trollToad by mutableStateOf<TtState>(TtState.Loading)
        private set

    var searchResults by mutableStateOf<List<SearchHit>>(emptyList())
        private set

    private var ttJob: Job? = null
    private var historyJob: Job? = null

    val current: Printing? get() = printings.getOrNull(selected)

    // ---- Scanning ----

    fun onCodeSeen(code: String) {
        if (screen == Screen.Scan) detectedCode = code
    }

    fun shutter() {
        val code = detectedCode
        if (code == null) {
            error = "No set code found yet. Hold the card steady with the code inside the green box."
        } else {
            lookupCode(code)
        }
    }

    fun scanPhoto(uri: Uri) = viewModelScope.launch {
        loading = true
        error = null
        try {
            val image = InputImage.fromFilePath(getApplication(), uri)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val text = recognizer.process(image).await().text
            recognizer.close()
            val code = SetCode.find(text)
            if (code == null) {
                error = "Couldn't find a set code in that photo. Try a closer, sharper photo."
                loading = false
            } else {
                detectedCode = code
                lookupCode(code)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            error = "Couldn't read that photo."
            loading = false
        }
    }

    fun clearError() { error = null }
    fun showError(msg: String) { error = msg }

    // ---- Lookups ----

    fun search(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        if (SetCode.isSetCode(q)) {
            lookupCode(q.uppercase())
            return
        }
        viewModelScope.launch {
            loading = true
            error = null
            try {
                val hits = withContext(Dispatchers.IO) { YgoApi.searchByName(q) }
                when (hits.size) {
                    0 -> error = "No cards match \"$q\"."
                    1 -> openCard(hits[0].id, fromSearch = false)
                    else -> {
                        searchResults = hits
                        screen = Screen.SearchResults
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = friendly(e)
            } finally {
                loading = false
            }
        }
    }

    fun lookupCode(code: String) = viewModelScope.launch {
        loading = true
        error = null
        try {
            val found = withContext(Dispatchers.IO) { YgoApi.findBySetCode(code) }
            if (found == null) {
                error = "No card found for $code. Check the code or search by name."
            } else {
                val c = withContext(Dispatchers.IO) { YgoApi.cardById(found.first) }
                showCard(c, code, found.second, fromSearch = false)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            error = friendly(e)
        } finally {
            loading = false
        }
    }

    fun openCard(id: Long, fromSearch: Boolean = true) = viewModelScope.launch {
        loading = true
        error = null
        try {
            val c = withContext(Dispatchers.IO) { YgoApi.cardById(id) }
            showCard(c, null, null, fromSearch)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            error = friendly(e)
        } finally {
            loading = false
        }
    }

    private fun showCard(c: CardInfo, code: String?, rarityHint: String?, fromSearch: Boolean) {
        val list = if (code != null) {
            c.printings.filter { it.setCode.equals(code, ignoreCase = true) }.ifEmpty { c.printings }
        } else c.printings
        val start = list.indexOfFirst { rarityHint != null && it.rarity.equals(rarityHint, true) }
            .coerceAtLeast(0)
        card = c
        printings = list
        cameFromSearch = fromSearch
        screen = Screen.Result
        selectPrinting(start)
    }

    fun selectPrinting(index: Int) {
        val p = printings.getOrNull(index) ?: return
        selected = index
        historyStore.record(p)

        ttJob?.cancel()
        trollToad = TtState.Loading
        ttJob = viewModelScope.launch {
            trollToad = try {
                val r = withContext(Dispatchers.IO) { TrollToad.find(p.setCode, p.rarity) }
                if (r == null) TtState.NotFound else TtState.Found(r)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                TtState.Failed
            }
        }

        historyJob?.cancel()
        historyJob = viewModelScope.launch {
            historyLoading = true
            val remote = try {
                withContext(Dispatchers.IO) { historyStore.remote(p) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                emptyList()
            }
            val today = LocalDate.now().toEpochDay()
            // Use yugiohprices only if it is still being updated (a point in the last 14 days).
            val remoteFresh = remote.size >= 2 && today - remote.last().epochDay <= 14
            if (remoteFresh) {
                history = remote
                historySource = "History from yugiohprices.com"
            } else {
                history = historyStore.local(p)
                historySource = "Saved on this phone each day you check this card"
            }
            historyLoading = false
        }
    }

    fun back() {
        when (screen) {
            Screen.Result -> screen = if (cameFromSearch) Screen.SearchResults else Screen.Scan
            Screen.SearchResults -> screen = Screen.Scan
            Screen.Scan -> Unit
        }
        if (screen == Screen.Scan) detectedCode = null
        error = null
    }

    fun scanAnother() {
        screen = Screen.Scan
        detectedCode = null
        error = null
    }

    private fun friendly(e: Exception): String = when (e) {
        is IOException -> "No internet connection, or the price site didn't answer. Try again."
        else -> "Something went wrong: ${e.message ?: e.javaClass.simpleName}"
    }
}
