package com.piggybank.app.ui.nav

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.piggybank.app.AppGraph
import com.piggybank.app.R
import com.piggybank.app.data.session.Session
import com.piggybank.app.ui.components.PiggyBackground
import com.piggybank.app.ui.screen.LoginScreen
import com.piggybank.app.ui.screen.MainShell
import com.piggybank.app.ui.screen.SetupScreen
import com.piggybank.app.ui.theme.PiggyColors
import com.piggybank.app.ui.theme.PiggyFontSize
import com.piggybank.app.ui.theme.PiggyFonts
import com.piggybank.app.ui.theme.PiggySpace

object Routes {
    const val LOGIN = "login"
    const val SETUP = "setup"
    const val HOME = "home"
}

/**
 * 应用入口导航。
 *
 * 修复「已登录每次打开都闪一下登录页」：
 * 会话未从 DataStore 读出前只显示启动占位（loaded=false），绝不渲染登录页；
 * 读出后按 token 是否存在决定 startDestination —— 已登录直接进 HOME。
 * NavHost 只在 session.loaded 翻转后首次进入组合，start 一次定对，不再先登录后跳走。
 */
@Composable
fun AppNav(graph: AppGraph) {
    val session by graph.session.session.collectAsState(initial = Session())
    if (!session.loaded) {
        SplashScreen()
    } else {
        AppNavHost(graph, start = if (session.loggedIn) Routes.HOME else Routes.LOGIN)
    }
}

/** 真正的导航图。startDestination 只在首次进入时确定；后续登录态变化靠显式 navigate。 */
@Composable
private fun AppNavHost(graph: AppGraph, start: String) {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = start) {
        composable(Routes.LOGIN) {
            LoginScreen(
                graph = graph,
                onLoggedIn = {
                    nav.navigate(Routes.HOME) { popUpTo(Routes.LOGIN) { inclusive = true } }
                },
                onOpenSetup = { nav.navigate(Routes.SETUP) },
            )
        }
        composable(Routes.SETUP) {
            SetupScreen(graph = graph, onDone = { nav.popBackStack() })
        }
        composable(Routes.HOME) {
            MainShell(
                graph = graph,
                onLogout = {
                    nav.navigate(Routes.LOGIN) { popUpTo(Routes.HOME) { inclusive = true } }
                },
            )
        }
    }
}

/**
 * 会话读取空档的启动占位：与登录页同背景、同文案，停留仅几十毫秒，
 * 视觉上几乎无感，且不再出现「登录表单一闪而过」。
 */
@Composable
private fun SplashScreen() {
    PiggyBackground(warm = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(R.mipmap.ic_launcher),
                contentDescription = "存钱罐图标",
                modifier = Modifier.size(96.dp),
            )
            Spacer(Modifier.height(PiggySpace.S12))
            Text(
                text = "存钱罐",
                color = PiggyColors.textPrimary,
                fontSize = PiggyFontSize.xl,
                fontFamily = PiggyFonts.Display,
                fontWeight = FontWeight.Normal,
            )
            Spacer(Modifier.height(PiggySpace.S8))
            Text(
                text = "家庭积分小助手",
                color = PiggyColors.textSecondary,
                fontSize = PiggyFontSize.sm,
            )
        }
    }
}
