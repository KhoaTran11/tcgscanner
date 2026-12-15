package au.cardprice.scanner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CenterFocusWeak
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import au.cardprice.scanner.AppViewModel
import au.cardprice.scanner.Range
import au.cardprice.scanner.TcgState
import au.cardprice.scanner.StoreState
import au.cardprice.scanner.data.PriceSource
import au.cardprice.scanner.data.Printing
import coil.compose.AsyncImage
import java.time.LocalDate

@Composable
fun ResultScreen(vm: AppViewModel) {
    val card = vm.card ?: return
    val p = vm.current ?: return
    val uri = LocalUriHandler.current

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BorderIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back") { vm.back() }
            Text(
                "CARD PRICE", color = C.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                letterSpacing = 1.6.sp, modifier = Modifier.weight(1f),
            )
            ListButton(vm)
            IconButton(
                onClick = { vm.scanAnother() },
                modifier = Modifier.size(44.dp).background(C.Accent, Sq),
            ) { Icon(Icons.Filled.CenterFocusWeak, contentDescription = "Scan another card", tint = C.OnAccent) }
        }

        // Card info
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                Modifier.size(width = 80.dp, height = 116.dp).clip(Sq6).background(C.Surface)
                    .border(1.dp, C.Border, Sq6),
                contentAlignment = Alignment.Center,
            ) {
                if (card.imageUrl != null) {
                    AsyncImage(
                        model = card.imageUrl, contentDescription = card.name,
                        contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text("No image", color = C.Muted, fontSize = 11.sp, textAlign = TextAlign.Center)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(card.name, color = C.Text, fontSize = 19.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp)
                if (p.setCode.isNotBlank()) {
                    Text(p.setCode, color = C.Accent, fontSize = 13.sp, fontFamily = Mono, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    listOfNotNull(p.setName, p.rarity, p.edition).joinToString(" · "),
                    color = C.Muted, fontSize = 13.sp,
                )
            }
        }

        // Printing picker
        if (vm.printings.size > 1) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("PRINTING")
                val listState = rememberLazyListState()
                LaunchedEffect(card.id) { listState.scrollToItem(vm.selected) }
                LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(vm.printings) { i, item ->
                        Pill(pillLabel(item, vm.printings), i == vm.selected) { vm.selectPrinting(i) }
                    }
                }
            }
        }

        // Prices
        Panel {
            Text("TCGplayer market price", color = C.Muted, fontSize = 13.sp)
            val tcg = vm.tcg
            val market = (tcg as? TcgState.Found)?.match?.marketPrice
            val others = vm.currentPrices().filterKeys { it != PriceSource.TCGPLAYER }
            val lowestOther = others.mapNotNull { (k, v) -> v?.let { k to it } }.minByOrNull { it.second }
            when {
                tcg is TcgState.Loading -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.height(44.dp),
                ) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = C.Accent, strokeWidth = 2.dp)
                    Text("Checking TCGplayer…", color = C.Muted, fontSize = 15.sp)
                }
                market != null -> BigPrice(money(market))
                lowestOther != null -> {
                    BigPrice(money(lowestOther.second))
                    Text(
                        "Lowest other store: ${lowestOther.first.label}. TCGplayer " +
                            (if (tcg is TcgState.Failed) "didn't answer." else "has no market price for this printing."),
                        color = C.Down, fontSize = 12.sp,
                    )
                }
                p.tcgPrice != null -> {
                    BigPrice(money(p.tcgPrice))
                    Text(
                        "Estimate from YGOPRODeck: no store has a price for this printing right now.",
                        color = C.Down, fontSize = 12.sp,
                    )
                }
                else -> Text(
                    if (tcg is TcgState.Failed) "TCGplayer didn't answer" else "No price yet",
                    color = C.Text, fontSize = 24.sp, fontFamily = Mono, fontWeight = FontWeight.Bold,
                )
            }
            (tcg as? TcgState.Found)?.match?.lowestPrice?.let {
                Text("Lowest TCGplayer listing ${money(it)}", color = C.Muted, fontSize = 13.sp, fontFamily = Mono)
            }
            HorizontalDivider(color = C.Border)
            StoreRow("Troll and Toad", vm.trollToad, null) { uri.openUri(it) }
            StoreRow("Teroy's Cards", vm.teroy, "A$") { uri.openUri(it) }
            // Cardmarket
            val eur = card.cardmarketEur
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Cardmarket", color = C.Muted, fontSize = 14.sp)
                    if (eur != null && !vm.cardmarketIsThisPrinting) {
                        Text("cheapest printing of this card, not used in totals", color = C.Muted, fontSize = 11.sp)
                    }
                }
                when {
                    eur == null -> Text("Not listed", color = C.Muted, fontSize = 14.sp)
                    else -> Text(
                        (vm.cardmarketUsd?.let { money(it) + "  " } ?: "") + "€" + String.format("%.2f", eur),
                        color = if (vm.cardmarketIsThisPrinting) C.Text else C.Muted,
                        fontSize = 14.sp, fontFamily = Mono, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Prices in USD", color = C.Muted, fontSize = 12.sp)
                ((vm.tcg as? TcgState.Found)?.match?.url ?: p.tcgUrl)?.let { url ->
                    Text(
                        "View on TCGplayer", color = C.Accent, fontSize = 12.sp,
                        modifier = Modifier.clickable { uri.openUri(url) },
                    )
                }
            }
        }

        // Add to list
        val inList = vm.qtyInList()
        Button(
            onClick = { vm.addCurrentToList() },
            shape = Sq,
            colors = ButtonDefaults.buttonColors(containerColor = C.Accent, contentColor = C.OnAccent),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (inList == 0) "Add to list" else "Add another ($inList in list)", fontWeight = FontWeight.Bold)
        }
        if (inList > 0) {
            Text(
                "View card list →", color = C.Accent, fontSize = 13.sp,
                modifier = Modifier.clickable { vm.openList() }.padding(vertical = 4.dp),
            )
        }

        // History chart
        val today = LocalDate.now().toEpochDay()
        val points = vm.history.filter { it.epochDay >= today - vm.range.days }
        Panel {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Price history", color = C.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                if (points.size >= 2) {
                    val change = (points.last().price - points.first().price) / points.first().price * 100
                    Text(
                        (if (change >= 0) "+" else "") + String.format("%.1f", change) + "% · " + vm.range.label,
                        color = if (change >= 0) C.Accent else C.Down,
                        fontSize = 14.sp, fontFamily = Mono, fontWeight = FontWeight.Bold,
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().background(C.Bg, Sq).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Range.entries.forEach { r ->
                    val on = r == vm.range
                    Box(
                        Modifier.weight(1f).height(32.dp).clip(Sq)
                            .background(if (on) C.Border else C.Bg)
                            .clickable { vm.range = r },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            r.label, color = if (on) C.Accent else C.Muted,
                            fontSize = 13.sp, fontFamily = Mono, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                when {
                    vm.historyLoading -> CircularProgressIndicator(Modifier.size(20.dp), color = C.Accent, strokeWidth = 2.dp)
                    points.size >= 2 -> PriceChart(points, Modifier.fillMaxSize())
                    else -> Text(
                        "Not enough history yet. The app saves this card's price each day you check it.",
                        color = C.Muted, fontSize = 13.sp, textAlign = TextAlign.Center,
                    )
                }
            }
            if (points.size >= 2) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Low ${money(points.minOf { it.price })}", color = C.Muted, fontSize = 12.sp, fontFamily = Mono)
                    Text("High ${money(points.maxOf { it.price })}", color = C.Muted, fontSize = 12.sp, fontFamily = Mono)
                }
            }
            if (!vm.historyLoading) Text(vm.historySource, color = C.Muted, fontSize = 11.sp)
        }
    }
}

