package com.piggybank.app.ui.screen

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.piggybank.app.AppGraph
import com.piggybank.app.data.local.UserEntity
import com.piggybank.app.data.remote.ApiResult
import com.piggybank.app.data.remote.LoginUser
import com.piggybank.app.data.session.Session
import com.piggybank.app.ui.components.BtnKind
import com.piggybank.app.ui.components.GradientButton
import com.piggybank.app.ui.theme.PiggyMotion
import com.piggybank.app.ui.theme.rememberReduceMotion
import com.piggybank.app.ui.components.InfoRow
import com.piggybank.app.ui.components.PiggyTextField
import com.piggybank.app.ui.components.ZODIACS
import com.piggybank.app.ui.components.ZodiacAvatar
import com.piggybank.app.ui.theme.PiggyColors
import com.piggybank.app.ui.theme.PiggyFontSize
import com.piggybank.app.ui.theme.PiggyFonts
import com.piggybank.app.ui.theme.PiggyRadius
import com.piggybank.app.ui.theme.PiggySpace
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * 顶栏头像菜单打开的弹窗（设置 / 关于），与 Web 端 SettingsModal / ChildSettingsModal / AboutModal 对齐：
 * - 设置：12 生肖头像选择 + 家长（账号名/新密码）或孩子（改 PIN）；在线提交，离线提示回家再改；
 * - 关于：安卓版本 + 服务端版本 + 服务端更新检查（/api/about）+ 开源仓库。
 * - 「备份与恢复」见同目录 BackupDialog.kt（仅家长，必须在联网状态下操作）。
 */

/** 居中弹窗壳：Web Modal 的移动端等效（白玻璃卡 + 圆角 lg，内容可滚动） */
@Composable
internal fun PiggyDialog(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // 进入淡入 + 轻微上移；系统关闭动画时直接到位
        val reduceMotion = rememberReduceMotion()
        var visible by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { visible = true }
        val t by animateFloatAsState(
            targetValue = if (visible || reduceMotion) 1f else 0f,
            animationSpec = tween(if (reduceMotion) 0 else PiggyMotion.BASE),
            label = "dialogIn",
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PiggySpace.S20)
                .graphicsLayer { alpha = t; translationY = (1f - t) * 12f }
                .clip(RoundedCornerShape(PiggyRadius.lg))
                .background(Color(0xF5FFFFFF))
                .border(1.dp, PiggyColors.glassBorder, RoundedCornerShape(PiggyRadius.lg))
                .verticalScroll(rememberScrollState())
                .padding(PiggySpace.S20),
        ) {
            Text(title, color = PiggyColors.textPrimary, fontSize = PiggyFontSize.lg, fontFamily = PiggyFonts.Display, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(PiggySpace.S12))
            content()
        }
    }
}

// ── 设置弹窗 ───────────────────────────────────────────────────────

