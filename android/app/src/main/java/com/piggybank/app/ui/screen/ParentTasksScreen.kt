package com.piggybank.app.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piggybank.app.AppGraph
import com.piggybank.app.data.local.AdhocTaskEntity
import com.piggybank.app.data.local.TaskCompletionEntity
import com.piggybank.app.data.local.UserEntity
import com.piggybank.app.data.remote.ApiResult
import com.piggybank.app.data.remote.authedCall
import com.piggybank.app.data.sync.ConnState
import com.piggybank.app.ui.components.BtnKind
import com.piggybank.app.ui.components.EmptyState
import com.piggybank.app.ui.components.GlassCard
import com.piggybank.app.ui.components.GradientButton
import com.piggybank.app.ui.components.PiggyDateField
import com.piggybank.app.ui.components.PiggyIcon
import com.piggybank.app.ui.components.PiggyIcons
import com.piggybank.app.ui.components.PiggyPageHeader
import com.piggybank.app.ui.components.PiggyTextField
import com.piggybank.app.ui.components.PiggyTimeField
import com.piggybank.app.ui.components.StatusBadge
import com.piggybank.app.ui.components.TabRow
import com.piggybank.app.ui.components.ZodiacAvatar
import com.piggybank.app.ui.theme.PiggyColors
import com.piggybank.app.ui.theme.PiggyFontSize
import com.piggybank.app.ui.theme.PiggyRadius
import com.piggybank.app.ui.theme.PiggySpace
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

/**
 * 家长「任务」页签（对齐 Web 端 parent/Tasks.vue + AdhocTaskEditor.vue）：
 * 进行中 / 已超时 / 已完成三个分组，支持发布（选多个小朋友，每人生成一条）、编辑、删除。
 *
 * 在线约束：任务列表来自本地镜像，离线照常查看；发布/编辑/删除走服务端
 * `POST/PATCH/DELETE /api/adhoc-tasks`（不在同步契约 9 类 op 内），必须连上服务器才能执行，
 * 离线时按钮置灰并在顶部提示。操作成功后触发一次同步刷新本地镜像。
 */

private val TASK_CATEGORIES = listOf("学习", "生活", "运动", "兴趣", "其他")

private fun categoryIcon(cat: String?): Int = when (cat) {
    "学习" -> PiggyIcons.MenuBook
    "生活" -> PiggyIcons.Home
    "运动" -> PiggyIcons.SportsSoccer
    "兴趣" -> PiggyIcons.Palette
    else -> PiggyIcons.PushPin
}

private fun taskError(r: ApiResult.HttpError, fallback: String): String = when (r.error) {
    "already_completed" -> "任务已完成，不能再编辑"
    "not_found" -> "任务不存在，可能已被删除"
    "invalid_input" -> "参数不合法，请检查后重试"
    else -> r.message ?: "$fallback（${r.status}）"
}

