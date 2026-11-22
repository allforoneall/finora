package com.finora.app.ui.navigation

import android.net.Uri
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
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.navArgument
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.finora.app.data.session.SessionStore
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import com.finora.app.ui.account.AccountScreen
import com.finora.app.ui.advisor.AdvisorScreen
import com.finora.app.ui.advisor.AskScreen
import com.finora.app.ui.advisor.InvestScreen
import com.finora.app.ui.advisor.NeedMoneyScreen
import com.finora.app.ui.advisor.PortfolioScreen
import com.finora.app.ui.advisor.WithdrawScreen
import com.finora.app.ui.account.ChangePasswordScreen
import com.finora.app.ui.auth.ForgotPasswordScreen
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
import com.finora.app.ui.tour.AdvisorTour
import com.finora.app.ui.tour.HomeTour
import com.finora.app.ui.tour.LocalTour
import com.finora.app.ui.tour.TourController
import com.finora.app.ui.tour.TourOverlay
import com.finora.app.ui.tour.TourTarget
import com.finora.app.ui.tour.tourTarget
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object Routes {
    const val WELCOME = "welcome"
    const val SIGN_IN = "auth/signin"
    const val SIGN_UP = "auth/signup"
    const val FORGOT_PASSWORD = "auth/forgot"
    const val CHANGE_PASSWORD = "account/password"
    const val HOME = "home"
    const val INSIGHTS = "insights"
    const val BILLS = "bills"
    const val FORM16 = "form16"
    const val ADD_BILL = "bills/add"
    /** The year is the one the bill is saved under; the edit screen can move it to another. */
    const val EDIT_BILL = "bills/edit/{year}/{id}"
    const val INCOME = "income"
    const val IDEAS = "ideas"
    const val KYC = "kyc"
    const val FILING = "filing"
    const val ALLOWANCES = "allowances"
    const val ADVISOR = "advisor"
    const val PORTFOLIO = "advisor/portfolio"
    const val NEED_MONEY = "advisor/need-money"
    const val WITHDRAW = "advisor/withdraw"
    const val INVEST = "advisor/invest"
    const val ASK = "advisor/ask?q={q}"

    fun ask(question: String) = "advisor/ask?q=" + Uri.encode(question)
}

private val tabs = listOf(
    BottomItem(Routes.HOME, Icons.Outlined.Home, "Home"),
    BottomItem(Routes.INSIGHTS, Icons.Outlined.BarChart, "Insights"),
    BottomItem(Routes.BILLS, Icons.AutoMirrored.Outlined.ReceiptLong, "Bills"),
    BottomItem(Routes.ADVISOR, Icons.Outlined.Psychology, "AI Advisor"),
)

@Composable
fun FinoraNavHost(session: SessionStore) {
    val tour = remember { TourController(HomeTour) }
    CompositionLocalProvider(LocalTour provides tour) { AppShell(session, tour) }
}

