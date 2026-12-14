package au.cardprice.scanner

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import au.cardprice.scanner.camera.ScanRead
import au.cardprice.scanner.camera.SetCode
import au.cardprice.scanner.camera.toScanRead
import au.cardprice.scanner.data.HttpException
import au.cardprice.scanner.data.CardInfo
import au.cardprice.scanner.data.PriceHistory
import au.cardprice.scanner.data.PricePoint
import au.cardprice.scanner.data.Printing
import au.cardprice.scanner.data.SearchHit
import au.cardprice.scanner.data.TcgPlayer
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

sealed interface TcgState {
    data object Loading : TcgState
    data class Found(val match: TcgPlayer.Match) : TcgState
    data object NotFound : TcgState
    data object Failed : TcgState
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
    var detectedName by mutableStateOf<String?>(null)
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
    var tcg by mutableStateOf<TcgState>(TcgState.Loading)
        private set

    var searchResults by mutableStateOf<List<SearchHit>>(emptyList())
        private set

    private var ttJob: Job? = null
    private var historyJob: Job? = null

    val current: Printing? get() = printings.getOrNull(selected)

    // ---- Scanning ----

    /** Live camera reads (already confirmed in two frames). */
    fun onRead(read: ScanRead) {
        if (screen != Screen.Scan || loading) return
        read.code?.let { detectedCode = it }
        read.name?.let { detectedName = it }
    }

    /**
     * Shutter pressed. Uses what the live camera already read. Returns false when
     * nothing has been read yet, so the screen takes a sharp still photo instead.
     */
    fun shutter(): Boolean {
        val code = detectedCode
        val name = detectedName
        // No code yet: take a sharp still photo first, it may read the code; the name is the backup.
        if (code == null) return false
        lookupCode(code, name)
        return true
    }

    fun startStill() {
        loading = true
        error = null
    }

    /** Result of reading a still photo (from the shutter or the gallery). */
    fun onStillRead(read: ScanRead?) {
        loading = false
        when {
            read == null -> error = "Couldn't read the photo. Try again."
            read.code != null -> { detectedCode = read.code; detectedName = read.name; lookupCode(read.code, read.name) }
            (read.name ?: detectedName) != null -> {
                val name = read.name ?: detectedName!!
                detectedName = name
                searchName(name)
            }
            else -> error = "Couldn't read the card. Move closer so the name or set code fills more of the frame, or turn on the flash."
        }
    }

    fun scanPhoto(uri: Uri) = viewModelScope.launch {
        startStill()
        val read = try {
            val image = InputImage.fromFilePath(getApplication(), uri)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val text = recognizer.process(image).await()
            recognizer.close()
            text.toScanRead()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }
        onStillRead(read)
    }

    fun clearError() { error = null }
    fun showError(msg: String) { error = msg }

    // ---- Lookups ----

    fun search(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        if (SetCode.isSetCode(q)) {
            lookupCode(q.uppercase(), null)
            return
        }
        searchName(q)
    }

    /** Name search. If a scanned name finds nothing, retry with fewer words (OCR may misread the end). */
    fun searchName(q: String) {
        viewModelScope.launch {
            loading = true
            error = null
            var handedOff = false
            try {
                var hits = withContext(Dispatchers.IO) { YgoApi.searchByName(q) }
                var words = q.split(' ').filter { it.isNotBlank() }
                while (hits.isEmpty() && words.size > 1) {
                    words = words.dropLast(1)
                    hits = withContext(Dispatchers.IO) { YgoApi.searchByName(words.joinToString(" ")) }
                }
                val exact = hits.firstOrNull { it.name.equals(q.trim(), ignoreCase = true) }
                when {
                    hits.isEmpty() -> error = "No cards match \"$q\". Try typing the name."
                    exact != null || hits.size == 1 -> {
                        handedOff = true
                        openCard((exact ?: hits[0]).id, fromSearch = false)
                    }
                    else -> {
                        searchResults = hits
                        screen = Screen.SearchResults
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = friendly(e)
            } finally {
                if (!handedOff) loading = false
            }
        }
    }

    fun lookupCode(code: String, nameHint: String?) = viewModelScope.launch {
        loading = true
        error = null
        var handedOff = false
        try {
            val found = withContext(Dispatchers.IO) { YgoApi.findBySetCode(code) }
            if (found == null) {
                if (nameHint != null) {
                    handedOff = true
                    searchName(nameHint) // e.g. a brand-new set the database doesn't have yet
                } else {
                    error = "No card found for $code. Check the code or search by name."
                }
            } else {
                val c = withContext(Dispatchers.IO) { YgoApi.cardById(found.first) }
                showCard(c, code, found.second, fromSearch = false)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            error = friendly(e)
        } finally {
            if (!handedOff) loading = false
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
        val cardName = card?.name.orEmpty()
        selected = index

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
        tcg = TcgState.Loading
        historyLoading = true
        historyJob = viewModelScope.launch {
            // 1. Live TCGplayer market price for this exact printing.
            val match = try {
                withContext(Dispatchers.IO) { TcgPlayer.find(p.setCode, p.rarity, cardName) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                tcg = TcgState.Failed
                null
            }
            if (tcg !is TcgState.Failed) tcg = if (match != null) TcgState.Found(match) else TcgState.NotFound
            historyStore.record(p, match?.marketPrice ?: p.tcgPrice)

            // 2. Chart: TCGplayer's own history, else yugiohprices.com if still updated, else saved on phone.
            val tcgHistory = match?.let {
                try {
                    withContext(Dispatchers.IO) { TcgPlayer.history(it.productId) }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    emptyList()
                }
            }.orEmpty()
            val today = LocalDate.now().toEpochDay()
            if (tcgHistory.size >= 2) {
                history = tcgHistory
                historySource = "TCGplayer market price history"
            } else {
                val remote = try {
                    withContext(Dispatchers.IO) { historyStore.remote(p) }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    emptyList()
                }
                if (remote.size >= 2 && today - remote.last().epochDay <= 14) {
                    history = remote
                    historySource = "History from yugiohprices.com"
                } else {
                    history = historyStore.local(p)
                    historySource = "Saved on this phone each day you check this card"
                }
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
        if (screen == Screen.Scan) { detectedCode = null; detectedName = null }
        error = null
    }

    fun scanAnother() {
        screen = Screen.Scan
        detectedCode = null
        detectedName = null
        error = null
    }

    private fun friendly(e: Exception): String = when (e) {
        is IOException -> "No internet connection, or the price site didn't answer. Try again."
        is HttpException -> "The card database had a problem (error ${e.code}). Try again in a minute."
        else -> "Something went wrong: ${e.message ?: e.javaClass.simpleName}"
    }
}