private fun fmtDeadline(ts: Long?, nowSec: Long): String {
    if (ts == null) return "无截止"
    val diff = ts - nowSec
    val cal = Calendar.getInstance().apply { timeInMillis = ts * 1000 }
    val hm = String.format(Locale.US, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
    if (diff < 0) return "已超时 ${abs(diff) / 3600}小时"
    if (diff < 86_400) return "今日 $hm"
    return "${cal.get(Calendar.MONTH) + 1}/${cal.get(Calendar.DAY_OF_MONTH)} $hm"
}

private fun fmtRelativeTime(ts: Long?): String {
    if (ts == null) return "—"
    val diff = System.currentTimeMillis() - ts * 1000
    val cal = Calendar.getInstance().apply { timeInMillis = ts * 1000 }
    return when {
        diff < 60_000 -> "刚刚"
        diff < 3_600_000 -> "${diff / 60_000}分钟前"
        diff < 86_400_000 -> "${diff / 3_600_000}小时前"
        else -> "${cal.get(Calendar.MONTH) + 1}月${cal.get(Calendar.DAY_OF_MONTH)}日"
    }
}

private fun deadlineParts(sec: Long): Pair<String, String> {
    val dt = Instant.ofEpochSecond(sec).atZone(ZoneId.systemDefault())
    return dt.toLocalDate().toString() to String.format(Locale.US, "%02d:%02d", dt.hour, dt.minute)
}

private fun parseDeadlineSec(date: String, time: String): Long? = runCatching {
    val d = LocalDate.parse(date.trim())
    val t = LocalTime.parse(time.trim())
    LocalDateTime.of(d, t).atZone(ZoneId.systemDefault()).toEpochSecond()
}.getOrNull()

@Composable
fun ParentTasksScreen(graph: AppGraph) {
    val scope = rememberCoroutineScope()
    val tasks by graph.db.mirrorDao().observeAdhocTasks().collectAsState(initial = emptyList())
    val completions by graph.db.mirrorDao().observeTaskCompletions().collectAsState(initial = emptyList())
    val children by graph.db.mirrorDao().observeChildren().collectAsState(initial = emptyList())
    val conn by graph.monitor.state.collectAsState()
    val online = conn is ConnState.Online

    var tab by rememberSaveable { mutableStateOf(0) } // 0 进行中 / 1 已超时 / 2 已完成
    var nowSec by remember { mutableStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            nowSec = System.currentTimeMillis() / 1000
        }
    }

    var editorOpen by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<AdhocTaskEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<AdhocTaskEntity?>(null) }
    var busyTaskId by remember { mutableStateOf<Int?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }

    val childrenById = remember(children) { children.associateBy { it.id } }
    val latestByTask = remember(completions) {
        completions.groupBy { it.taskId }.mapValues { e ->
            e.value.maxWithOrNull(compareBy<TaskCompletionEntity>({ it.createdAt }, { it.id }))
        }
    }
    val filtered = remember(tasks, tab, nowSec) {
        when (tab) {
            0 -> tasks.filter { it.status == "active" && (it.deadline == null || it.deadline > nowSec) }
            1 -> tasks.filter { it.status == "active" && it.deadline != null && it.deadline <= nowSec }
            else -> tasks.filter { it.status == "completed" }
        }
    }

    fun deleteTask(t: AdhocTaskEntity) {
        deleteTarget = null
        if (!online) {
            actionError = "需要连接服务器才能删除任务"
            return
        }
        if (busyTaskId != null) return
        busyTaskId = t.id
        actionError = null
        scope.launch {
            when (val r = authedCall(graph.api, graph.session) { b, tk -> graph.api.deleteTask(b, tk, t.id) }) {
                is ApiResult.Ok -> graph.sync.triggerSync()
                is ApiResult.HttpError -> actionError = taskError(r, "删除失败")
                is ApiResult.NetError -> actionError = "连不上服务器，删除未执行"
            }
            busyTaskId = null
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = PiggySpace.S20, vertical = PiggySpace.S20),
    ) {
        item {
            PiggyPageHeader(
                title = "任务发布",
                subtitle = "发布任务给小朋友完成",
                trailing = {
                    GradientButton(
                        "发布",
                        { editingTask = null; editorOpen = true },
                        enabled = online && busyTaskId == null,
                        kind = BtnKind.Primary,
                    )
                },
            )
        }

        if (!online) {
            item {
                Spacer(Modifier.height(PiggySpace.S12))
                Bubble("当前离线", "任务可正常查看；发布、编辑、删除需要连接家里的 NAS 后才能操作。")
            }
        }

        item {
            Spacer(Modifier.height(PiggySpace.S12))
            TabRow(listOf("进行中", "已超时", "已完成"), tab, { tab = it })
            Spacer(Modifier.height(PiggySpace.S16))

            actionError?.let {
                Text(it, color = PiggyColors.textOnRed, fontSize = PiggyFontSize.sm, lineHeight = 21.sp,)
                Spacer(Modifier.height(PiggySpace.S8))
            }
        }

        if (filtered.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    EmptyState(
                        icon = when (tab) { 0 -> PiggyIcons.Assignment; 1 -> PiggyIcons.Schedule; else -> PiggyIcons.CheckCircle },
                        title = when (tab) { 0 -> "没有进行中的任务"; 1 -> "没有超时任务"; else -> "还没有完成的任务" },
                        hint = if (tab == 0) "点击右上角发布新任务" else null,
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { t ->
                TaskCard(
                    task = t,
                    child = childrenById[t.userId],
                    completion = latestByTask[t.id],
                    tab = tab,
                    online = online && busyTaskId == null,
                    deleting = busyTaskId == t.id,
                    nowSec = nowSec,
                    onEdit = { editingTask = t; editorOpen = true },
                    onDelete = { deleteTarget = t },
                )
                Spacer(Modifier.height(PiggySpace.S10))
            }
        }
        item { Spacer(Modifier.height(PiggySpace.S80)) }
    }

    deleteTarget?.let { t ->
        PiggyDialog(title = "删除任务", onDismiss = { deleteTarget = null }) {
            Text("确定删除任务「${t.name}」？删除后不可恢复哦", color = PiggyColors.textSecondary, fontSize = PiggyFontSize.sm, lineHeight = 21.sp,)
            Spacer(Modifier.height(PiggySpace.S16))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
                GradientButton("取消", { deleteTarget = null }, Modifier.weight(1f), kind = BtnKind.Ghost)
                GradientButton("确定", { deleteTask(t) }, Modifier.weight(1f), kind = BtnKind.Danger)
            }
        }
    }

    if (editorOpen) {
        TaskEditorDialog(
            graph = graph,
            task = editingTask,
            children = children,
            online = online,
            onDismiss = { editorOpen = false; editingTask = null },
            onSaved = {
                editorOpen = false
                editingTask = null
                actionError = null
                graph.sync.triggerSync()
            },
        )
    }
}

