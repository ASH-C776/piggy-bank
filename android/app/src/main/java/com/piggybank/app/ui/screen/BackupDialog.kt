package com.piggybank.app.ui.screen

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piggybank.app.AppGraph
import com.piggybank.app.data.remote.ApiResult
import com.piggybank.app.data.remote.authedCall
import com.piggybank.app.data.session.Session
import com.piggybank.app.data.sync.ConnState
import com.piggybank.app.ui.components.BtnKind
import com.piggybank.app.ui.components.GradientButton
import com.piggybank.app.ui.components.PiggyIcon
import com.piggybank.app.ui.components.PiggyIcons
import com.piggybank.app.ui.components.PiggyTextField
import com.piggybank.app.ui.components.PiggyTimeField
import com.piggybank.app.ui.components.PillSwitch
import com.piggybank.app.ui.theme.PiggyColors
import com.piggybank.app.ui.theme.PiggyFontSize
import com.piggybank.app.ui.theme.PiggyRadius
import com.piggybank.app.ui.theme.PiggySpace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 备份与恢复弹窗（仅家长，对齐 Web 端 BackupModal.vue）。
 *
 * 约束：备份/恢复直接读写 NAS 上的数据库，**必须连接服务器才能操作**——
 * 未连上服务器时只显示离线说明与「重新检测」，不发任何请求、不展示过期列表；
 * 连上后每个动作执行前仍以在线状态为准，失败统一给出可读提示。
 *
 * 能力对齐 Web：状态卡（上次备份/自动备份/占用）、立即备份、备份并下载、
 * 备份列表（下载 / 恢复 / 删除）、自动备份设置（开关/时间/保留份数）、
 * 选择 .db 文件上传恢复、恢复前输入家长密码二次确认。
 * 下载保存到手机「下载/PiggyBank/」；恢复成功后触发一次全量同步（换库后本地镜像作废）。
 */

private const val MAX_UPLOAD_BYTES = 64 * 1024 * 1024
private val TIME_RE = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")
private val KEEP_OPTIONS = listOf(3, 7, 14, 30)

private data class BackupInfo(val name: String, val size: Long, val createdAt: Long, val source: String)
private data class BackupSettings(val autoEnabled: Boolean, val autoTime: String, val keep: Int)
private data class BackupStatus(val lastBackupAt: Long?, val lastAutoBackupAt: Long?, val count: Int, val totalSize: Long)
private class PickedFile(val name: String, val size: Long, val bytes: ByteArray)
private class RestoreTarget(val label: String, val serverName: String?, val bytes: ByteArray?)

private fun backupTime(ms: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(ms))

private fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.2f MB", bytes / 1024.0 / 1024.0)
}

private fun sourceLabel(source: String): String = when (source) {
    "manual" -> "手动"
    "auto" -> "自动"
    "pre-restore" -> "恢复前"
    else -> source
}

private fun parseBackupInfo(o: JSONObject): BackupInfo = BackupInfo(
    name = o.optString("name"),
    size = o.optLong("size", 0),
    createdAt = o.optLong("createdAt", 0),
    source = o.optString("source", "manual"),
)

private fun parseBackupSettings(o: JSONObject): BackupSettings {
    val keep = o.optInt("keep", 7).let { if (it in 1..30) it else 7 }
    val time = o.optString("autoTime", "03:00").let { if (TIME_RE.matches(it)) it else "03:00" }
    return BackupSettings(o.optBoolean("autoEnabled", true), time, keep)
}

private fun parseBackupStatus(o: JSONObject): BackupStatus {
    fun optMs(key: String): Long? =
        if (!o.has(key) || o.isNull(key)) null else o.optLong(key).takeIf { it > 0 }
    return BackupStatus(
        lastBackupAt = optMs("lastBackupAt"),
        lastAutoBackupAt = optMs("lastAutoBackupAt"),
        count = o.optInt("count", 0),
        totalSize = o.optLong("totalSize", 0),
    )
}

