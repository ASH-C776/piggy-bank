package com.piggybank.app.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piggybank.app.BuildConfig
import com.piggybank.app.update.UpdateInfo
import com.piggybank.app.ui.components.BtnKind
import com.piggybank.app.ui.components.GradientButton
import com.piggybank.app.ui.theme.PiggyColors
import com.piggybank.app.ui.theme.PiggyFontSize
import com.piggybank.app.ui.theme.PiggyRadius
import com.piggybank.app.ui.theme.PiggySpace

/**
 * 应用内更新弹窗（方案 §4.7 三态）：
 * 1. 默认：「发现新版本」+ 版本号 + 取消 / 更新
 * 2. 下载中：进度条 + 百分比（不可取消关闭）
 * 3. 失败：提示 + 重试 / 取消
 * 复用 PiggyDialog 壳（玻璃卡 + 淡入上移），样式与设置/备份弹窗一致。
 */
@Composable
fun UpdateDialog(
    info: UpdateInfo,
    progress: Int?,
    failed: Boolean,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onRetry: () -> Unit,
) {
    val downloading = progress != null
    PiggyDialog(
        title = if (failed && !downloading) "更新失败" else "发现新版本",
        onDismiss = onDismiss,
    ) {
        Text(
            text = "v${info.versionName}",
            color = PiggyColors.textPrimary,
            fontSize = PiggyFontSize.lg,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(PiggySpace.S4))
        Text(
            text = "当前版本 v${BuildConfig.VERSION_NAME} · 来源 ${if (info.source == "gitee") "Gitee" else "GitHub"}",
            color = PiggyColors.textMuted,
            fontSize = PiggyFontSize.xs, lineHeight = 18.sp,
        )
        Spacer(Modifier.height(PiggySpace.S16))

        when {
            failed && !downloading -> {
                Text(
                    text = "下载失败，请检查网络后重试。",
                    color = PiggyColors.textOnRed,
                    fontSize = PiggyFontSize.sm,
                    lineHeight = 21.sp,
                )
                Spacer(Modifier.height(PiggySpace.S16))
                Row(horizontalArrangement = Arrangement.spacedBy(PiggySpace.S12)) {
                    GradientButton(
                        text = "取消",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        kind = BtnKind.Ghost,
                    )
                    GradientButton(
                        text = "重试",
                        onClick = onRetry,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            downloading -> {
                Text(
                    text = "正在下载 ${progress}%",
                    color = PiggyColors.textSecondary,
                    fontSize = PiggyFontSize.sm, lineHeight = 21.sp,
                )
                Spacer(Modifier.height(PiggySpace.S12))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(PiggyRadius.xs))
                        .background(PiggyColors.glassBgStrong),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth((progress / 100f).coerceIn(0f, 1f))
                            .height(8.dp)
                            .clip(RoundedCornerShape(PiggyRadius.xs))
                            .background(PiggyColors.accentOrange),
                    )
                }
                Spacer(Modifier.height(PiggySpace.S12))
                Text(
                    text = "下载完成后会打开系统安装界面，按提示确认即可。",
                    color = PiggyColors.textMuted,
                    fontSize = PiggyFontSize.xs, lineHeight = 18.sp,
                )
            }
            else -> {
                Text(
                    text = "检测到新版本，下载并安装后即可使用。",
                    color = PiggyColors.textSecondary,
                    fontSize = PiggyFontSize.sm, lineHeight = 21.sp,
                )
                Spacer(Modifier.height(PiggySpace.S16))
                Row(horizontalArrangement = Arrangement.spacedBy(PiggySpace.S12)) {
                    GradientButton(
                        text = "取消",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        kind = BtnKind.Ghost,
                    )
                    GradientButton(
                        text = "更新",
                        onClick = onDownload,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Spacer(Modifier.height(PiggySpace.S4))
    }
}
