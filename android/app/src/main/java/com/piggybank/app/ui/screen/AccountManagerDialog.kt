package com.piggybank.app.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piggybank.app.AppGraph
import com.piggybank.app.data.remote.ApiResult
import com.piggybank.app.data.remote.ChildAccount
import com.piggybank.app.data.remote.authedCall
import com.piggybank.app.data.session.Session
import com.piggybank.app.data.sync.ConnState
import com.piggybank.app.ui.components.BtnKind
import com.piggybank.app.ui.components.EmptyState
import com.piggybank.app.ui.components.PiggyDateField
import com.piggybank.app.ui.components.PiggyIcons
import com.piggybank.app.ui.components.GradientButton
import com.piggybank.app.ui.components.PiggyTextField
import com.piggybank.app.ui.components.ZodiacAvatar
import com.piggybank.app.ui.theme.PiggyColors
import com.piggybank.app.ui.theme.PiggyFontSize
import com.piggybank.app.ui.theme.PiggyRadius
import com.piggybank.app.ui.theme.PiggySpace
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * 家长「账号管理」弹窗（对齐 Web 端 AccountManagerModal + ChildEditorModal）：
 * - 列出小朋友，支持新增 / 编辑 / 删除；
 * - 增删改都是低频管理操作，直连服务端 `POST/PATCH/DELETE /api/children`，不进 outbox；
 * - 离线时列表读本地镜像照常展示，但写按钮置灰（与家长任务页同一口径）。
 */
@Composable
fun AccountManagerDialog(
    graph: AppGraph,
    session: Session,
    connState: ConnState,
    onDismiss: () -> Unit,
    onChanged: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val online = connState is ConnState.Online
    val locals by graph.db.mirrorDao().observeChildren().collectAsState(initial = emptyList())
    var remote by remember { mutableStateOf<List<ChildAccount>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var editorTarget by remember { mutableStateOf<EditorTarget?>(null) }
    var deleteTarget by remember { mutableStateOf<ChildAccount?>(null) }
    var busy by remember { mutableStateOf(false) }

    val items: List<ChildAccount> = remote ?: locals.map {
        ChildAccount(
            id = it.id,
            name = it.name,
            avatar = it.avatar,
            birthday = it.birthday,
            sex = it.sex,
            totalPoints = it.totalPoints,
        )
    }

    fun load() {
        if (!online) return
        scope.launch {
            val r = authedCall(graph.api, graph.session) { b, t -> graph.api.childrenProfiles(b, t) }
            when (r) {
                is ApiResult.Ok -> remote = r.data
                is ApiResult.HttpError -> error = accountError(r, "加载小朋友失败")
                is ApiResult.NetError -> error = "连不上服务器，暂时展示本地记录"
            }
        }
    }

    LaunchedEffect(online) { if (online) load() }

    fun doDelete(child: ChildAccount) {
        deleteTarget = null
        if (!online || busy) return
        busy = true
        error = null
        scope.launch {
            val r = authedCall(graph.api, graph.session) { b, t -> graph.api.deleteChild(b, t, child.id) }
            when (r) {
                is ApiResult.Ok -> {
                    remote = null
                    load()
                    onChanged()
                }
                is ApiResult.HttpError -> error = accountError(r, "删除失败")
                is ApiResult.NetError -> error = "连不上服务器，删除未执行"
            }
            busy = false
        }
    }

    PiggyDialog(title = "账号管理", onDismiss = onDismiss) {
        if (!online) {
            Bubble(
                title = "当前离线",
                text = "可查看已有小朋友；新增、编辑、删除需要连接家里的 NAS 后才能操作。",
            )
            Spacer(Modifier.height(PiggySpace.S12))
        }

        error?.let {
            Text(it, color = PiggyColors.textOnRed, fontSize = PiggyFontSize.sm, lineHeight = 21.sp,)
            Spacer(Modifier.height(PiggySpace.S10))
        }

        if (items.isEmpty()) {
            EmptyState(PiggyIcons.ChildCare, "还没有小朋友账号", "点下方按钮新增一个吧")
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
                items.forEach { child ->
                    AccountRow(
                        child = child,
                        enabled = online && !busy,
                        onEdit = { editorTarget = EditorTarget(child) },
                        onDelete = { deleteTarget = child },
                    )
                }
            }
        }

        Spacer(Modifier.height(PiggySpace.S16))
        GradientButton(
            text = "新增小朋友",
            onClick = { editorTarget = EditorTarget(null) },
            enabled = online && !busy,
            kind = BtnKind.Primary,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    editorTarget?.let { target ->
        ChildEditorDialog(
            graph = graph,
            session = session,
            target = target.child,
            onDismiss = { editorTarget = null },
            onSaved = {
                editorTarget = null
                remote = null
                load()
                onChanged()
            },
        )
    }

    deleteTarget?.let { child ->
        PiggyDialog(title = "删除小朋友", onDismiss = { deleteTarget = null }) {
            Text(
                "确定删除「${child.name}」吗？该账号的积分、任务、兑换和成长记录会一并删除，且无法恢复。",
                color = PiggyColors.textSecondary,
                fontSize = PiggyFontSize.sm, lineHeight = 21.sp,
            )
            Spacer(Modifier.height(PiggySpace.S16))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
                GradientButton("取消", { deleteTarget = null }, Modifier.weight(1f), kind = BtnKind.Ghost)
                GradientButton(
                    if (busy) "删除中…" else "确认删除",
                    { doDelete(child) },
                    Modifier.weight(1f),
                    enabled = !busy,
                    kind = BtnKind.Danger,
                )
            }
        }
    }
}

private data class EditorTarget(val child: ChildAccount?)

@Composable
private fun AccountRow(child: ChildAccount, enabled: Boolean, onEdit: () -> Unit, onDelete: () -> Unit) {
    val shape = RoundedCornerShape(PiggyRadius.sm)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(PiggyColors.glassBg, shape)
            .border(1.dp, PiggyColors.glassBorder, shape)
            .padding(horizontal = PiggySpace.S10, vertical = PiggySpace.S8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ZodiacAvatar(child.avatar, size = 40.dp, showRing = true)
        Spacer(Modifier.width(PiggySpace.S10))
        Column(modifier = Modifier.weight(1f)) {
            Text(child.name, color = PiggyColors.textPrimary, fontSize = PiggyFontSize.md, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1)
            Text(
                buildString {
                    append("${child.totalPoints} 分")
                    child.birthday?.let { append(" · $it") }
                },
                color = PiggyColors.textMuted,
                fontSize = PiggyFontSize.micro,
                maxLines = 1,
            )
        }
        SmallAction("编辑", enabled, onClick = onEdit)
        Spacer(Modifier.width(PiggySpace.S6))
        SmallAction("删除", enabled, danger = true, onClick = onDelete)
    }
}

@Composable
private fun SmallAction(text: String, enabled: Boolean, danger: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(PiggyRadius.xs)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(PiggyColors.glassBg, shape)
            .border(1.dp, PiggyColors.glassBorder, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = PiggySpace.S8, vertical = PiggySpace.S4),
    ) {
        Text(
            text,
            color = if (danger) PiggyColors.textOnRed else PiggyColors.textSecondary,
            fontSize = PiggyFontSize.xs,
        )
    }
}