@Composable
fun SettingsDialog(
    graph: AppGraph,
    session: Session,
    me: UserEntity?,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val isParent = session.isParent
    var avatar by remember { mutableStateOf(me?.avatar ?: session.avatar ?: "dragon") }
    var name by remember { mutableStateOf(me?.name ?: session.userName ?: "") }
    var password by remember { mutableStateOf("") }
    var oldPin by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    fun validate(): String? {
        return if (isParent) {
            when {
                name.trim().isEmpty() -> "请输入账号名称"
                password.isNotEmpty() && password.length < 6 -> "密码至少 6 位"
                else -> null
            }
        } else {
            when {
                pin.isNotEmpty() && !Regex("\\d{4,6}").matches(pin) -> "PIN 必须是 4–6 位数字"
                pin.isNotEmpty() && oldPin.isEmpty() -> "请先输入当前 PIN"
                else -> null
            }
        }
    }

    fun save() {
        val invalid = validate()
        if (invalid != null) {
            error = invalid
            return
        }
        error = null
        saving = true
        scope.launch {
            val token = session.token.orEmpty()
            val result: ApiResult<LoginUser> = if (isParent) {
                graph.api.updateMe(session.baseUrl, token, name.trim(), avatar, password.ifBlank { null })
            } else {
                graph.api.updateChildMe(session.baseUrl, token, avatar, oldPin.ifBlank { null }, pin.ifBlank { null })
            }
            saving = false
            when (result) {
                is ApiResult.Ok -> {
                    val u = result.data
                    val credentialChanged = if (isParent) password.isNotEmpty() else pin.isNotEmpty()
                    if (credentialChanged) {
                        // 服务端递增 token_version，当前令牌已被吊销：必须用新密码/PIN 重新登录
                        graph.session.clearAuth()
                        onDismiss()
                    } else {
                        graph.session.updateProfile(u.name, u.avatar)
                        // 本地镜像 users 同步改掉（下次 pull 也会覆盖），顶栏立即生效
                        runCatching {
                            graph.db.mirrorDao().user(u.id)?.let { row ->
                                graph.db.mirrorDao().upsertUsers(listOf(row.copy(name = u.name, avatar = u.avatar)))
                            }
                        }
                        graph.sync.triggerSync()
                        onSaved()
                    }
                }
                is ApiResult.HttpError -> error = when (result.error) {
                    "name_taken" -> "该账号已被占用，换一个吧"
                    "invalid_avatar" -> "头像无效"
                    "wrong_old_pin" -> "当前 PIN 不正确"
                    "invalid_pin" -> "PIN 必须是 4–6 位数字"
                    else -> result.message ?: "保存失败（${result.status}）"
                }
                is ApiResult.NetError -> error = "连不上服务器，请回家连上 NAS 后再改"
            }
        }
    }

    PiggyDialog(title = if (isParent) "设置" else "我的设置", onDismiss = onDismiss) {
        FieldLabel("生肖头像")
        Spacer(Modifier.height(PiggySpace.S8))
        ZodiacGrid(selected = avatar, onSelect = { avatar = it; error = null })

        Spacer(Modifier.height(PiggySpace.S16))
        if (isParent) {
            FieldLabel("账号")
            Spacer(Modifier.height(PiggySpace.S6))
            PiggyTextField( value = name, onValueChange = { if (it.length <= 30) name = it }, placeholder = "家长登录账号")
            Spacer(Modifier.height(PiggySpace.S4))
            HintText("登录时使用的账号名称")
            Spacer(Modifier.height(PiggySpace.S12))
            FieldLabel("新密码（留空则不修改）")
            Spacer(Modifier.height(PiggySpace.S6))
            PiggyTextField( value = password, onValueChange = { if (it.length <= 64) password = it }, placeholder = "至少 6 位", isPassword = true)
            Spacer(Modifier.height(PiggySpace.S4))
            HintText("修改后需要重新登录")
        } else {
            FieldLabel("修改 PIN（留空则不修改）")
            Spacer(Modifier.height(PiggySpace.S6))
            PiggyTextField(
                value = oldPin,
                onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) oldPin = it },
                placeholder = "当前 PIN",
                isPassword = true,
                keyboardType = KeyboardType.NumberPassword,
            )
            Spacer(Modifier.height(PiggySpace.S8))
            PiggyTextField(
                value = pin,
                onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin = it },
                placeholder = "新 PIN（4–6 位数字）",
                isPassword = true,
                keyboardType = KeyboardType.NumberPassword,
            )
            Spacer(Modifier.height(PiggySpace.S4))
            HintText("修改后需要重新登录")
        }

        error?.let {
            Spacer(Modifier.height(PiggySpace.S10))
            Text(it, color = PiggyColors.textOnRed, fontSize = PiggyFontSize.sm, lineHeight = 21.sp)
        }

        Spacer(Modifier.height(PiggySpace.S16))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
            GradientButton("取消", { onDismiss() }, Modifier.weight(1f), kind = BtnKind.Ghost)
            GradientButton(if (saving) "保存中…" else "保存", { save() }, Modifier.weight(1f), enabled = !saving, kind = BtnKind.Primary)
        }
    }
}