@Composable
fun BackupDialog(
    graph: AppGraph,
    session: Session,
    conn: ConnState,
    onDismiss: () -> Unit,
    onWake: () -> Unit,
    onRestored: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val online = conn is ConnState.Online

    // ── 硬约束：没连上服务器就不给用（连列表都不拉，避免展示过期状态）──────
    if (!online) {
        PiggyDialog(title = "备份与恢复", onDismiss = onDismiss) {
            BackupOfflineContent(conn, onWake, onDismiss)
        }
        return
    }

    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var backups by remember { mutableStateOf(listOf<BackupInfo>()) }
    var settings by remember { mutableStateOf(BackupSettings(true, "03:00", 7)) }
    var status by remember { mutableStateOf<BackupStatus?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }

    var autoEnabled by remember { mutableStateOf(true) }
    var timeText by remember { mutableStateOf("03:00") }
    var keep by remember { mutableStateOf(7) }

    var picked by remember { mutableStateOf<PickedFile?>(null) }
    var deleteTarget by remember { mutableStateOf<BackupInfo?>(null) }
    var restoreTarget by remember { mutableStateOf<RestoreTarget?>(null) }
    var restorePassword by remember { mutableStateOf("") }
    var restoreError by remember { mutableStateOf<String?>(null) }
    var restoring by remember { mutableStateOf(false) }

    suspend fun reload() {
        when (val r = authedCall(graph.api, graph.session) { b, t -> graph.api.backups(b, t) }) {
            is ApiResult.Ok -> {
                val data = r.data
                val arr = data.optJSONArray("backups") ?: JSONArray()
                backups = (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(::parseBackupInfo) }
                data.optJSONObject("settings")?.let { s ->
                    val parsed = parseBackupSettings(s)
                    settings = parsed
                    autoEnabled = parsed.autoEnabled
                    timeText = parsed.autoTime
                    keep = parsed.keep
                }
                data.optJSONObject("status")?.let { status = parseBackupStatus(it) }
                loadError = null
            }
            is ApiResult.HttpError -> loadError = when (r.status) {
                403 -> "仅家长账号可以使用备份与恢复"
                404 -> "服务端版本过旧，不支持备份接口"
                else -> r.message ?: "加载备份列表失败（${r.status}）"
            }
            is ApiResult.NetError -> loadError = "连不上服务器，请确认手机已连上家里 Wi-Fi"
        }
        loading = false
    }

    LaunchedEffect(session.token) { reload() }

    // ── 下载保存到手机（下载/PiggyBank/）────────────────────────────
    suspend fun saveBackupFile(name: String): Pair<Boolean, String> {
        return when (val r = authedCall(graph.api, graph.session) { b, t -> graph.api.downloadBackup(b, t, name) }) {
            is ApiResult.Ok -> runCatching {
                val path = withContext(Dispatchers.IO) { saveBackupToDownloads(context, name, r.data) }
                true to path
            }.getOrElse { false to (it.message ?: "保存文件失败") }
            is ApiResult.HttpError -> false to (r.message ?: "下载失败（${r.status}）")
            is ApiResult.NetError -> false to "连不上服务器，下载失败"
        }
    }

    fun createBackup(download: Boolean) {
        if (busy != null) return
        busy = if (download) "create-download" else "create"
        error = null
        info = null
        scope.launch {
            when (val r = authedCall(graph.api, graph.session) { b, t -> graph.api.createBackup(b, t) }) {
                is ApiResult.Ok -> {
                    val created = r.data.optJSONObject("backup")?.let(::parseBackupInfo)
                    if (download && created != null) {
                        val (ok, msg) = saveBackupFile(created.name)
                        if (ok) info = "备份成功，已保存到 $msg" else error = "备份成功，但$msg"
                    } else {
                        info = "备份成功"
                    }
                    reload()
                }
                is ApiResult.HttpError -> error = "备份失败：${r.message ?: r.error ?: r.status}"
                is ApiResult.NetError -> error = "连不上服务器，备份未执行"
            }
            busy = null
        }
    }

    fun downloadBackup(b: BackupInfo) {
        if (busy != null) return
        busy = "download:${b.name}"
        error = null
        info = null
        scope.launch {
            val (ok, msg) = saveBackupFile(b.name)
            if (ok) info = "已保存到 $msg" else error = msg
            busy = null
        }
    }

    fun doDelete() {
        val target = deleteTarget ?: return
        deleteTarget = null
        if (busy != null) return
        busy = "delete:${target.name}"
        error = null
        info = null
        scope.launch {
            when (val r = authedCall(graph.api, graph.session) { b, t -> graph.api.deleteBackup(b, t, target.name) }) {
                is ApiResult.Ok -> {
                    info = "已删除备份"
                    reload()
                }
                is ApiResult.HttpError -> error = r.message ?: "删除失败（${r.status}）"
                is ApiResult.NetError -> error = "连不上服务器，删除未执行"
            }
            busy = null
        }
    }

    fun saveSettings() {
        if (busy != null) return
        val t = timeText.trim()
        if (!TIME_RE.matches(t)) {
            error = "自动备份时间格式须为 HH:mm（如 03:00）"
            info = null
            return
        }
        busy = "save-settings"
        error = null
        info = null
        scope.launch {
            when (val r = authedCall(graph.api, graph.session) { b, tk -> graph.api.saveBackupSettings(b, tk, autoEnabled, t, keep) }) {
                is ApiResult.Ok -> {
                    r.data.optJSONObject("settings")?.let { s ->
                        val parsed = parseBackupSettings(s)
                        settings = parsed
                        autoEnabled = parsed.autoEnabled
                        timeText = parsed.autoTime
                        keep = parsed.keep
                    }
                    info = "自动备份设置已保存"
                    reload()
                }
                is ApiResult.HttpError -> error = r.message ?: "保存失败（${r.status}）"
                is ApiResult.NetError -> error = "连不上服务器，设置未保存"
            }
            busy = null
        }
    }

    fun doRestore() {
        val target = restoreTarget ?: return
        if (restorePassword.isEmpty()) {
            restoreError = "请输入家长密码"
            return
        }
        if (restoring) return
        restoring = true
        restoreError = null
        scope.launch {
            val body = JSONObject().put("password", restorePassword)
            if (target.serverName != null) {
                body.put("name", target.serverName)
            } else {
                body.put("data", Base64.encodeToString(target.bytes ?: ByteArray(0), Base64.NO_WRAP))
            }
            when (val r = authedCall(graph.api, graph.session) { b, t -> graph.api.restoreBackup(b, t, body) }) {
                is ApiResult.Ok -> {
                    restoring = false
                    restoreTarget = null
                    restorePassword = ""
                    onRestored()
                }
                is ApiResult.HttpError -> restoreError = when (r.error) {
                    "wrong_password" -> "家长密码不正确"
                    "restore_failed", "invalid_file", "invalid_name", "not_found" -> r.message ?: "恢复失败"
                    else -> r.message ?: "恢复失败（${r.status}）"
                }
                is ApiResult.NetError -> restoreError = "连不上服务器，恢复未执行"
            }
            restoring = false
        }
    }

    // ── 选择 .db 备份文件（SAF，不申请存储权限）─────────────────────
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                error = null
                info = null
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        var name = "backup.db"
                        var declaredSize = -1L
                        context.contentResolver.query(
                            uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null,
                        )?.use { c ->
                            if (c.moveToFirst()) {
                                val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                                if (ni >= 0) c.getString(ni)?.takeIf { it.isNotBlank() }?.let { name = it }
                                val si = c.getColumnIndex(OpenableColumns.SIZE)
                                if (si >= 0 && !c.isNull(si)) declaredSize = c.getLong(si)
                            }
                        }
                        if (declaredSize > MAX_UPLOAD_BYTES) throw IllegalStateException("文件过大（上限 64MB）")
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: throw IllegalStateException("无法读取文件")
                        if (bytes.isEmpty()) throw IllegalStateException("文件为空")
                        if (bytes.size > MAX_UPLOAD_BYTES) throw IllegalStateException("文件过大（上限 64MB）")
                        PickedFile(name, bytes.size.toLong(), bytes)
                    }
                }
                result.fold(
                    onSuccess = { picked = it; info = "已选择：${it.name}（${formatSize(it.size)}）" },
                    onFailure = { error = it.message ?: "读取文件失败" },
                )
            }
        }
    }

    PiggyDialog(title = "备份与恢复", onDismiss = onDismiss) {
        when {
            loading -> {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = PiggySpace.S24), contentAlignment = Alignment.Center) {
                    Text("加载中…", color = PiggyColors.textMuted, fontSize = PiggyFontSize.sm)
                }
            }
            loadError != null -> {
                Text(loadError ?: "", color = PiggyColors.textOnRed, fontSize = PiggyFontSize.sm)
                Spacer(Modifier.height(PiggySpace.S16))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
                    GradientButton("重新加载", {
                        loading = true
                        scope.launch { reload() }
                    }, Modifier.weight(1f), kind = BtnKind.Primary)
                    GradientButton("关闭", onDismiss, Modifier.weight(1f), kind = BtnKind.Ghost)
                }
            }
            else -> Column(modifier = Modifier.fillMaxWidth()) {
                BackupStatusCard(status, settings)
                Spacer(Modifier.height(PiggySpace.S12))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
                    GradientButton(
                        if (busy == "create" || busy == "create-download") "备份中…" else "立即备份",
                        { createBackup(download = false) },
                        Modifier.weight(1f),
                        enabled = busy == null,
                        kind = BtnKind.Primary,
                    )
                    GradientButton(
                        "备份并下载",
                        { createBackup(download = true) },
                        Modifier.weight(1f),
                        enabled = busy == null,
                        kind = BtnKind.Ghost,
                    )
                }
                Spacer(Modifier.height(PiggySpace.S4))
                HintText("备份只存 NAS；下载到手机才是异机保险")

                info?.let {
                    Spacer(Modifier.height(PiggySpace.S8))
                    Text(it, color = PiggyColors.textOnMint, fontSize = PiggyFontSize.sm, lineHeight = 21.sp,)
                }
                error?.let {
                    Spacer(Modifier.height(PiggySpace.S8))
                    Text(it, color = PiggyColors.textOnRed, fontSize = PiggyFontSize.sm, lineHeight = 21.sp,)
                }

                Spacer(Modifier.height(PiggySpace.S16))
                BackupSectionTitle("备份记录")
                Spacer(Modifier.height(PiggySpace.S8))
                if (backups.isEmpty()) {
                    EmptyListState("还没有备份，点上方「立即备份」创建第一份")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(PiggySpace.S6)) {
                        backups.forEach { b ->
                            BackupRow(
                                b = b,
                                busy = busy != null,
                                downloading = busy == "download:${b.name}",
                                onDownload = { downloadBackup(b) },
                                onRestore = {
                                    restoreTarget = RestoreTarget("${backupTime(b.createdAt)} 的备份", b.name, null)
                                    restorePassword = ""
                                    restoreError = null
                                },
                                onDelete = { deleteTarget = b },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(PiggySpace.S16))
                BackupSectionTitle("自动备份")
                Spacer(Modifier.height(PiggySpace.S8))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("开启自动备份", color = PiggyColors.textPrimary, fontSize = PiggyFontSize.sm, modifier = Modifier.weight(1f))
                    Switch(
                        checked = autoEnabled,
                        onCheckedChange = { autoEnabled = it; error = null },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = PiggyColors.white,
                            checkedTrackColor = PiggyColors.accentOrange,
                            uncheckedThumbColor = PiggyColors.white,
                            uncheckedTrackColor = PiggyColors.glassBorder,
                            uncheckedBorderColor = PiggyColors.glassBorder,
                        ),
                    )
                }
                Spacer(Modifier.height(PiggySpace.S8))
                Column(modifier = Modifier.alpha(if (autoEnabled) 1f else 0.5f)) {
                    PiggyTimeField(
                        value = timeText,
                        onValueChange = { timeText = it; error = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = "每天备份时间",
                        placeholder = "点击选择时间",
                        enabled = autoEnabled,
                    )
                    Spacer(Modifier.height(PiggySpace.S8))
                    HintText("保留份数（超出后自动删除最旧的常规备份，恢复前留底不参与轮转）")
                    Spacer(Modifier.height(PiggySpace.S6))
                    val keepIdx = KEEP_OPTIONS.indexOf(keep).let { if (it >= 0) it else 1 }
                    PillSwitch(
                        options = KEEP_OPTIONS.map { "$it 份" },
                        selectedIndex = keepIdx,
                        onSelect = { keep = KEEP_OPTIONS[it]; error = null },
                    )
                }
                Spacer(Modifier.height(PiggySpace.S10))
                GradientButton(
                    if (busy == "save-settings") "保存中…" else "保存设置",
                    { saveSettings() },
                    Modifier.fillMaxWidth(),
                    enabled = busy == null,
                    kind = BtnKind.Ghost,
                )

                Spacer(Modifier.height(PiggySpace.S16))
                BackupSectionTitle("从文件恢复")
                Spacer(Modifier.height(PiggySpace.S8))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(PiggyRadius.md))
                        .background(PiggyColors.glassBg, RoundedCornerShape(PiggyRadius.md))
                        .border(1.dp, PiggyColors.glassBorder, RoundedCornerShape(PiggyRadius.md))
                        .padding(PiggySpace.S12),
                ) {
                    HintText("选择此前下载到手机的 .db 备份文件，覆盖当前全部数据（覆盖前会自动留底）。")
                    Spacer(Modifier.height(PiggySpace.S10))
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        GradientButton("选择 .db 文件", { filePicker.launch(arrayOf("*/*")) }, kind = BtnKind.Ghost)
                        Spacer(Modifier.width(PiggySpace.S8))
                        Text(
                            picked?.let { "${it.name}（${formatSize(it.size)}）" } ?: "未选择文件",
                            color = PiggyColors.textSecondary,
                            fontSize = PiggyFontSize.xs,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(PiggySpace.S10))
                    GradientButton(
                        "上传并恢复",
                        {
                            val p = picked ?: return@GradientButton
                            restoreTarget = RestoreTarget("文件「${p.name}」", null, p.bytes)
                            restorePassword = ""
                            restoreError = null
                        },
                        Modifier.fillMaxWidth(),
                        enabled = picked != null && busy == null && !restoring,
                        kind = BtnKind.Danger,
                    )
                }

                Spacer(Modifier.height(PiggySpace.S16))
                GradientButton("关闭", onDismiss, Modifier.fillMaxWidth(), kind = BtnKind.Ghost)
            }
        }
    }

    // ── 删除确认 ──────────────────────────────────────────────────
    deleteTarget?.let { target ->
        PiggyDialog(title = "删除这份备份？", onDismiss = { deleteTarget = null }) {
            Text(
                "「${backupTime(target.createdAt)}」的备份将被删除，无法恢复。",
                color = PiggyColors.textSecondary,
                fontSize = PiggyFontSize.sm, lineHeight = 21.sp,
            )
            Spacer(Modifier.height(PiggySpace.S16))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
                GradientButton("取消", { deleteTarget = null }, Modifier.weight(1f), kind = BtnKind.Ghost)
                GradientButton("删除", { doDelete() }, Modifier.weight(1f), kind = BtnKind.Danger)
            }
        }
    }

    // ── 恢复确认（破坏性操作：输入家长密码）──────────────────────────
    restoreTarget?.let { target ->
        PiggyDialog(title = "确认恢复数据？", onDismiss = { if (!restoring) restoreTarget = null }) {
            Text(
                buildAnnotatedString {
                    append("将用 ")
                    withStyle(SpanStyle(color = PiggyColors.textOnRed, fontWeight = FontWeight.SemiBold)) { append(target.label) }
                    append(" 覆盖当前全部数据。恢复前会自动留存当前库，但仍然请谨慎操作。")
                },
                color = PiggyColors.textSecondary,
                fontSize = PiggyFontSize.sm,
                lineHeight = 22.sp,
            )
            Spacer(Modifier.height(PiggySpace.S14))
            FieldLabel("家长密码（二次确认）")
            Spacer(Modifier.height(PiggySpace.S6))
            PiggyTextField(
                value = restorePassword,
                onValueChange = { restorePassword = it; restoreError = null },
                placeholder = "请输入当前登录家长的密码",
                isPassword = true,
            )
            restoreError?.let {
                Spacer(Modifier.height(PiggySpace.S8))
                Text(it, color = PiggyColors.textOnRed, fontSize = PiggyFontSize.sm, lineHeight = 21.sp,)
            }
            Spacer(Modifier.height(PiggySpace.S16))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
                GradientButton("取消", { if (!restoring) restoreTarget = null }, Modifier.weight(1f), enabled = !restoring, kind = BtnKind.Ghost)
                GradientButton(
                    if (restoring) "恢复中…" else "确认恢复",
                    { doRestore() },
                    Modifier.weight(1f),
                    enabled = !restoring,
                    kind = BtnKind.Danger,
                )
            }
        }
    }
}