@Composable
private fun Bubble(title: String, text: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PiggyRadius.sm))
            .background(PiggyColors.accentYellow.copy(alpha = 0.18f), RoundedCornerShape(PiggyRadius.sm))
            .border(1.dp, PiggyColors.accentYellow.copy(alpha = 0.6f), RoundedCornerShape(PiggyRadius.sm))
            .padding(horizontal = PiggySpace.S12, vertical = PiggySpace.S8),
    ) {
        Text(title, color = PiggyColors.textOnYellow, fontSize = PiggyFontSize.sm, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(PiggySpace.S2))
        Text(text, color = PiggyColors.textSecondary, fontSize = PiggyFontSize.xs, lineHeight = 18.sp,)
    }
}

@Composable
private fun TaskCard(
    task: AdhocTaskEntity,
    child: UserEntity?,
    completion: TaskCompletionEntity?,
    tab: Int,
    online: Boolean,
    deleting: Boolean,
    nowSec: Long,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val completionStatus = completion?.status
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        // 头部：小朋友头像+名字 / 状态 / 奖励分值
        Row(verticalAlignment = Alignment.CenterVertically) {
            ZodiacAvatar(child?.avatar, size = 32.dp)
            Spacer(Modifier.width(PiggySpace.S8))
            Text(
                child?.name ?: "小朋友 #${task.userId}",
                color = PiggyColors.textPrimary,
                fontSize = PiggyFontSize.sm,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(PiggySpace.S8))
            when {
                tab == 2 -> StatusBadge("completed", "已完成")
                tab == 1 -> StatusBadge("rejected", "已超时")
                completionStatus == "pending" -> StatusBadge("pending", "待审核")
                completionStatus == "rejected" -> StatusBadge("rejected", "被拒绝")
                else -> StatusBadge("active", "进行中")
            }
            Spacer(Modifier.weight(1f))
            PointsTag(task.points)
        }

        Spacer(Modifier.height(PiggySpace.S10))

        // 分类胶囊 + 任务名
        Row(verticalAlignment = Alignment.CenterVertically) {
            val pill = RoundedCornerShape(percent = 50)
            Row(
                modifier = Modifier
                    .clip(pill)
                    .background(PiggyColors.glassBg, pill)
                    .border(1.dp, PiggyColors.glassBorder, pill)
                    .padding(horizontal = PiggySpace.S8, vertical = PiggySpace.S4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PiggyIcon(categoryIcon(task.category), size = 14.dp, tint = PiggyColors.textSecondary)
                Spacer(Modifier.width(PiggySpace.S4))
                Text(
                    task.category ?: "其他",
                    color = PiggyColors.textSecondary,
                    fontSize = PiggyFontSize.xs,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.width(PiggySpace.S8))
            Text(
                task.name,
                color = PiggyColors.textPrimary,
                fontSize = PiggyFontSize.lg,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
        }

        task.description?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(PiggySpace.S6))
            Text(it, color = PiggyColors.textSecondary, fontSize = PiggyFontSize.sm, lineHeight = 20.sp)
        }

        Spacer(Modifier.height(PiggySpace.S8))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PiggyIcon(PiggyIcons.Calendar, size = 14.dp, tint = PiggyColors.textMuted)
            Spacer(Modifier.width(PiggySpace.S4))
            Text(fmtDeadline(task.deadline, nowSec), color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs)
        }

        if (completionStatus == "rejected" && tab != 2) {
            Spacer(Modifier.height(PiggySpace.S8))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(PiggyRadius.sm))
                    .background(PiggyColors.danger.copy(alpha = 0.12f), RoundedCornerShape(PiggyRadius.sm))
                    .padding(horizontal = PiggySpace.S10, vertical = PiggySpace.S6),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PiggyIcon(PiggyIcons.Assignment, size = 14.dp, tint = PiggyColors.textOnRed)
                    Spacer(Modifier.width(PiggySpace.S4))
                    Text("上次未通过，小朋友可重新提交", color = PiggyColors.textOnRed, fontSize = PiggyFontSize.xs, lineHeight = 18.sp)
                }
            }
        }

        if (tab != 2) {
            Spacer(Modifier.height(PiggySpace.S10))
            Row(horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8), verticalAlignment = Alignment.CenterVertically) {
                TaskSmallButton(if (deleting) "删除中…" else "编辑", enabled = online && !deleting, onClick = onEdit)
                TaskSmallButton("删除", enabled = online && !deleting, danger = true, onClick = onDelete)
            }
        } else {
            Spacer(Modifier.height(PiggySpace.S8))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PiggyIcon(PiggyIcons.Celebration, size = 16.dp, tint = PiggyColors.textOnMint)
                Spacer(Modifier.width(PiggySpace.S6))
                Text("已于 ${fmtRelativeTime(task.completedAt)} 完成", color = PiggyColors.textOnMint, fontSize = PiggyFontSize.sm, lineHeight = 21.sp)
            }
        }
    }
}