@Composable
internal fun FieldLabel(text: String) {
    Text(text, color = PiggyColors.textSecondary, fontSize = PiggyFontSize.sm, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
}

@Composable
internal fun HintText(text: String) {
    Text(text, color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs, lineHeight = 18.sp)
}

/** 12 生肖头像选择网格：每行 4 个，选中项浅黄底 + 黄描边（对齐 Web SettingsModal `.zodiac-grid`） */
@Composable
internal fun ZodiacGrid(selected: String?, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(PiggySpace.S6)) {
        ZODIACS.chunked(4).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S6)) {
                row.forEach { z ->
                    val active = z.key == selected
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(PiggyRadius.sm))
                            .background(if (active) PiggyColors.accentYellow.copy(alpha = 0.16f) else Color.Transparent)
                            .border(
                                width = if (active) 1.5.dp else 1.dp,
                                color = if (active) PiggyColors.accentYellow else Color.Transparent,
                                shape = RoundedCornerShape(PiggyRadius.sm),
                            )
                            .clickable { onSelect(z.key) }
                            .padding(vertical = PiggySpace.S6),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ZodiacAvatar(z.key, size = 44.dp)
                        Spacer(Modifier.height(PiggySpace.S4))
                        Text(
                            z.name,
                            color = if (active) PiggyColors.textOnYellow else PiggyColors.textSecondary,
                            fontSize = PiggyFontSize.xs,
                            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}

// ── 关于弹窗 ───────────────────────────────────────────────────────

@Composable
fun AboutDialog(
    graph: AppGraph,
    session: Session,
    serverVersionHint: String?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val appVersion = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "2.0.0"
    }
    var loading by remember { mutableStateOf(true) }
    var info by remember { mutableStateOf<JSONObject?>(null) }
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(session.token) {
        val token = session.token
        if (token.isNullOrEmpty()) {
            failed = true
            loading = false
            return@LaunchedEffect
        }
        loading = true
        failed = false
        when (val r = graph.api.about(session.baseUrl, token)) {
            is ApiResult.Ok -> info = r.data
            else -> failed = true
        }
        loading = false
    }

    PiggyDialog(title = "关于", onDismiss = onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🐷", fontSize = PiggyFontSize.xxl)
            Spacer(Modifier.width(PiggySpace.S12))
            Column {
                Text("存钱罐", color = PiggyColors.textPrimary, fontSize = PiggyFontSize.lg, fontFamily = PiggyFonts.Display, fontWeight = FontWeight.SemiBold)
                Text("家庭儿童积分管理", color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs)
            }
        }
        Spacer(Modifier.height(PiggySpace.S16))
        InfoRow("安卓版本", "v$appVersion")
        Spacer(Modifier.height(PiggySpace.S8))
        val serverVersion = info?.optString("version")?.takeIf { it.isNotEmpty() } ?: serverVersionHint
        InfoRow("服务端版本", serverVersion?.let { "v$it" } ?: "—")
        Spacer(Modifier.height(PiggySpace.S8))

        val latest = info?.optString("latestVersion")?.takeIf { it.isNotEmpty() }
        val updateAvailable = info?.optBoolean("updateAvailable", false) == true
        val checkError = info?.optString("checkError")?.takeIf { it.isNotEmpty() }
        val updateText = when {
            loading -> "检查中…"
            failed -> "连不上服务器 / 无权限"
            updateAvailable && latest != null -> "有新版本 v$latest"
            latest != null -> "已是最新"
            checkError != null -> "检查失败（$checkError）"
            else -> "—"
        }
        InfoRow("服务端更新", updateText)

        info?.optString("author")?.takeIf { it.isNotEmpty() }?.let {
            Spacer(Modifier.height(PiggySpace.S8))
            InfoRow("作者", it)
        }

        val repoUrl = info?.optString("repoUrl")?.takeIf { it.isNotEmpty() } ?: "https://github.com/ASH-C776/piggy-bank"
        val repoShort = repoUrl.replace(Regex("^https?://(www\\.)?github\\.com/", RegexOption.IGNORE_CASE), "")
        Spacer(Modifier.height(PiggySpace.S8))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(PiggyRadius.sm))
                .clickable { runCatching { uriHandler.openUri(repoUrl) } }
                .heightIn(min = 44.dp) // ≥44dp 触控区
                .padding(vertical = PiggySpace.S4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("开源仓库", color = PiggyColors.textMuted, fontSize = PiggyFontSize.sm, modifier = Modifier.weight(1f))
            Text(repoShort, color = PiggyColors.textOnSky, fontSize = PiggyFontSize.sm, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        Spacer(Modifier.height(PiggySpace.S12))
        Text(
            "界面图标：Google Material Design Icons（Apache License 2.0）\n" +
                "字体：Quicksand / ZCOOL KuaiLe（SIL Open Font License 1.1）",
            color = PiggyColors.textMuted,
            fontSize = PiggyFontSize.micro,
            lineHeight = 15.sp,
        )

        Spacer(Modifier.height(PiggySpace.S16))
        GradientButton("关闭", { onDismiss() }, Modifier.fillMaxWidth(), kind = BtnKind.Ghost)
    }
}
