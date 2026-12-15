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
import au.cardprice.scanner.data.CardListStore
import au.cardprice.scanner.data.ListItem
import au.cardprice.scanner.data.PriceSource
import au.cardprice.scanner.export.XlsxWriter
import au.cardprice.scanner.data.PriceHistory
import au.cardprice.scanner.data.PricePoint
import au.cardprice.scanner.data.Printing
import au.cardprice.scanner.data.SearchHit
import au.cardprice.scanner.data.TcgPlayer
import au.cardprice.scanner.data.Rates
import au.cardprice.scanner.data.ShopifyStore
import au.cardprice.scanner.data.StorePrice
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
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

enum class Screen { Scan, Result, SearchResults, CardList }

enum class Range(val label: String, val days: Long) {
    M1("1M", 30), M3("3M", 90), M6("6M", 180), Y1("1Y", 365)
}

sealed interface TcgState {
    data object Loading : TcgState
    data class Found(val match: TcgPlayer.Match) : TcgState
    data object NotFound : TcgState
    data object Failed : TcgState
}

/** A Shopify store's price for the current printing. usd = converted price (null if no rate yet). */
sealed interface StoreState {
    data object Loading : StoreState
    data class Found(val store: StorePrice, val usd: Double?) : StoreState
    data object NotFound : StoreState
    data object Failed : StoreState
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val historyStore = PriceHistory(app)
    private val listStore = CardListStore(app)
    private val rates = Rates(app)

