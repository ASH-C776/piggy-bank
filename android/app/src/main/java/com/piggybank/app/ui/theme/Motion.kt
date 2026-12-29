package com.piggybank.app.ui.theme

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * 尊重系统「动画时长缩放」：用户在系统设置里关闭动画（scale=0，即无障碍的「移除动画」）时，
 * 环境类动效（呼吸/漂浮/淡入）一律退化为静态，避免晕动症与无障碍冲突。
 * 读取一次并缓存，设置变更在下次进入页面生效即可。
 */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        try {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        } catch (t: Throwable) {
            false
        }
    }
}