@Composable
private fun ChildEditorDialog(
    graph: AppGraph,
    session: Session,
    target: ChildAccount?,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val isEdit = target != null
    var name by remember(target) { mutableStateOf(target?.name ?: "") }
    var pin by remember(target) { mutableStateOf("") }
    var avatar by remember(target) { mutableStateOf(target?.avatar ?: "dragon") }
    var birthday by remember(target) { mutableStateOf(target?.birthday ?: "") }
    var sex by remember(target) { mutableStateOf(target?.sex) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val initial = remember(target) {
        InitialChildForm(
            name = target?.name?.trim().orEmpty(),
            avatar = target?.avatar ?: "dragon",
            birthday = target?.birthday.orEmpty(),
            sex = target?.sex,
        )
    }

    fun save() {
        if (saving) return
        val trimmedName = name.trim()
        when {
            trimmedName.isEmpty() -> { error = "请输入小朋友名字"; return }
            pin.isNotBlank() && !Regex("^\\d{4,6}$").matches(pin) -> { error = "PIN 必须是 4–6 位数字"; return }
            !isEdit && pin.isEmpty() -> { error = "请设置 PIN"; return }
            birthday.isNotBlank() && !Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(birthday) -> { error = "生日格式须为 YYYY-MM-DD"; return }
            !isEdit && birthday.isBlank() -> { error = "请选择小朋友的生日"; return }
            !isEdit && sex == null -> { error = "请选择小朋友的性别"; return }
        }

        val body = JSONObject()
        if (isEdit) {
            if (trimmedName != initial.name) body.put("name", trimmedName)
            if (avatar != initial.avatar) body.put("avatar", avatar)
            if (birthday != initial.birthday) {
                body.put("birthday", if (birthday.isBlank()) JSONObject.NULL else birthday)
            }
            if (sex != initial.sex) {
                body.put("sex", if (sex == null) JSONObject.NULL else sex)
            }
            if (pin.isNotBlank()) body.put("pin", pin)
            if (body.length() == 0) {
                onDismiss()
                return
            }
        } else {
            body.put("name", trimmedName)
                .put("pin", pin)
                .put("avatar", avatar)
                .put("birthday", birthday)
                .put("sex", sex)
        }

        saving = true
        error = null
        scope.launch {
            val result: ApiResult<*> = if (isEdit) {
                val id = target!!.id
                authedCall(graph.api, graph.session) { b, t -> graph.api.updateChild(b, t, id, body) }
            } else {
                authedCall(graph.api, graph.session) { b, t ->
                    graph.api.createChild(b, t, trimmedName, pin, avatar, birthday, sex!!)
                }
            }
            saving = false
            when (result) {
                is ApiResult.Ok -> onSaved()
                is ApiResult.HttpError -> error = accountError(result, if (isEdit) "保存失败" else "新增失败")
                is ApiResult.NetError -> error = "连不上服务器，请回家连上 NAS 后再试"
            }
        }
    }

    PiggyDialog(title = if (isEdit) "编辑小朋友" else "新增小朋友", onDismiss = onDismiss) {
        FieldLabel("生肖头像")
        Spacer(Modifier.height(PiggySpace.S8))
        ZodiacGrid(selected = avatar, onSelect = { avatar = it; error = null })

        Spacer(Modifier.height(PiggySpace.S14))
        FieldLabel("名字")
        Spacer(Modifier.height(PiggySpace.S6))
        PiggyTextField(value = name, onValueChange = { if (it.length <= 20) { name = it; error = null } }, placeholder = "给小朋友起个可爱的名字")

        Spacer(Modifier.height(PiggySpace.S14))
        FieldLabel("生日${if (!isEdit) "（必填）" else "（留空则清除）"}")
        Spacer(Modifier.height(PiggySpace.S6))
        PiggyDateField(
            label = "出生日期",
            value = birthday,
            onValueChange = { birthday = it; error = null },
            allowClear = isEdit,
            placeholder = "点击选择出生日期",
        )

        Spacer(Modifier.height(PiggySpace.S14))
        FieldLabel("性别${if (!isEdit) "（必填）" else ""}")
        Spacer(Modifier.height(PiggySpace.S6))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
            SexChip("男孩", selected = sex == "male", modifier = Modifier.weight(1f)) { sex = "male"; error = null }
            SexChip("女孩", selected = sex == "female", modifier = Modifier.weight(1f)) { sex = "female"; error = null }
        }

        Spacer(Modifier.height(PiggySpace.S14))
        FieldLabel("PIN${if (isEdit) "（留空则不修改）" else "（必填，4–6 位）"}")
        Spacer(Modifier.height(PiggySpace.S6))
        PiggyTextField(
            value = pin,
            onValueChange = { pin = it.filter(Char::isDigit).take(6); error = null },
            placeholder = "4–6 位数字",
            isPassword = true,
            keyboardType = KeyboardType.NumberPassword,
        )

        error?.let {
            Spacer(Modifier.height(PiggySpace.S10))
            Text(it, color = PiggyColors.textOnRed, fontSize = PiggyFontSize.sm, lineHeight = 21.sp,)
        }

        Spacer(Modifier.height(PiggySpace.S16))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
            GradientButton("取消", onDismiss, Modifier.weight(1f), enabled = !saving, kind = BtnKind.Ghost)
            GradientButton(
                if (saving) "保存中…" else "保存",
                { save() },
                Modifier.weight(1f),
                enabled = !saving,
                kind = BtnKind.Primary,
            )
        }
    }
}