    var screen by mutableStateOf(Screen.Scan)
        private set
    private var resultBack = Screen.Scan
    private var listBack = Screen.Scan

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
    var trollToad by mutableStateOf<StoreState>(StoreState.Loading)
        private set
    var teroy by mutableStateOf<StoreState>(StoreState.Loading)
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
        resultBack = if (fromSearch) Screen.SearchResults else Screen.Scan
        screen = Screen.Result
        selectPrinting(start)
    }

    fun selectPrinting(index: Int) {
        val p = printings.getOrNull(index) ?: return
        val cardName = card?.name.orEmpty()
        selected = index

        ttJob?.cancel()
        trollToad = StoreState.Loading
        teroy = StoreState.Loading
        cardmarketUsd = null
        ttJob = viewModelScope.launch {
            withContext(Dispatchers.IO) { rates.ensureFresh() }
            cardmarketUsd = rates.toUsd(card?.cardmarketEur, "EUR")
            launch { trollToad = storeState(ShopifyStore.TROLL_AND_TOAD, p) }
            launch { teroy = storeState(ShopifyStore.TEROYS_CARDS, p) }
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

    /** Cardmarket price for the whole card (cheapest printing), converted to USD. */
    var cardmarketUsd by mutableStateOf<Double?>(null)
        private set

    /** Cardmarket's price is per card, so it only describes this printing when the card has one printing. */
    val cardmarketIsThisPrinting: Boolean
        get() = (card?.printings?.map { it.setCode to it.rarity }?.distinct()?.size ?: 0) == 1

    private suspend fun storeState(store: ShopifyStore, p: Printing): StoreState = try {
        val r = withContext(Dispatchers.IO) { store.find(p.setCode, p.rarity) }
        if (r == null) StoreState.NotFound else StoreState.Found(r, rates.toUsd(r.price, r.currency))
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        StoreState.Failed
    }

    /** Store prices (USD) for the printing on screen, in PriceSource order. Cardmarket only if it is this printing. */
    fun currentPrices(): Map<PriceSource, Double?> = mapOf(
        PriceSource.TCGPLAYER to (tcg as? TcgState.Found)?.match?.marketPrice,
        PriceSource.TROLL_AND_TOAD to (trollToad as? StoreState.Found)?.usd,
        PriceSource.CARDMARKET to cardmarketUsd?.takeIf { cardmarketIsThisPrinting },
        PriceSource.TEROY to (teroy as? StoreState.Found)?.usd,
    )

    fun back() {
        when (screen) {
            Screen.Result -> screen = resultBack
            Screen.SearchResults -> screen = Screen.Scan
            Screen.CardList -> screen = listBack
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

    // ---- Card list ----

    var listItems by mutableStateOf(listStore.load())
        private set
    var listSource by mutableStateOf(listStore.source)
        private set
    var listMessage by mutableStateOf<String?>(null)
        private set
    var refreshProgress by mutableStateOf<String?>(null)
        private set
    var lastRemoved by mutableStateOf<Pair<Int, ListItem>?>(null)
        private set

    val listCount: Int get() = listItems.sumOf { it.qty }

    private fun saveList(items: List<ListItem>) {
        listItems = items
        listStore.save(items)
    }

    fun openList() {
        if (screen != Screen.CardList) listBack = screen
        listMessage = null
        lastRemoved = null
        screen = Screen.CardList
    }

    fun currentKey(): String? {
        val c = card ?: return null
        val p = current ?: return null
        return ListItem.keyOf(c.id, p.setCode, p.rarity)
    }

    fun qtyInList(): Int = currentKey()?.let { k -> listItems.firstOrNull { it.key == k }?.qty } ?: 0

    /** Adds the printing on the price screen to the list (or adds 1 more if it's already there). */
    fun addCurrentToList() {
        val c = card ?: return
        val p = current ?: return
        val key = ListItem.keyOf(c.id, p.setCode, p.rarity)
        val prices = currentPrices()
        // If TCGplayer has no market price yet, keep YGOPRODeck's estimate in the TCGplayer slot.
        val tcgPrice = prices[PriceSource.TCGPLAYER] ?: p.tcgPrice
        val ttPrice = prices[PriceSource.TROLL_AND_TOAD]
        val cmPrice = prices[PriceSource.CARDMARKET]
        val teroyPrice = prices[PriceSource.TEROY]
        val existing = listItems.firstOrNull { it.key == key }
        val today = LocalDate.now().toEpochDay()
        val items = if (existing != null) {
            listItems.map {
                if (it.key == key) it.copy(
                    qty = it.qty + 1,
                    tcgPrice = tcgPrice ?: it.tcgPrice,
                    ttPrice = ttPrice ?: it.ttPrice,
                    cmPrice = cmPrice ?: it.cmPrice,
                    teroyPrice = teroyPrice ?: it.teroyPrice,
                    updatedDay = today,
                ) else it
            }
        } else {
            listItems + ListItem(
                key = key, cardId = c.id, name = c.name, setCode = p.setCode, setName = p.setName,
                rarity = p.rarity, qty = 1, tcgPrice = tcgPrice, ttPrice = ttPrice,
                cmPrice = cmPrice, teroyPrice = teroyPrice,
                imageUrl = c.imageUrl, updatedDay = today,
            )
        }
        saveList(items)
    }

    fun changeQty(key: String, delta: Int) {
        val item = listItems.firstOrNull { it.key == key } ?: return
        val q = item.qty + delta
        if (q <= 0) {
            remove(key)
        } else {
            saveList(listItems.map { if (it.key == key) it.copy(qty = q) else it })
        }
    }

    fun remove(key: String) {
        val index = listItems.indexOfFirst { it.key == key }
        if (index < 0) return
        lastRemoved = index to listItems[index]
        saveList(listItems.filterNot { it.key == key })
    }

    fun undoRemove() {
        val (index, item) = lastRemoved ?: return
        val items = listItems.toMutableList()
        items.add(index.coerceAtMost(items.size), item)
        saveList(items)
        lastRemoved = null
    }

    fun setSource(source: PriceSource) {
        listSource = source
        listStore.source = source
    }

    fun openFromList(item: ListItem) = viewModelScope.launch {
        loading = true
        listMessage = null
        try {
            val c = withContext(Dispatchers.IO) { YgoApi.cardById(item.cardId) }
            showCard(c, item.setCode.ifBlank { null }, item.rarity, fromSearch = false)
            resultBack = Screen.CardList
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            listMessage = friendly(e)
        } finally {
            loading = false
        }
    }

    /** Gets fresh prices from all four stores for every card in the list. */
    fun refreshPrices() {
        if (refreshProgress != null || listItems.isEmpty()) return
        viewModelScope.launch {
            listMessage = null
            var failed = 0
            withContext(Dispatchers.IO) { rates.ensureFresh() }
            val keys = listItems.map { it.key }
            keys.forEachIndexed { i, key ->
                refreshProgress = "Updating ${i + 1} of ${keys.size}…"
                val item = listItems.firstOrNull { it.key == key } ?: return@forEachIndexed
                val tcgNew = try {
                    withContext(Dispatchers.IO) { TcgPlayer.find(item.setCode, item.rarity, item.name)?.marketPrice }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    failed++
                    null
                }
                val ttNew = try {
                    withContext(Dispatchers.IO) { ShopifyStore.TROLL_AND_TOAD.find(item.setCode, item.rarity) }
                        ?.let { rates.toUsd(it.price, it.currency) }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    null
                }
                val teroyNew = try {
                    withContext(Dispatchers.IO) { ShopifyStore.TEROYS_CARDS.find(item.setCode, item.rarity) }
                        ?.let { rates.toUsd(it.price, it.currency) }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    null
                }
                val cmNew = try {
                    val c = withContext(Dispatchers.IO) { YgoApi.cardById(item.cardId) }
                    val onePrinting = c.printings.map { it.setCode to it.rarity }.distinct().size == 1
                    if (onePrinting) rates.toUsd(c.cardmarketEur, "EUR") else null
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    null
                }
                saveList(listItems.map {
                    if (it.key == key) it.copy(
                        tcgPrice = tcgNew ?: it.tcgPrice,
                        ttPrice = ttNew ?: it.ttPrice,
                        teroyPrice = teroyNew ?: it.teroyPrice,
                        cmPrice = cmNew ?: it.cmPrice,
                        updatedDay = LocalDate.now().toEpochDay(),
                    ) else it
                })
                delay(150) // be gentle with the price sites
            }
            refreshProgress = null
            listMessage = if (failed == 0) "Prices updated." else "Prices updated. TCGplayer didn't answer for $failed card(s), so their old price was kept."
        }
    }

    fun exportFileName(): String = "Yugioh card list " + LocalDate.now().toString() + ".xlsx"

    fun exportTo(uri: Uri) = viewModelScope.launch {
        listMessage = null
        try {
            val rows = listItems.map {
                XlsxWriter.Row(
                    it.name, it.setCode, it.setName, it.rarity, it.qty,
                    PriceSource.entries.map { s -> it.price(s) }.toTypedArray(),
                )
            }
            val date = LocalDate.now().format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))
            val main = listSource.ordinal
            withContext(Dispatchers.IO) {
                val out = getApplication<Application>().contentResolver.openOutputStream(uri)
                    ?: throw IOException("Couldn't open the file")
                out.use { XlsxWriter.write(it, rows, main, date) }
            }
            listMessage = "Excel file saved."
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            listMessage = "Couldn't save the Excel file: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    fun clearListMessage() { listMessage = null }

    private fun friendly(e: Exception): String = when (e) {
        is IOException -> "No internet connection, or the price site didn't answer. Try again."
        is HttpException -> "The card database had a problem (error ${e.code}). Try again in a minute."
        else -> "Something went wrong: ${e.message ?: e.javaClass.simpleName}"
    }
}
