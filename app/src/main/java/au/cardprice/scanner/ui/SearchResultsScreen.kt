package au.cardprice.scanner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import au.cardprice.scanner.AppViewModel

@Composable
fun SearchResultsScreen(vm: AppViewModel) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BorderIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back") { vm.back() }
            Text(
                "${vm.searchResults.size} CARDS", color = C.Text, fontSize = 20.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp, modifier = Modifier.weight(1f),
            )
            if (vm.loading) CircularProgressIndicator(Modifier.size(18.dp), color = C.Accent, strokeWidth = 2.dp)
        }
        vm.error?.let { Text(it, color = C.Down, fontSize = 13.sp) }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(vm.searchResults, key = { it.id }) { hit ->
                Text(
                    hit.name, color = C.Text, fontSize = 15.sp,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .background(C.Surface, Sq).border(1.dp, C.Border, Sq)
                        .clickable(enabled = !vm.loading) { vm.openCard(hit.id) }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                )
            }
        }
    }
}
