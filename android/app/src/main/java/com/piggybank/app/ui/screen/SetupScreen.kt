package com.piggybank.app.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.sp
import com.piggybank.app.AppGraph
import com.piggybank.app.data.remote.ApiResult
import com.piggybank.app.data.session.Session
import com.piggybank.app.ui.components.BtnKind
import com.piggybank.app.ui.components.GlassCard
import com.piggybank.app.ui.components.GradientButton
import com.piggybank.app.ui.components.PiggyBackground
import com.piggybank.app.ui.components.PiggyTextField
import com.piggybank.app.ui.theme.PiggyColors
import com.piggybank.app.ui.theme.PiggyFontSize
import com.piggybank.app.ui.theme.PiggyFonts
import com.piggybank.app.ui.theme.PiggySpace
import kotlinx.coroutines.launch

/**
 * 服务器地址配置（独立 APP 只连局域网，默认 http://192.168.31.210:3000）。
 * 「测试连接」走 C0 /api/health，验证的是"能不能连上服务端"。
 */
@Composable
fun SetupScreen(graph: AppGraph, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val session by graph.session.session.collectAsState(initial = Session())
    var url by remember(session.baseUrl) { mutableStateOf(session.baseUrl) }
    var testing by remember { mutableStateOf(false) }
    var resultText by remember { mutableStateOf<String?>(null) }
    var resultOk by remember { mutableStateOf(false) }

    PiggyBackground(warm = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PiggySpace.S20, vertical = PiggySpace.S40),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "服务器地址",
                color = PiggyColors.textPrimary,
                fontSize = PiggyFontSize.xl,
                fontFamily = PiggyFonts.Display,
            )
            Spacer(Modifier.height(PiggySpace.S8))
            Text(
                text = "只填局域网地址；外网访问请用飞牛应用里的存钱罐",
                color = PiggyColors.textSecondary,
                fontSize = PiggyFontSize.sm, lineHeight = 21.sp,
            )
            Spacer(Modifier.height(PiggySpace.S20))

            GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                PiggyTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        resultText = null
                    },
                    label = "地址",
                    placeholder = "http://192.168.31.210:3000",
                    keyboardType = KeyboardType.Uri,
                )
                Spacer(Modifier.height(PiggySpace.S16))
                GradientButton(
                    text = if (testing) "检测中…" else "测试连接",
                    onClick = {
                        testing = true
                        resultText = null
                        scope.launch {
                            when (val r = graph.api.health(url.trim())) {
                                is ApiResult.Ok -> {
                                    resultOk = r.data.ok
                                    resultText = if (r.data.ok) "连接成功 · 服务端 v${r.data.version}" else "服务器返回异常"
                                }
                                is ApiResult.HttpError -> {
                                    resultOk = false
                                    resultText = "服务器有响应，但返回 ${r.status}"
                                }
                                is ApiResult.NetError -> {
                                    resultOk = false
                                    resultText = "连不上：${r.message}"
                                }
                            }
                            testing = false
                        }
                    },
                    enabled = !testing && url.isNotBlank(),
                    kind = BtnKind.Success,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (resultText != null) {
                    Spacer(Modifier.height(PiggySpace.S12))
                    Text(
                        text = resultText!!,
                        color = if (resultOk) PiggyColors.textOnMint else PiggyColors.textOnRed,
                        fontSize = PiggyFontSize.sm,
                    )
                }
                Spacer(Modifier.height(PiggySpace.S20))
                GradientButton(
                    text = "保存并返回",
                    onClick = {
                        scope.launch {
                            graph.session.setBaseUrl(url)
                            onDone()
                        }
                    },
                    enabled = url.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
