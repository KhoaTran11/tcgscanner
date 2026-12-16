package au.cardprice.scanner.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import au.cardprice.scanner.AppViewModel
import au.cardprice.scanner.data.ListItem
import au.cardprice.scanner.data.PriceSource
import coil.compose.AsyncImage

private const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

@Composable
fun ListScreen(vm: AppViewModel) {
    val source = vm.listSource
    val cards = vm.listItems
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(XLSX_MIME)) { uri ->
        if (uri != null) vm.exportTo(uri)
    }
    val total = cards.sumOf { it.lineTotal(source) ?: 0.0 }
    val missing = cards.count { it.effective(source) == null }
    val fallbacks = cards.count { it.price(source) == null && it.effective(source) != null }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BorderIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back") { vm.back() }
                Text(
                    "CARD LIST", color = C.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp, modifier = Modifier.weight(1f),
                )
                if (vm.refreshProgress != null || vm.loading) {
                    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = C.Accent, strokeWidth = 2.dp)
                    }
                } else if (cards.isNotEmpty()) {
                    BorderIconButton(Icons.Filled.Refresh, "Update all prices") { vm.refreshPrices() }
                }
            }
        }

        // Total + source switch
        item {
            Column(
                Modifier.fillMaxWidth().clip(Sq).background(C.Surface).border(1.dp, C.Border, Sq).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "Total value · ${vm.listCount} card" + (if (vm.listCount == 1) "" else "s"),
                    color = C.Muted, fontSize = 13.sp,
                )
                Text(money(total), color = C.Text, fontSize = 38.sp, fontFamily = Mono, fontWeight = FontWeight.Bold)
                SourceSwitch(source) { vm.setSource(it) }
                Text(
                    "If ${source.label} has no price for a card, the lowest price from the other stores is used.",
                    color = C.Muted, fontSize = 12.sp,
                )
                if (fallbacks > 0) {
                    Text(
                        "$fallbacks card" + (if (fallbacks == 1) " uses" else "s use") + " another store's price.",
                        color = C.Down, fontSize = 12.sp,
                    )
                }
                if (missing > 0) {
                    Text(
                        "$missing card" + (if (missing == 1) " has" else "s have") +
                            " no price at any store and ${if (missing == 1) "isn't" else "aren't"} counted.",
                        color = C.Down, fontSize = 12.sp,
                    )
                }
                vm.refreshProgress?.let { Text(it, color = C.Muted, fontSize = 12.sp, fontFamily = Mono) }
                Button(
                    onClick = { saver.launch(vm.exportFileName()) },
                    enabled = cards.isNotEmpty(),
                    shape = Sq,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = C.Accent, contentColor = C.OnAccent,
                        disabledContainerColor = C.Border, disabledContentColor = C.Muted,
                    ),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Export to Excel", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Messages
        val removed = vm.lastRemoved
        if (removed != null) {
            item {
                Row(
                    Modifier.fillMaxWidth().clip(Sq).background(C.Surface).padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Removed ${removed.second.name}", color = C.Text, fontSize = 14.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { vm.undoRemove() }) { Text("UNDO", color = C.Accent, fontWeight = FontWeight.Bold) }
                }
            }
        }
        vm.listMessage?.let { msg ->
            item {
                Text(msg, color = C.Muted, fontSize = 13.sp, modifier = Modifier.clickable { vm.clearListMessage() })
            }
        }

        if (cards.isEmpty()) {
            item {
                Text(
                    "No cards yet.\nScan or search a card, then tap \"Add to list\" on its price screen.",
                    color = C.Muted, fontSize = 15.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                )
            }
        }

        items(cards, key = { it.key }) { item ->
            ListRow(
                item, source,
                onOpen = { vm.openFromList(item) },
                onMinus = { vm.changeQty(item.key, -1) },
                onPlus = { vm.changeQty(item.key, +1) },
                onDelete = { vm.remove(item.key) },
            )
        }

        // Support box, always last
        item(key = "support") { SupportBox() }
    }
}

@Composable
private fun SourceSwitch(selected: PriceSource, onSelect: (PriceSource) -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(C.Bg, Sq).padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PriceSource.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                pair.forEach { s ->
                    val on = s == selected
                    Box(
                        Modifier.weight(1f).height(40.dp).clip(Sq)
                            .background(if (on) C.Accent else C.Bg)
                            .clickable { onSelect(s) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            s.label, color = if (on) C.OnAccent else C.Muted,
                            fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ListRow(
    item: ListItem,
    source: PriceSource,
    onOpen: () -> Unit,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().clip(Sq).background(C.Surface).border(1.dp, C.Border, Sq),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(width = 44.dp, height = 64.dp).clip(RoundedSmall).background(C.Bg),
                contentAlignment = Alignment.Center,
            ) {
                if (item.imageUrl != null) {
                    AsyncImage(
                        model = item.imageUrl, contentDescription = null,
                        contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    item.name, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOf(item.setCode, item.rarity).filter { it.isNotBlank() }.joinToString(" · "),
                    color = C.Accent, fontSize = 12.sp, fontFamily = Mono,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    PriceSource.entries.joinToString("  ") { s -> "${s.short} ${item.price(s)?.let { money(it) } ?: "—"}" },
                    color = C.Muted, fontSize = 11.sp, fontFamily = Mono,
                )
            }
        }
        HorizontalDivider(color = C.Border)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onMinus) {
                Icon(Icons.Filled.Remove, contentDescription = "One less ${item.name}", tint = C.Text)
            }
            Text(
                "${item.qty}", color = C.Text, fontSize = 16.sp, fontFamily = Mono, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 24.dp),
            )
            IconButton(onClick = onPlus) {
                Icon(Icons.Filled.Add, contentDescription = "One more ${item.name}", tint = C.Text)
            }
            val eff = item.effective(source)
            Column(Modifier.weight(1f).padding(end = 4.dp), horizontalAlignment = Alignment.End) {
                Text(
                    item.lineTotal(source)?.let { money(it) } ?: "No price",
                    color = if (eff != null) C.Text else C.Muted,
                    fontSize = 16.sp, fontFamily = Mono, fontWeight = FontWeight.Bold,
                )
                if (eff != null && eff.second != source) {
                    Text("via ${eff.second.label}", color = C.Down, fontSize = 11.sp)
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete ${item.name}", tint = C.Down)
            }
        }
    }
}
