package com.example.mediscanai.presentation.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.mediscanai.presentation.backup.BackupScreen
import com.example.mediscanai.presentation.capture.CameraScreen
import com.example.mediscanai.presentation.capture.PreviewScreen
import com.example.mediscanai.presentation.capture.ProcessingScreen
import com.example.mediscanai.presentation.capture.UploadScreen
import com.example.mediscanai.presentation.history.HistoryScreen
import com.example.mediscanai.presentation.home.HomeScreen
import com.example.mediscanai.presentation.onboarding.OnboardingScreen
import com.example.mediscanai.presentation.onboarding.SplashScreen
import com.example.mediscanai.presentation.people.PeopleScreen
import com.example.mediscanai.presentation.report.AnalysisScreen
import com.example.mediscanai.presentation.report.DetailsScreen
import com.example.mediscanai.presentation.report.ParameterScreen
import com.example.mediscanai.presentation.report.SummaryScreen
import com.example.mediscanai.presentation.review.ReviewScreen
import com.example.mediscanai.presentation.settings.PrivacyScreen
import com.example.mediscanai.presentation.settings.SettingsScreen

private enum class TopLevel(val route: String, val label: String) {
    HOME(Routes.HOME, "Home"), HISTORY(Routes.HISTORY, "Reports"), SETTINGS(Routes.SETTINGS, "Settings")
}

@Composable
private fun BottomBar(current: TopLevel, nav: NavHostController) {
    NavigationBar {
        TopLevel.entries.forEach { item ->
            NavigationBarItem(
                selected = item == current,
                onClick = {
                    nav.navigate(item.route) {
                        popUpTo(Routes.HOME) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = {
                    Icon(
                        when (item) {
                            TopLevel.HOME -> Icons.Default.Home
                            TopLevel.HISTORY -> Icons.Default.History
                            TopLevel.SETTINGS -> Icons.Default.Settings
                        },
                        null,
                    )
                },
                label = { Text(item.label) },
            )
        }
    }
}

/** @param onboarded null while settings are loading */
@Composable
fun MediScanNavHost(onboarded: Boolean?, onOnboardingDone: () -> Unit) {
    val nav = rememberNavController()
    // Ignores taps during a transition, which would otherwise pop or push twice.
    fun ifResumed(action: () -> Unit) {
        if (nav.currentBackStackEntry?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true) action()
    }
    fun go(route: String) = ifResumed { nav.navigate(route) { launchSingleTop = true } }
    val back: () -> Unit = { ifResumed { nav.popBackStack() } }
    fun home() { nav.popBackStack(Routes.HOME, inclusive = false) }
    fun replaceAll(route: String) = nav.navigate(route) { popUpTo(0) }

    val reportArgs = listOf(navArgument(Routes.REPORT_ID) { type = NavType.LongType })

    NavHost(nav, startDestination = Routes.SPLASH) {
        composable(Routes.SPLASH) {
            SplashScreen(onboarded) { done -> replaceAll(if (done) Routes.HOME else Routes.ONBOARDING) }
        }
        composable(Routes.ONBOARDING) {
            OnboardingScreen { onOnboardingDone(); replaceAll(Routes.HOME) }
        }
        composable(Routes.HOME) {
            HomeScreen(
                onUpload = { go(Routes.UPLOAD) },
                onScan = { go(Routes.CAMERA) },
                onReport = { go(Routes.details(it)) },
                onSeeAll = { go(Routes.HISTORY) },
                onManagePeople = { go(Routes.PEOPLE) },
                bottomBar = { BottomBar(TopLevel.HOME, nav) },
            )
        }
        composable(Routes.HISTORY) {
            HistoryScreen(
                onReport = { go(Routes.details(it)) },
                onUpload = { go(Routes.UPLOAD) },
                onManagePeople = { go(Routes.PEOPLE) },
                bottomBar = { BottomBar(TopLevel.HISTORY, nav) },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onPeople = { go(Routes.PEOPLE) },
                onBackup = { go(Routes.BACKUP) },
                onPrivacy = { go(Routes.PRIVACY) },
                bottomBar = { BottomBar(TopLevel.SETTINGS, nav) },
            )
        }
        composable(Routes.PEOPLE) { PeopleScreen(back) }
        composable(Routes.BACKUP) { BackupScreen(back) }
        composable(Routes.PRIVACY) { PrivacyScreen(back) }

        composable(Routes.UPLOAD) {
            UploadScreen(back, onCamera = { go(Routes.CAMERA) }, onReady = { go(Routes.PREVIEW) })
        }
        composable(Routes.CAMERA) { CameraScreen(back, onDone = { go(Routes.PREVIEW) }) }
        composable(Routes.PREVIEW) { PreviewScreen(back, onContinue = { go(Routes.PROCESSING) }) }
        composable(Routes.PROCESSING) {
            ProcessingScreen(
                onBack = back,
                onFinished = { nav.navigate(Routes.REVIEW) { popUpTo(Routes.PROCESSING) { inclusive = true } } },
            )
        }
        composable(Routes.REVIEW) {
            ReviewScreen(
                onBack = back,
                onExpired = ::home,
                onManagePeople = { go(Routes.PEOPLE) },
                onSaved = { id -> nav.navigate(Routes.analysis(id)) { popUpTo(Routes.HOME) } },
            )
        }

        composable(Routes.ANALYSIS, reportArgs) {
            AnalysisScreen(
                onBack = back,
                onParameter = { reportId, id -> go(Routes.parameter(reportId, id)) },
                onSummary = { go(Routes.summary(it)) },
            )
        }
        composable(Routes.SUMMARY, reportArgs) { SummaryScreen(back) }
        composable(Routes.DETAILS, reportArgs) {
            DetailsScreen(
                onBack = back,
                onAnalysis = { go(Routes.analysis(it)) },
                onSummary = { go(Routes.summary(it)) },
            )
        }
        composable(
            Routes.PARAMETER,
            reportArgs + navArgument(Routes.PARAMETER_ID) { type = NavType.LongType },
        ) { ParameterScreen(back) }
    }
}