private fun pillLabel(p: Printing, all: List<Printing>): String {
    val oneCode = all.all { it.setCode == all.first().setCode }
    val base = if (oneCode) p.rarity else "${p.setCode} · ${p.rarity}"
    val dupes = all.count { it.setCode == p.setCode && it.rarity == p.rarity } > 1
    return if (dupes && p.edition != null) "$base · ${p.edition}" else base
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, color = C.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
}

@Composable
private fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(36.dp).clip(Sq)
            .background(if (selected) C.Accent else C.Bg)
            .border(1.dp, if (selected) C.Accent else C.Border, Sq)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (selected) C.OnAccent else C.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(Sq).background(C.Surface).border(1.dp, C.Border, Sq).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
fun BorderIconButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(44.dp).border(1.dp, C.Border, Sq)) {
        Icon(icon, contentDescription = label, tint = C.Text)
    }
}

/** Header button that opens the card list, with a count of cards in it. */
@Composable
fun ListButton(vm: AppViewModel) {
    val count = vm.listCount
    Box(
        Modifier.height(44.dp).widthIn(min = 44.dp).clip(Sq).border(1.dp, C.Border, Sq)
            .clickable { vm.openList() }.padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(
                Icons.AutoMirrored.Filled.ListAlt, contentDescription = "Card list, $count cards",
                tint = C.Text, modifier = Modifier.size(20.dp),
            )
            if (count > 0) Text("$count", color = C.Accent, fontSize = 14.sp, fontFamily = Mono, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun BigPrice(text: String) {
    Text(text, color = C.Text, fontSize = 38.sp, fontFamily = Mono, fontWeight = FontWeight.Bold)
}

/** One store's price. Tap it to open the product on that store's site. */
@Composable
private fun StoreRow(name: String, state: StoreState, localSymbol: String?, open: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = C.Muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
        when (state) {
            StoreState.Loading -> CircularProgressIndicator(Modifier.size(14.dp), color = C.Muted, strokeWidth = 2.dp)
            is StoreState.Found -> {
                val local = String.format("%.2f", state.store.price)
                val text = when {
                    localSymbol == null -> money(state.usd ?: state.store.price)
                    state.usd != null -> money(state.usd) + "  " + localSymbol + local
                    else -> localSymbol + local
                }
                Text(
                    text + if (state.store.inStock) "" else " (sold out)",
                    color = if (state.store.inStock) C.Text else C.Muted,
                    fontSize = 14.sp, fontFamily = Mono, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { open(state.store.url) },
                )
            }
            StoreState.NotFound -> Text("Not listed", color = C.Muted, fontSize = 14.sp)
            StoreState.Failed -> Text("Couldn't check", color = C.Muted, fontSize = 14.sp)
        }
    }
}