@Composable
private fun AppShell(session: SessionStore, tour: TourController) {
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
        drawer.snapTo(DrawerValue.Closed)
        val now = nav.currentDestination?.route ?: start
        val onAuthScreen = now == Routes.WELCOME || now.startsWith("auth/")
        if (signedIn && onAuthScreen) {
            nav.navigate(Routes.HOME) { popUpTo(0) { inclusive = true } }
        } else if (!signedIn && !onAuthScreen) {
            nav.navigate(Routes.WELCOME) { popUpTo(0) { inclusive = true } }
            // A revoked session goes straight to sign-in, which explains why.
            if (session.notice.value != null) nav.navigate(Routes.SIGN_IN)
        }
    }

    val tourSeen by session.tourSeen.collectAsStateWithLifecycle()
    LaunchedEffect(signedIn, route, tourSeen) {
        if (route != Routes.HOME) tour.stop()
        else if (signedIn && !tourSeen && !tour.active) {
            // Lets Home load first, so the welcome card doesn't appear over a blank screen.
            delay(700)
            tour.start()
        }
    }

    val advisorTour = remember { TourController(AdvisorTour) }
    val advisorTourSeen by session.advisorTourSeen.collectAsStateWithLifecycle()
    LaunchedEffect(signedIn, route, advisorTourSeen) {
        if (route != Routes.ADVISOR) advisorTour.stop()
        else if (signedIn && !advisorTourSeen && !advisorTour.active && !tour.active) {
            delay(700)
            advisorTour.start()
        }
    }

    val hazeState = remember { HazeState() }
    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = drawer.isOpen,
        scrimColor = Color.Black.copy(alpha = 0.55f),
        drawerContent = {
            // The sheet is always laid out: a drawer that starts empty measures zero wide, takes that as its closed
            // position, and then shows fully open once the account content appears after sign-in.
            ModalDrawerSheet(
                modifier = Modifier.fillMaxWidth(0.88f),
                drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
                drawerContainerColor = Finora.Background,
                windowInsets = WindowInsets(0),
            ) {
                if (signedIn) FinoraBackground {
                    AccountScreen(
                        onClose = { scope.launch { drawer.close() } },
                        onKyc = { closeDrawerThen { nav.navigate(Routes.KYC) } },
                        onIncome = { closeDrawerThen { nav.navigate(Routes.INCOME) } },
                        onForm16 = { closeDrawerThen { nav.navigate(Routes.FORM16) } },
                        onChangePassword = { closeDrawerThen { nav.navigate(Routes.CHANGE_PASSWORD) } },
                        onTour = {
                            scope.launch {
                                drawer.close()
                                if (route != Routes.HOME) nav.switchTab(Routes.HOME)
                                tour.start()
                            }
                        },
                    )
                }
            }
        },
    ) {
        // The bar blurs whatever is behind it, so it sits outside the blurred source.
        Box(Modifier.fillMaxSize()) {
            FinoraBackground(Modifier.haze(hazeState)) {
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
                        AuthScreen(
                            signUp = false,
                            onBack = nav::popBackStack,
                            onSwitch = { nav.navigate(Routes.SIGN_UP) { popUpTo(Routes.WELCOME) } },
                            onForgot = { nav.navigate(Routes.FORGOT_PASSWORD) },
                        )
                    }
                    composable(Routes.FORGOT_PASSWORD) {
                        ForgotPasswordScreen(
                            onBack = nav::popBackStack,
                            onDone = { nav.popBackStack(Routes.SIGN_IN, inclusive = false) },
                        )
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
                        BillsScreen(
                        onAdd = { nav.navigate(Routes.ADD_BILL) },
                        onEdit = { bill -> nav.navigate("bills/edit/${bill.year}/${bill.id}") },
                    )
                    }
                    composable(Routes.FORM16) {
                        Form16Screen(
                            onBack = nav::popBackStack,
                            onIncome = { nav.navigate(Routes.INCOME) { popUpTo(Routes.FORM16) { inclusive = true } } },
                        )
                    }
                    composable(Routes.ADD_BILL) { AddBillScreen(onBack = nav::popBackStack) }
                    composable(Routes.EDIT_BILL) { AddBillScreen(onBack = nav::popBackStack) }
                    composable(Routes.INCOME) { IncomeScreen(onBack = nav::popBackStack, onAllowances = { nav.navigate(Routes.ALLOWANCES) }) }
                    composable(Routes.ALLOWANCES) { AllowancesScreen(onBack = nav::popBackStack) }
                    composable(Routes.IDEAS) { IdeasScreen(onBack = nav::popBackStack, onAddBill = { nav.navigate(Routes.ADD_BILL) }) }
                    composable(Routes.KYC) { KycScreen(onBack = nav::popBackStack) }
                    composable(Routes.CHANGE_PASSWORD) { ChangePasswordScreen(onBack = nav::popBackStack) }
                    composable(Routes.ADVISOR) {
                        CompositionLocalProvider(LocalTour provides advisorTour) {
                            AdvisorScreen(
                                onPortfolio = { nav.navigate(Routes.PORTFOLIO) },
                                onNeedMoney = { nav.navigate(Routes.NEED_MONEY) },
                                onWithdraw = { nav.navigate(Routes.WITHDRAW) },
                                onInvest = { nav.navigate(Routes.INVEST) },
                                onAsk = { nav.navigate(Routes.ask(it)) },
                                onGuide = advisorTour::start,
                            )
                        }
                    }
                    composable(Routes.PORTFOLIO) { PortfolioScreen(onBack = nav::popBackStack) }
                    composable(Routes.NEED_MONEY) { NeedMoneyScreen(onBack = nav::popBackStack, onPortfolio = { nav.navigate(Routes.PORTFOLIO) }) }
                    composable(Routes.WITHDRAW) { WithdrawScreen(onBack = nav::popBackStack, onPortfolio = { nav.navigate(Routes.PORTFOLIO) }) }
                    composable(Routes.INVEST) { InvestScreen(onBack = nav::popBackStack, onPortfolio = { nav.navigate(Routes.PORTFOLIO) }) }
                    composable(
                        Routes.ASK,
                        arguments = listOf(navArgument("q") { type = NavType.StringType; nullable = true; defaultValue = null }),
                    ) { entry ->
                        AskScreen(
                            initial = entry.arguments?.getString("q"),
                            onBack = nav::popBackStack,
                            onPortfolio = { nav.navigate(Routes.PORTFOLIO) },
                            onNeedMoney = { nav.navigate(Routes.NEED_MONEY) },
                            onWithdraw = { nav.navigate(Routes.WITHDRAW) },
                            onInvest = { nav.navigate(Routes.INVEST) },
                        )
                    }
                }
            }

            if (tabs.any { it.route == route }) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    FloatingBottomBar(
                        tabs, route,
                        onSelect = { nav.switchTab(it.route) },
                        hazeState = hazeState,
                        modifier = Modifier.tourTarget(TourTarget.Tabs),
                    )
                }
            }

            TourOverlay(tour, onEnd = { scope.launch { session.setTourSeen() } })
            TourOverlay(advisorTour, onEnd = { scope.launch { session.setAdvisorTourSeen() } })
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
