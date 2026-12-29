package com.piggybank.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.piggybank.app.ui.theme.PiggyColors
import com.piggybank.app.ui.theme.PiggyFontSize
import com.piggybank.app.ui.theme.PiggyRadius
import com.piggybank.app.ui.theme.PiggySpace
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * 米橘配色的日期选择框（官方 Material3 DatePickerDialog）：
 * - 自绘只读展示框 + 日历图标，整块区域点击都能弹日历（不依赖 TextField 的 clickable，避免点文字时弹不出）；
 * - 选中日期回填 YYYY-MM-DD，数据流与手输时完全一致，调用方无需改解析；
 * - 字符串 ↔ epochMillis 用 UTC 互转，避开本地时区导致「差一天」；
 * - allowClear=true 时显示「清除」，供编辑态生日 / 流水筛选留空使用。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PiggyDateField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "点击选择日期",
    allowClear: Boolean = false,
    enabled: Boolean = true,
) {
    var showPicker by remember { mutableStateOf(false) }

    PickerFieldShell(
        label = label,
        value = value,
        placeholder = placeholder,
        icon = PiggyIcons.Calendar,
        allowClear = allowClear,
        enabled = enabled,
        modifier = modifier,
        onClick = { if (enabled) showPicker = true },
        onClear = { onValueChange("") },
    )

    if (showPicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = dateStrToMillis(value))
        val pickerColors = DatePickerDefaults.colors(
            containerColor = PiggyColors.parentBgTop,
            titleContentColor = PiggyColors.textPrimary,
            headlineContentColor = PiggyColors.textOnOrange,
            weekdayContentColor = PiggyColors.textSecondary,
            subheadContentColor = PiggyColors.textPrimary,
            yearContentColor = PiggyColors.textPrimary,
            currentYearContentColor = PiggyColors.textOnOrange,
            selectedYearContentColor = Color.White,
            selectedYearContainerColor = PiggyColors.textOnOrange,
            dayContentColor = PiggyColors.textPrimary,
            selectedDayContentColor = Color.White,
            selectedDayContainerColor = PiggyColors.textOnOrange,
            todayContentColor = PiggyColors.textOnOrange,
            todayDateBorderColor = PiggyColors.textOnOrange,
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onValueChange(millisToDateStr(it)) }
                    showPicker = false
                }) { Text("确定", color = PiggyColors.textOnOrange) }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) {
                    Text("取消", color = PiggyColors.textSecondary)
                }
            },
            colors = pickerColors,
        ) {
            DatePicker(state = state, colors = pickerColors)
        }
    }
}