@Composable
private fun PointsTag(points: Int) {
    val pill = RoundedCornerShape(PiggyRadius.lg)
    Row(
        modifier = Modifier
            .clip(pill)
            .background(PiggyColors.accentYellow.copy(alpha = 0.22f), pill)
            .border(1.dp, PiggyColors.accentYellow.copy(alpha = 0.55f), pill)
            .padding(horizontal = PiggySpace.S10, vertical = PiggySpace.S4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("+$points", color = PiggyColors.textOnYellow, fontSize = PiggyFontSize.md, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(2.dp))
        Text("分", color = PiggyColors.textOnYellow, fontSize = PiggyFontSize.xs)
    }
}

@Composable
private fun TaskSmallButton(text: String, enabled: Boolean, danger: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(PiggyRadius.sm)
    Box(
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(PiggyColors.glassBg, shape)
            .border(1.dp, PiggyColors.glassBorder, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = PiggySpace.S12, vertical = PiggySpace.S6),
    ) {
        Text(
            text,
            color = if (danger) PiggyColors.textOnRed else PiggyColors.textSecondary,
            fontSize = PiggyFontSize.sm,
            fontWeight = FontWeight.Medium,
        )
    }
}

// ── 发布 / 编辑任务弹窗 ─────────────────────────────────────────────

@Composable
private fun TaskEditorDialog(
    graph: AppGraph,
    task: AdhocTaskEntity?,
    children: List<UserEntity>,
    online: Boolean,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val isEdit = task != null

    var name by remember { mutableStateOf(task?.name ?: "") }
    var description by remember { mutableStateOf(task?.description ?: "") }
    var category by remember { mutableStateOf(task?.category?.takeIf { it in TASK_CATEGORIES } ?: "其他") }
    var pointsText by remember { mutableStateOf((task?.points ?: 10).toString()) }
    var assigneeIds by remember { mutableStateOf(if (task != null) setOf(task.userId) else emptySet<Int>()) }
    val initialDeadline = remember { task?.deadline?.let { deadlineParts(it) } }
    var deadlineEnabled by remember { mutableStateOf(initialDeadline != null) }
    var deadlineDate by remember { mutableStateOf(initialDeadline?.first ?: todayStr()) }
    var deadlineTime by remember { mutableStateOf(initialDeadline?.second ?: "22:00") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun save() {
        if (saving) return
        if (!online) {
            error = "需要连接服务器才能发布/编辑任务"
            return
        }
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            error = "请输入任务名称"
            return
        }
        if (!isEdit && assigneeIds.isEmpty()) {
            error = "请至少选择一个小朋友"
            return
        }
        val pts = pointsText.trim().toIntOrNull()
        if (pts == null || pts <= 0 || pts > 999) {
            error = "奖励积分需为 1–999 的整数"
            return
        }
        val deadlineSec = if (deadlineEnabled) parseDeadlineSec(deadlineDate, deadlineTime) else null
        if (deadlineEnabled && deadlineSec == null) {
            error = "截止时间格式不对（日期 YYYY-MM-DD，时间 HH:mm）"
            return
        }
        val desc = description.trim()
        saving = true
        error = null
        val payload = JSONObject().put("name", trimmedName).put("category", category).put("points", pts)
        scope.launch {
            val result: ApiResult<JSONObject> = if (isEdit) {
                payload.put("description", if (desc.isEmpty()) JSONObject.NULL else desc)
                payload.put("deadline", if (deadlineSec != null) deadlineSec else JSONObject.NULL)
                val id = task!!.id
                authedCall(graph.api, graph.session) { b, t -> graph.api.updateTask(b, t, id, payload) }
            } else {
                if (desc.isNotEmpty()) payload.put("description", desc)
                if (deadlineSec != null) payload.put("deadline", deadlineSec)
                payload.put("assigneeIds", JSONArray(assigneeIds.toList()))
                authedCall(graph.api, graph.session) { b, t -> graph.api.createTask(b, t, payload) }
            }
            saving = false
            when (result) {
                is ApiResult.Ok -> onSaved()
                is ApiResult.HttpError -> error = taskError(result, if (isEdit) "保存失败" else "发布失败")
                is ApiResult.NetError -> error = "连不上服务器，请回家连上 NAS 后再试"
            }
        }
    }

    PiggyDialog(title = if (isEdit) "编辑任务" else "任务发布", onDismiss = onDismiss) {
        if (isEdit) {
            val childName = children.firstOrNull { it.id == task!!.userId }?.name ?: "#${task!!.userId}"
            Text("小朋友：$childName", color = PiggyColors.textSecondary, fontSize = PiggyFontSize.sm, lineHeight = 21.sp)
            Spacer(Modifier.height(PiggySpace.S14))
        } else {
            FieldLabel("选择小朋友（可多选，每人生成一条任务）")
            Spacer(Modifier.height(PiggySpace.S8))
            if (children.isEmpty()) {
                HintText("还没有小朋友，先去总览页创建")
            } else {
                ChildGrid(
                    children = children,
                    selected = assigneeIds,
                    onToggle = { id ->
                        assigneeIds = if (id in assigneeIds) assigneeIds - id else assigneeIds + id
                        error = null
                    },
                )
            }
            Spacer(Modifier.height(PiggySpace.S14))
        }

        FieldLabel("任务名称")
        Spacer(Modifier.height(PiggySpace.S6))
        PiggyTextField(
            value = name,
            onValueChange = { if (it.length <= 50) { name = it; error = null } },
            placeholder = "如：整理书桌",
        )

        Spacer(Modifier.height(PiggySpace.S14))
        FieldLabel("分类")
        Spacer(Modifier.height(PiggySpace.S6))
        CategoryChips(selected = category, onSelect = { category = it })

        Spacer(Modifier.height(PiggySpace.S14))
        FieldLabel("任务描述（可选）")
        Spacer(Modifier.height(PiggySpace.S6))
        TaskTextArea(value = description, onValueChange = { description = it }, placeholder = "任务详情…")

        Spacer(Modifier.height(PiggySpace.S14))
        FieldLabel("奖励积分")
        Spacer(Modifier.height(PiggySpace.S6))
        PiggyTextField(
            value = pointsText,
            onValueChange = { s -> pointsText = s.filter { it.isDigit() }.take(3); error = null },
            placeholder = "10",
            keyboardType = KeyboardType.Number,
        )

        Spacer(Modifier.height(PiggySpace.S14))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(PiggyRadius.xs))
                .clickable { deadlineEnabled = !deadlineEnabled; error = null }
                .padding(vertical = PiggySpace.S2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CheckMark(checked = deadlineEnabled)
            Spacer(Modifier.width(PiggySpace.S8))
            Text("截止时间", color = PiggyColors.textSecondary, fontSize = PiggyFontSize.sm, fontWeight = FontWeight.Medium)
        }
        if (deadlineEnabled) {
            Spacer(Modifier.height(PiggySpace.S8))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
                PiggyDateField(
                    value = deadlineDate,
                    onValueChange = { deadlineDate = it; error = null },
                    modifier = Modifier.weight(1.4f),
                    label = "截止日期",
                    placeholder = "点击选择日期",
                )
                PiggyTimeField(
                    value = deadlineTime,
                    onValueChange = { deadlineTime = it; error = null },
                    modifier = Modifier.weight(1f),
                    label = "截止时间",
                    placeholder = "点击选择时间",
                )
            }
            Spacer(Modifier.height(PiggySpace.S4))
            HintText("超时后任务会显示「已超时」，但仍可提交完成申请")
        }

        error?.let {
            Spacer(Modifier.height(PiggySpace.S10))
            Text(it, color = PiggyColors.textOnRed, fontSize = PiggyFontSize.sm, lineHeight = 21.sp,)
        }

        Spacer(Modifier.height(PiggySpace.S16))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
            GradientButton("取消", onDismiss, Modifier.weight(1f), enabled = !saving, kind = BtnKind.Ghost)
            GradientButton(
                if (saving) "保存中…" else if (isEdit) "保存" else "发布",
                { save() },
                Modifier.weight(1f),
                enabled = !saving,
                kind = BtnKind.Primary,
            )
        }
    }
}