private data class InitialChildForm(
    val name: String,
    val avatar: String,
    val birthday: String,
    val sex: String?,
)

@Composable
private fun SexChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(PiggyRadius.sm)
    Row(
        modifier = modifier
            .clip(shape)
            .background(if (selected) PiggyColors.accentYellow.copy(alpha = 0.20f) else PiggyColors.glassBg, shape)
            .border(1.dp, if (selected) PiggyColors.accentYellow else PiggyColors.glassBorder, shape)
            .clickable(onClick = onClick)
            .padding(vertical = PiggySpace.S8),
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text,
            color = if (selected) PiggyColors.textOnYellow else PiggyColors.textSecondary,
            fontSize = PiggyFontSize.sm,
            fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Medium else androidx.compose.ui.text.font.FontWeight.Normal,
        )
    }
}

@Composable
private fun Bubble(title: String, text: String) {
    val shape = RoundedCornerShape(PiggyRadius.sm)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(PiggyColors.accentYellow.copy(alpha = 0.18f), shape)
            .border(1.dp, PiggyColors.accentYellow.copy(alpha = 0.6f), shape)
            .padding(horizontal = PiggySpace.S10, vertical = PiggySpace.S8),
    ) {
        Text(title, color = PiggyColors.textOnYellow, fontSize = PiggyFontSize.sm, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
        Spacer(Modifier.height(PiggySpace.S2))
        Text(text, color = PiggyColors.textSecondary, fontSize = PiggyFontSize.xs, lineHeight = 18.sp,)
    }
}

private fun accountError(r: ApiResult.HttpError, fallback: String): String = when (r.error) {
    "pin_used" -> "PIN 已被其他小朋友使用"
    "invalid_input" -> "信息格式不对，请检查名字 / PIN / 生日"
    "not_found" -> "账号不存在，可能已被删除"
    else -> r.message ?: "$fallback（${r.status}）"
}