// ── 离线约束提示 ──────────────────────────────────────────────────

@Composable
private fun BackupOfflineContent(conn: ConnState, onWake: () -> Unit, onDismiss: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        PiggyIcon(PiggyIcons.CloudOff, size = 48.dp, tint = PiggyColors.accentOrange)
        Spacer(Modifier.height(PiggySpace.S12))
        Text("需要连接服务器", color = PiggyColors.textPrimary, fontSize = PiggyFontSize.lg, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(PiggySpace.S8))
        Text(
            when (conn) {
                is ConnState.Checking, ConnState.Idle -> "正在检测服务器连接…"
                is ConnState.Offline -> "备份与恢复会直接读写 NAS 上的数据库，必须连上家里的服务器才能操作。\n当前连不上服务器（${conn.reason}），回到家连上 Wi-Fi 后再试。"
                is ConnState.Online -> ""
            },
            color = PiggyColors.textSecondary,
            fontSize = PiggyFontSize.sm,
            textAlign = TextAlign.Center,
            lineHeight = 22.sp,
        )
        Spacer(Modifier.height(PiggySpace.S16))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
            GradientButton("重新检测", { onWake() }, Modifier.weight(1f), kind = BtnKind.Primary)
            GradientButton("关闭", onDismiss, Modifier.weight(1f), kind = BtnKind.Ghost)
        }
    }
}