@Composable
private fun ChildGrid(children: List<UserEntity>, selected: Set<Int>, onToggle: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
        children.chunked(4).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S6)) {
                row.forEach { c ->
                    val active = c.id in selected
                    val shape = RoundedCornerShape(PiggyRadius.md)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(shape)
                            .background(if (active) PiggyColors.accentYellow.copy(alpha = 0.15f) else PiggyColors.glassBg, shape)
                            .border(
                                width = if (active) 2.dp else 1.dp,
                                color = if (active) PiggyColors.accentYellow else PiggyColors.glassBorder,
                                shape = shape,
                            )
                            .clickable { onToggle(c.id) }
                            .padding(vertical = PiggySpace.S8, horizontal = PiggySpace.S4),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            ZodiacAvatar(c.avatar, size = 44.dp)
                            Spacer(Modifier.height(PiggySpace.S4))
                            Text(
                                c.name,
                                color = PiggyColors.textPrimary,
                                fontSize = PiggyFontSize.xs,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (active) {
                            PiggyIcon(
                                PiggyIcons.CheckCircle,
                                contentDescription = "已选中",
                                size = 18.dp,
                                tint = PiggyColors.textOnYellow,
                                modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = PiggySpace.S4),
                            )
                        }
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun CategoryChips(selected: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(PiggySpace.S6)) {
        TASK_CATEGORIES.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(PiggySpace.S6)) {
                row.forEach { c ->
                    val active = c == selected
                    val pill = RoundedCornerShape(percent = 50)
                    Row(
                        modifier = Modifier
                            .clip(pill)
                            .background(if (active) PiggyColors.accentYellow.copy(alpha = 0.25f) else PiggyColors.glassBg, pill)
                            .border(1.dp, if (active) PiggyColors.accentYellow else PiggyColors.glassBorder, pill)
                            .clickable { onSelect(c) }
                            .padding(horizontal = PiggySpace.S12, vertical = PiggySpace.S6),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PiggyIcon(
                            categoryIcon(c),
                            size = 16.dp,
                            tint = if (active) PiggyColors.textPrimary else PiggyColors.textSecondary,
                        )
                        Spacer(Modifier.width(PiggySpace.S4))
                        Text(
                            c,
                            color = if (active) PiggyColors.textPrimary else PiggyColors.textSecondary,
                            fontSize = PiggyFontSize.sm,
                            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckMark(checked: Boolean) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .width(20.dp)
            .height(20.dp)
            .clip(shape)
            .background(if (checked) PiggyColors.accentOrange else PiggyColors.glassBg, shape)
            .border(1.dp, if (checked) PiggyColors.accentOrange else PiggyColors.glassBorder, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            PiggyIcon(PiggyIcons.Check, size = 14.dp, tint = PiggyColors.white)
        }
    }
}

@Composable
private fun TaskTextArea(value: String, onValueChange: (String) -> Unit, placeholder: String) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= 200) onValueChange(it) },
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, color = PiggyColors.textMuted, fontSize = PiggyFontSize.md) },
        minLines = 2,
        maxLines = 4,
        shape = RoundedCornerShape(PiggyRadius.sm),
        textStyle = TextStyle(fontSize = PiggyFontSize.md, color = PiggyColors.textPrimary),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = PiggyColors.accentOrange,
            unfocusedBorderColor = PiggyColors.glassBorder,
            cursorColor = PiggyColors.textOnOrange,
            focusedContainerColor = PiggyColors.glassBg,
            unfocusedContainerColor = PiggyColors.glassBg,
        ),
    )
}
