package com.piggybank.app.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piggybank.app.AppGraph
import com.piggybank.app.data.remote.ApiResult
import com.piggybank.app.data.remote.ChildBrief
import com.piggybank.app.data.session.Session
import com.piggybank.app.ui.components.BtnKind
import com.piggybank.app.ui.components.GlassCard
import com.piggybank.app.ui.components.GradientButton
import com.piggybank.app.ui.components.PiggyBackground
import com.piggybank.app.ui.components.PiggyTextField
import com.piggybank.app.ui.components.PillSwitch
import com.piggybank.app.ui.theme.PiggyColors
import com.piggybank.app.ui.theme.PiggyFontSize
import com.piggybank.app.ui.theme.PiggyFonts
import com.piggybank.app.ui.theme.PiggyRadius
import com.piggybank.app.ui.theme.PiggySpace
import kotlinx.coroutines.launch

/**
 * 登录页（骨架版：仅在线登录；离线进入流程在 M3 同步引擎阶段加）。
 * 角色分段：家长（username + password）/ 孩子（选小朋友 + PIN）。
 */
@Composable
fun LoginScreen(
    graph: AppGraph,
    onLoggedIn: () -> Unit,
    onOpenSetup: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val session by graph.session.session.collectAsState(initial = Session())

    var roleIndex by remember { mutableIntStateOf(0) } // 0 家长 1 孩子
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var children by remember { mutableStateOf<List<ChildBrief>>(emptyList()) }
    var childIndex by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reachable by remember { mutableStateOf<Boolean?>(null) }

    // 登录成功（token 落盘）后自动进首页
    LaunchedEffect(session.token) {
        if (session.token != null) onLoggedIn()
    }

    // 角色切换或服务器地址变化时：探测服务器（以能否连上服务端判定在线，不是看手机有没有网）
    LaunchedEffect(roleIndex, session.baseUrl) {
        reachable = null
        if (roleIndex == 1) {
            when (val h = graph.api.health(session.baseUrl)) {
                is ApiResult.Ok -> {
                    reachable = h.data.ok
                    when (val c = graph.api.children(session.baseUrl)) {
                        is ApiResult.Ok -> {
                            children = c.data
                            childIndex = 0
                        }
                        else -> children = emptyList()
                    }
                }
                else -> reachable = false
            }
        } else {
            reachable = when (val h = graph.api.health(session.baseUrl)) {
                is ApiResult.Ok -> h.data.ok
                else -> false
            }
        }
    }

    fun submit() {
        error = null
        if (roleIndex == 0) {
            if (username.isBlank() || password.isBlank()) {
                error = "请填写账号和密码"
                return
            }
        } else {
            if (children.isEmpty()) {
                error = "还没有获取到小朋友账号"
                return
            }
            if (pin.length !in 4..6) {
                error = "PIN 是 4–6 位数字"
                return
            }
        }
        loading = true
        scope.launch {
            val result = if (roleIndex == 0) {
                graph.api.parentLogin(session.baseUrl, username.trim(), password)
            } else {
                graph.api.childLogin(session.baseUrl, children[childIndex].id, pin)
            }
            when (result) {
                is ApiResult.Ok -> graph.session.saveLogin(
                    token = result.data.token,
                    refreshToken = result.data.refreshToken,
                    role = result.data.user.role,
                    userId = result.data.user.id,
                    userName = result.data.user.name,
                    avatar = result.data.user.avatar,
                )
                is ApiResult.HttpError -> error = when (result.error) {
                    "invalid_credentials" -> if (roleIndex == 0) "账号或密码不对" else "PIN 不对"
                    "locked" -> "失败次数太多，10 分钟后再试"
                    else -> "登录失败（${result.status}）"
                }
                is ApiResult.NetError -> error = "连不上服务器，请确认手机连着家里的 WiFi"
            }
            loading = false
        }
    }

    PiggyBackground(warm = true, floatSpots = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                // 全面屏沉浸后手动避让状态栏/手势条/软键盘（背景渐变仍铺满全屏）
                .systemBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PiggySpace.S20, vertical = PiggySpace.S40),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "存钱罐",
                color = PiggyColors.textPrimary,
                fontSize = PiggyFontSize.xxl,
                fontFamily = PiggyFonts.Display,
                fontWeight = FontWeight.Normal,
            )
            Spacer(Modifier.height(PiggySpace.S8))
            Text(
                text = "家庭积分小助手",
                color = PiggyColors.textSecondary,
                fontSize = PiggyFontSize.sm,
            )
            Spacer(Modifier.height(PiggySpace.S12))
            ConnectionHint(reachable = reachable, baseUrl = session.baseUrl)
            Spacer(Modifier.height(PiggySpace.S24))

            GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                PillSwitch(
                    options = listOf("家长", "孩子"),
                    selectedIndex = roleIndex,
                    onSelect = {
                        roleIndex = it
                        error = null
                    },
                )
                Spacer(Modifier.height(PiggySpace.S16))

                if (roleIndex == 0) {
                    PiggyTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = "家长账号",
                        placeholder = "登录用的账号名",
                    )
                    Spacer(Modifier.height(PiggySpace.S12))
                    PiggyTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = "密码",
                        placeholder = "家长密码",
                        isPassword = true,
                        keyboardType = KeyboardType.Password,
                    )
                } else {
                    if (children.isEmpty()) {
                        Text(
                            text = "没有获取到小朋友账号（需要先连上服务器）",
                            color = PiggyColors.textMuted,
                            fontSize = PiggyFontSize.sm, lineHeight = 21.sp,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
                            children.forEachIndexed { index, child ->
                                ChildPickRow(
                                    name = child.name,
                                    selected = index == childIndex,
                                    onClick = { childIndex = index },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(PiggySpace.S12))
                    PiggyTextField(
                        value = pin,
                        onValueChange = { v -> if (v.length <= 6 && v.all { it.isDigit() }) pin = v },
                        label = "PIN",
                        placeholder = "4–6 位数字",
                        isPassword = true,
                        keyboardType = KeyboardType.NumberPassword,
                    )
                }

                if (error != null) {
                    Spacer(Modifier.height(PiggySpace.S12))
                    Text(text = error!!, color = PiggyColors.textOnRed, fontSize = PiggyFontSize.sm, lineHeight = 21.sp,)
                }

                Spacer(Modifier.height(PiggySpace.S20))
                GradientButton(
                    text = if (loading) "登录中…" else "登录",
                    onClick = { submit() },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(PiggySpace.S12))
                GradientButton(
                    text = "服务器地址：${session.baseUrl}",
                    onClick = onOpenSetup,
                    kind = BtnKind.Ghost,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** 连接状态提示：显示"能不能连上服务端"，不是"手机有没有网" */
@Composable
private fun ConnectionHint(reachable: Boolean?, baseUrl: String) {
    val dotColor = when (reachable) {
        true -> PiggyColors.success
        false -> PiggyColors.dangerStrong
        null -> PiggyColors.accentYellow
    }
    val text = when (reachable) {
        true -> "已连接服务器"
        false -> "连不上服务器 · 请确认连着家里的 WiFi"
        null -> "正在检测服务器…"
    }
    val textColor = when (reachable) {
        true -> PiggyColors.textOnMint
        false -> PiggyColors.textOnRed
        null -> PiggyColors.textMuted
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(PiggySpace.S6))
        Text(text = text, color = textColor, fontSize = PiggyFontSize.xs)
    }
}

@Composable
private fun ChildPickRow(name: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(PiggyRadius.sm)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) PiggyColors.glassBgStrong else PiggyColors.glassBg, shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) PiggyColors.accentOrange else PiggyColors.glassBorder, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = PiggySpace.S12, vertical = PiggySpace.S12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            color = PiggyColors.textPrimary,
            fontSize = PiggyFontSize.md,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        )
    }
}
