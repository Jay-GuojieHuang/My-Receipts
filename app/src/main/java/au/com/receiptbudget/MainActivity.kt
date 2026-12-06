package au.com.receiptbudget

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import au.com.receiptbudget.ui.AppNavigation
import au.com.receiptbudget.ui.theme.ReceiptBudgetTheme

class MainActivity : ComponentActivity() {

    private val viewModel: ReceiptViewModel by viewModels {
        ReceiptViewModel.factory(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val themeMode by viewModel.themeMode.collectAsState()
            ReceiptBudgetTheme(themeMode = themeMode) {
                AppNavigation(viewModel)
            }
        }
    }
}