// ── 弹窗内的展示小组件 ─────────────────────────────────────────────

@Composable
private fun BackupStatusCard(status: BackupStatus?, settings: BackupSettings?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PiggyRadius.md))
            .background(PiggyColors.glassBg, RoundedCornerShape(PiggyRadius.md))
            .border(1.dp, PiggyColors.glassBorder, RoundedCornerShape(PiggyRadius.md))
            .padding(PiggySpace.S12),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
            StatusCell(
                label = "上次备份",
                value = status?.lastBackupAt?.let { backupTime(it) } ?: "从未备份",
                warn = status?.lastBackupAt == null,
                modifier = Modifier.weight(1.25f),
            )
            StatusCell(
                label = "自动备份",
                value = if (settings?.autoEnabled == true) "每天 ${settings.autoTime}\n保留 ${settings.keep} 份" else "已关闭",
                modifier = Modifier.weight(1f),
            )
            StatusCell(
                label = "备份占用",
                value = "${formatSize(status?.totalSize ?: 0)}\n${status?.count ?: 0} 份",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StatusCell(label: String, value: String, modifier: Modifier = Modifier, warn: Boolean = false) {
    Column(modifier = modifier) {
        Text(label, color = PiggyColors.textMuted, fontSize = PiggyFontSize.micro)
        Spacer(Modifier.height(2.dp))
        Text(
            value,
            color = if (warn) PiggyColors.textOnRed else PiggyColors.textPrimary,
            fontSize = PiggyFontSize.xs,
            fontWeight = FontWeight.Medium,
            lineHeight = 17.sp,
        )
    }
}

@Composable
private fun BackupSectionTitle(text: String) {
    Text(text, color = PiggyColors.textSecondary, fontSize = PiggyFontSize.sm, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun EmptyListState(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PiggyRadius.md))
            .background(PiggyColors.glassBg, RoundedCornerShape(PiggyRadius.md))
            .padding(PiggySpace.S16),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = PiggyColors.textMuted, fontSize = PiggyFontSize.sm, lineHeight = 21.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun BackupRow(
    b: BackupInfo,
    busy: Boolean,
    downloading: Boolean,
    onDownload: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val shape = RoundedCornerShape(PiggyRadius.sm)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(PiggyColors.glassBg, shape)
            .border(1.dp, PiggyColors.glassBorder, shape)
            .padding(horizontal = PiggySpace.S10, vertical = PiggySpace.S8),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                backupTime(b.createdAt),
                color = PiggyColors.textPrimary,
                fontSize = PiggyFontSize.sm,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            SourceTag(b.source)
            Spacer(Modifier.width(PiggySpace.S8))
            Text(formatSize(b.size), color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs)
        }
        Spacer(Modifier.height(PiggySpace.S4))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S12), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            if (downloading) {
                Text("下载中…", color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs)
            } else {
                OpText("下载", enabled = !busy, onClick = onDownload)
            }
            OpText("恢复", enabled = !busy, onClick = onRestore)
            OpText("删除", enabled = !busy, danger = true, onClick = onDelete)
        }
    }
}

