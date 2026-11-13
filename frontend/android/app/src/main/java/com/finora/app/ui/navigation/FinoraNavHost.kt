package com.finora.app.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.finora.app.data.session.SessionStore
import com.finora.app.ui.account.AccountScreen
import com.finora.app.ui.account.KycScreen
import com.finora.app.ui.auth.AuthScreen
import com.finora.app.ui.auth.WelcomeScreen
import com.finora.app.ui.bills.AddBillScreen
import com.finora.app.ui.bills.BillsScreen
import com.finora.app.ui.components.BottomItem
import com.finora.app.ui.components.FinoraBackground
import com.finora.app.ui.components.FloatingBottomBar
import com.finora.app.ui.filing.FilingScreen
import com.finora.app.ui.form16.Form16Screen
import com.finora.app.ui.home.HomeScreen
import com.finora.app.ui.ideas.IdeasScreen
import com.finora.app.ui.insights.InsightsScreen
import com.finora.app.ui.profile.AllowancesScreen
import com.finora.app.ui.profile.IncomeScreen
import com.finora.app.ui.theme.Finora
import kotlinx.coroutines.launch

object Routes {
    const val WELCOME = "welcome"
    const val SIGN_IN = "auth/signin"
    const val SIGN_UP = "auth/signup"
    const val HOME = "home"
    const val INSIGHTS = "insights"
    const val BILLS = "bills"
    const val FORM16 = "form16"
    const val ADD_BILL = "bills/add"
    const val INCOME = "income"
    const val IDEAS = "ideas"
    const val KYC = "kyc"
    const val FILING = "filing"
    const val ALLOWANCES = "allowances"
}

private val tabs = listOf(
    BottomItem(Routes.HOME, Icons.Outlined.Home, "Home"),
    BottomItem(Routes.INSIGHTS, Icons.Outlined.BarChart, "Insights"),
    BottomItem(Routes.BILLS, Icons.AutoMirrored.Outlined.ReceiptLong, "Bills"),
)

@Composable
fun FinoraNavHost(session: SessionStore) {
    val nav = rememberNavController()
    val token by session.token.collectAsStateWithLifecycle()
    val signedIn = token != null
    val start = remember { if (signedIn) Routes.HOME else Routes.WELCOME }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val closeDrawerThen = { action: () -> Unit ->
        scope.launch { drawer.close() }
        action()
    }

    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }

    LaunchedEffect(signedIn) {
        if (!signedIn) drawer.snapTo(DrawerValue.Closed)
        val now = nav.currentDestination?.route ?: start
        val onAuthScreen = now == Routes.WELCOME || now.startsWith("auth/")
        if (signedIn && onAuthScreen) {
            nav.navigate(Routes.HOME) { popUpTo(0) { inclusive = true } }
        } else if (!signedIn && !onAuthScreen) {
            nav.navigate(Routes.WELCOME) { popUpTo(0) { inclusive = true } }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = drawer.isOpen,
        scrimColor = Color.Black.copy(alpha = 0.55f),
        drawerContent = {
            if (signedIn) {
                ModalDrawerSheet(
                    modifier = Modifier.fillMaxWidth(0.88f),
                    drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
                    drawerContainerColor = Finora.Background,
                    windowInsets = WindowInsets(0),
                ) {
                    FinoraBackground {
                        AccountScreen(
                            onClose = { scope.launch { drawer.close() } },
                            onKyc = { closeDrawerThen { nav.navigate(Routes.KYC) } },
                            onIncome = { closeDrawerThen { nav.navigate(Routes.INCOME) } },
                            onForm16 = { closeDrawerThen { nav.navigate(Routes.FORM16) } },
                        )
                    }
                }
            }
        },
    ) {
        FinoraBackground {
            NavHost(
                navController = nav,
                startDestination = start,
                enterTransition = { fadeIn() },
                exitTransition = { fadeOut() },
            ) {
                composable(Routes.WELCOME) {
                    WelcomeScreen(
                        onCreate = { nav.navigate(Routes.SIGN_UP) },
                        onSignIn = { nav.navigate(Routes.SIGN_IN) },
                    )
                }
                composable(Routes.SIGN_IN) {
                    AuthScreen(signUp = false, onBack = nav::popBackStack, onSwitch = {
                        nav.navigate(Routes.SIGN_UP) { popUpTo(Routes.WELCOME) }
                    })
                }
                composable(Routes.SIGN_UP) {
                    AuthScreen(signUp = true, onBack = nav::popBackStack, onSwitch = {
                        nav.navigate(Routes.SIGN_IN) { popUpTo(Routes.WELCOME) }
                    })
                }
                composable(Routes.HOME) {
                    HomeScreen(
                        onForm16 = { nav.navigate(Routes.FORM16) },
                        onAddBill = { nav.navigate(Routes.ADD_BILL) },
                        onIncome = { nav.navigate(Routes.INCOME) },
                        onIdeas = { nav.navigate(Routes.IDEAS) },
                        onAllBills = { nav.switchTab(Routes.BILLS) },
                        onAccount = { scope.launch { drawer.open() } },
                    )
                }
                composable(Routes.INSIGHTS) {
                    InsightsScreen(
                        onIdeas = { nav.navigate(Routes.IDEAS) },
                        onForm16 = { nav.navigate(Routes.FORM16) },
                        onFiling = { nav.navigate(Routes.FILING) },
                        onAllowances = { nav.navigate(Routes.ALLOWANCES) },
                    )
                }
                composable(Routes.FILING) { FilingScreen(onBack = nav::popBackStack) }
                composable(Routes.BILLS) {
                    BillsScreen(onAdd = { nav.navigate(Routes.ADD_BILL) })
                }
                composable(Routes.FORM16) { Form16Screen(onBack = nav::popBackStack) }
                composable(Routes.ADD_BILL) { AddBillScreen(onBack = nav::popBackStack) }
                composable(Routes.INCOME) { IncomeScreen(onBack = nav::popBackStack, onAllowances = { nav.navigate(Routes.ALLOWANCES) }) }
                composable(Routes.ALLOWANCES) { AllowancesScreen(onBack = nav::popBackStack) }
                composable(Routes.IDEAS) { IdeasScreen(onBack = nav::popBackStack, onAddBill = { nav.navigate(Routes.ADD_BILL) }) }
                composable(Routes.KYC) { KycScreen(onBack = nav::popBackStack) }
            }

            if (tabs.any { it.route == route }) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    FloatingBottomBar(tabs, route, onSelect = { nav.switchTab(it.route) })
                }
            }
        }
    }
}

private fun NavHostController.switchTab(route: String) {
    navigate(route) {
        popUpTo(Routes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
