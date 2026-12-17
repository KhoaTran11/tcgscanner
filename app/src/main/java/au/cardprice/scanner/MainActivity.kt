package au.cardprice.scanner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import au.cardprice.scanner.ui.AppTheme
import au.cardprice.scanner.ui.C
import au.cardprice.scanner.ui.ListScreen
import au.cardprice.scanner.ui.ResultScreen
import au.cardprice.scanner.ui.ScanScreen
import au.cardprice.scanner.ui.SearchResultsScreen
import au.cardprice.scanner.update.UpdatePrompt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AppTheme { App() } }
    }
}

@Composable
fun App(vm: AppViewModel = viewModel()) {
    BackHandler(enabled = vm.screen != Screen.Scan) { vm.back() }
    Surface(Modifier.fillMaxSize(), color = C.Bg) {
        Box(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
            when (vm.screen) {
                Screen.Scan -> ScanScreen(vm)
                Screen.Result -> ResultScreen(vm)
                Screen.SearchResults -> SearchResultsScreen(vm)
                Screen.CardList -> ListScreen(vm)
            }
            UpdatePrompt()
        }
    }
}