/**
 * 米橘配色的时间选择框（官方 Material3 TimePicker，24 小时制）：
 * - 与 [PiggyDateField] 同一套展示壳，点击弹时钟表盘；回填 HH:mm；
 * - 用于任务截止时间、每天自动备份时间。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PiggyTimeField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "点击选择时间",
    enabled: Boolean = true,
) {
    var showPicker by remember { mutableStateOf(false) }

    PickerFieldShell(
        label = label,
        value = value,
        placeholder = placeholder,
        icon = PiggyIcons.Schedule,
        allowClear = false,
        enabled = enabled,
        modifier = modifier,
        onClick = { if (enabled) showPicker = true },
        onClear = {},
    )

    if (showPicker) {
        val parts = timeStrToParts(value)
        val state = rememberTimePickerState(
            initialHour = parts.first,
            initialMinute = parts.second,
            is24Hour = true,
        )
        val pickerColors = TimePickerDefaults.colors(
            containerColor = PiggyColors.parentBgTop,
            clockDialColor = PiggyColors.parentBgMid,
            clockDialSelectedContentColor = Color.White,
            clockDialUnselectedContentColor = PiggyColors.textPrimary,
            selectorColor = PiggyColors.textOnOrange,
            periodSelectorBorderColor = PiggyColors.textOnOrange,
            periodSelectorSelectedContainerColor = PiggyColors.accentOrange,
            periodSelectorSelectedContentColor = PiggyColors.textPrimary,
            periodSelectorUnselectedContainerColor = PiggyColors.glassBg,
            periodSelectorUnselectedContentColor = PiggyColors.textSecondary,
            timeSelectorSelectedContainerColor = PiggyColors.accentOrange,
            timeSelectorSelectedContentColor = PiggyColors.textPrimary,
            timeSelectorUnselectedContainerColor = PiggyColors.glassBg,
            timeSelectorUnselectedContentColor = PiggyColors.textSecondary,
        )
        Dialog(onDismissRequest = { showPicker = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(PiggyRadius.lg))
                    .background(PiggyColors.parentBgTop)
                    .padding(PiggySpace.S16),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("选择时间", color = PiggyColors.textPrimary, fontSize = PiggyFontSize.lg)
                Spacer(Modifier.height(PiggySpace.S8))
                TimePicker(state = state, colors = pickerColors)
                Spacer(Modifier.height(PiggySpace.S8))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showPicker = false }) {
                        Text("取消", color = PiggyColors.textSecondary)
                    }
                    TextButton(onClick = {
                        onValueChange(partsToTimeStr(state.hour, state.minute))
                        showPicker = false
                    }) { Text("确定", color = PiggyColors.textOnOrange) }
                }
            }
        }
    }
}

/** 自绘只读展示框：整块可点、带图标、可选清除，规避 TextField 内部手势抢点击。 */
@Composable
private fun PickerFieldShell(
    label: String,
    value: String,
    placeholder: String,
    @DrawableRes icon: Int,
    allowClear: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
    onClear: () -> Unit,
) {
    val borderColor = if (value.isNotBlank()) PiggyColors.accentOrange else PiggyColors.glassBorder
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PiggyRadius.sm))
            .background(PiggyColors.glassBg)
            .border(1.dp, borderColor, RoundedCornerShape(PiggyRadius.sm))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = PiggySpace.S12, vertical = PiggySpace.S8),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, color = PiggyColors.textMuted, fontSize = PiggyFontSize.sm)
                Text(
                    text = value.ifBlank { placeholder },
                    color = if (value.isBlank()) PiggyColors.textMuted else PiggyColors.textPrimary,
                    fontSize = PiggyFontSize.md,
                    fontWeight = if (value.isBlank()) FontWeight.Normal else FontWeight.Medium,
                )
            }
            if (allowClear && value.isNotBlank() && enabled) {
                Box(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(PiggyRadius.xs))
                        .clickable { onClear() }
                        .padding(horizontal = PiggySpace.S8),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("清除", color = PiggyColors.textOnOrange, fontSize = PiggyFontSize.sm)
                }
            }
            PiggyIcon(
                icon,
                size = 20.dp,
                tint = if (value.isNotBlank()) PiggyColors.textOnOrange else PiggyColors.textMuted,
                modifier = Modifier.padding(start = PiggySpace.S6),
            )
        }
    }
}

/** YYYY-MM-DD → UTC 当天零点的 epochMillis；空串/非法返回 null（日历落到今天）。 */
private fun dateStrToMillis(s: String): Long? = try {
    if (s.isBlank()) null
    else LocalDate.parse(s.trim().take(10)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
} catch (e: Exception) {
    null
}

/** epochMillis → YYYY-MM-DD，按 UTC 取日期，与 DatePicker 的 UTC 口径一致。 */
private fun millisToDateStr(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toString()

/** HH:mm → (hour, minute)；空串/非法回落到 (0, 0)。 */
private fun timeStrToParts(s: String): Pair<Int, Int> = try {
    val p = s.trim().split(":")
    val h = p[0].toInt().coerceIn(0, 23)
    val m = p.getOrElse(1) { "0" }.toInt().coerceIn(0, 59)
    h to m
} catch (e: Exception) {
    0 to 0
}

/** (hour, minute) → HH:mm，补零。 */
private fun partsToTimeStr(h: Int, m: Int): String =
    "${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}"