@Composable
private fun SourceTag(source: String) {
    val (bg, fg) = when (source) {
        "auto" -> PiggyColors.accentMint.copy(alpha = 0.25f) to PiggyColors.textOnMint
        "manual" -> PiggyColors.accentYellow.copy(alpha = 0.28f) to PiggyColors.textOnYellow
        "pre-restore" -> Color(0x2E8F77DD) to Color(0xFF3C3489)
        else -> PiggyColors.glassBorder to PiggyColors.textSecondary
    }
    val pill = RoundedCornerShape(percent = 50)
    Box(modifier = Modifier.clip(pill).background(bg, pill).padding(horizontal = PiggySpace.S8, vertical = 2.dp)) {
        Text(sourceLabel(source), color = fg, fontSize = PiggyFontSize.micro, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun OpText(text: String, enabled: Boolean, danger: Boolean = false, onClick: () -> Unit) {
    Text(
        text = text,
        color = when {
            !enabled -> PiggyColors.textMuted
            danger -> PiggyColors.textOnRed
            else -> PiggyColors.textSecondary
        },
        fontSize = PiggyFontSize.xs,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.5f)
            .clip(RoundedCornerShape(PiggyRadius.xs))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = PiggySpace.S4, vertical = 2.dp),
    )
}

// ── 下载落盘 ──────────────────────────────────────────────────────

/** 保存到手机公共下载目录（API 29+ 走 MediaStore，不需要存储权限）；返回给用户看的路径 */
private fun saveBackupToDownloads(context: Context, name: String, bytes: ByteArray): String {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/PiggyBank")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("无法在下载目录创建文件")
        try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: throw IllegalStateException("无法写入下载文件")
            val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
        return "下载/PiggyBank/$name"
    }
    val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
    val dir = File(base, "PiggyBank").apply { if (!exists()) mkdirs() }
    val out = File(dir, name)
    out.writeBytes(bytes)
    return out.absolutePath
}
