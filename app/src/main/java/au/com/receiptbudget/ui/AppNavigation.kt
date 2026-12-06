package au.com.receiptbudget.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import au.com.receiptbudget.ReceiptViewModel

private val fadeSpec = tween<Float>(durationMillis = 240, easing = FastOutSlowInEasing)
private val slideSpec = tween<IntOffset>(durationMillis = 240, easing = FastOutSlowInEasing)

/** 轻微位移（约 4%）+ 渐显渐隐，过渡自然不突兀。 */
private val navEnter: EnterTransition =
    slideInHorizontally(animationSpec = slideSpec) { it / 24 } +
        fadeIn(animationSpec = fadeSpec)
private val navExit: ExitTransition =
    slideOutHorizontally(animationSpec = slideSpec) { -it / 24 } +
        fadeOut(animationSpec = fadeSpec)
private val navPopEnter: EnterTransition =
    slideInHorizontally(animationSpec = slideSpec) { -it / 24 } +
        fadeIn(animationSpec = fadeSpec)
private val navPopExit: ExitTransition =
    slideOutHorizontally(animationSpec = slideSpec) { it / 24 } +
        fadeOut(animationSpec = fadeSpec)

@Composable
fun AppNavigation(vm: ReceiptViewModel) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = "splash",
        enterTransition = { navEnter },
        exitTransition = { navExit },
        popEnterTransition = { navPopEnter },
        popExitTransition = { navPopExit }
    ) {
        composable("splash") {
            SplashScreen(onTimeout = {
                navController.navigate("home") {
                    popUpTo("splash") { inclusive = true }
                }
            })
        }
        composable("home") { HomeScreen(vm, navController) }
        composable("month") { MonthDetailScreen(vm, navController) }
        composable("day/{millis}") { backStackEntry ->
            val millis = backStackEntry.arguments?.getString("millis")?.toLongOrNull() ?: 0L
            DayDetailScreen(vm, navController, millis)
        }
        composable("capture") { CaptureScreen(vm, navController) }
        composable("review/{id}") { backStackEntry ->
            val id = backStackEntry.arguments?.getString("id")?.toLongOrNull() ?: 0L
            ReviewScreen(vm, navController, id)
        }
        composable("ledger") { LedgerScreen(vm, navController) }
        composable("stats") { StatisticsScreen(vm, navController) }
        composable("settings") { SettingsScreen(vm, navController) }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MainScaffold(
    navController: NavController,
    title: String,
    content: @Composable (PaddingValues) -> Unit
) {
    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = { TopAppBar(title = { Text(title) }) },
        bottomBar = { AppBottomBar(navController) },
        content = content
    )
}

@Composable
private fun AppBottomBar(navController: NavController) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val current = backStackEntry?.destination?.route

    NavigationBar {
        NavigationBarItem(
            selected = current == "home",
            onClick = { navController.navigate("home") },
            icon = { Icon(Icons.Default.Home, contentDescription = null) },
            label = { Text("首页") }
        )
        NavigationBarItem(
            selected = current == "ledger",
            onClick = { navController.navigate("ledger") },
            icon = { Icon(Icons.Default.List, contentDescription = null) },
            label = { Text("账目") }
        )
        NavigationBarItem(
            selected = current == "stats",
            onClick = { navController.navigate("stats") },
            icon = { Icon(Icons.Default.ShowChart, contentDescription = null) },
            label = { Text("统计") }
        )
        NavigationBarItem(
            selected = current == "settings",
            onClick = { navController.navigate("settings") },
            icon = { Icon(Icons.Default.Settings, contentDescription = null) },
            label = { Text("设置") }
        )
    }
}
