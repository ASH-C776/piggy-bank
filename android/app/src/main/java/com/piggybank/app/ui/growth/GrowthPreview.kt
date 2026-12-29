package com.piggybank.app.ui.growth

import com.piggybank.app.data.local.GrowthRecordEntity

/** 一条待提交成长记录在本地算出的预计值（仅预告，最终以服务端事务结算为准）。 */
data class GrowthAwardPreview(
    /** 相对上次有效身高的变化；null = 无可比基准（首次记录或无身高） */
    val growCm: Double?,
    val baselineDate: String?,
    val baselineHeight: Double?,
    /** 本次核算应得 = 记录奖励 + round(长高量 × 每厘米分值) */
    val newAward: Int,
    /** 预计实际到账：新记录 = newAward；同日覆盖 = newAward - 原记录已发 */
    val deltaAward: Int,
    val sameDay: Boolean,
    val existingAwarded: Int,
)

/**
 * 成长录入的本地预告计算。
 *
 * 算法逐行对齐服务端 routes/growth.ts 的 POST /growth/records：
 *  - 基准 = 早于本次日期的最近一条有身高的记录（严格 date <，同日那条不参与比较）
 *  - grow = height - baseline（未四舍五入参与计分，仅展示/落库取 1 位小数）
 *  - award = max(0, recordReward) + (grow != 0 ? round(grow * perCm) : 0)
 *  - 同日覆盖只补/扣「新核算 − 原 awarded」的差额，改回去不白拿分
 */
object GrowthPreview {
    const val HEIGHT_MIN = 30.0
    const val HEIGHT_MAX = 250.0
    const val WEIGHT_MIN = 2.0
    const val WEIGHT_MAX = 200.0

    fun validDate(s: String): Boolean = Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(s)
    fun validHeight(h: Double): Boolean = h in HEIGHT_MIN..HEIGHT_MAX
    fun validWeight(w: Double): Boolean = w in WEIGHT_MIN..WEIGHT_MAX

    fun preview(
        date: String,
        heightCm: Double?,
        records: List<GrowthRecordEntity>,
        recordReward: Int,
        perCm: Int,
    ): GrowthAwardPreview? {
        if (!validDate(date)) return null
        if (heightCm != null && !validHeight(heightCm)) return null

        val existing = records.firstOrNull { it.recordDate == date }
        val baselineRec = records
            .filter { it.recordDate < date && it.heightCm != null }
            .maxByOrNull { it.recordDate }
        val baseline = baselineRec?.heightCm

        val growRaw = if (heightCm != null && baseline != null) heightCm - baseline else 0.0
        val rr = maxOf(0, recordReward)
        val newAward = rr + if (growRaw != 0.0) Math.round(growRaw * perCm).toInt() else 0
        val existingAwarded = existing?.awarded ?: 0
        val delta = if (existing != null) newAward - existingAwarded else newAward

        return GrowthAwardPreview(
            growCm = if (heightCm != null && baseline != null) Math.round(growRaw * 10.0) / 10.0 else null,
            baselineDate = baselineRec?.recordDate,
            baselineHeight = baseline,
            newAward = newAward,
            deltaAward = delta,
            sameDay = existing != null,
            existingAwarded = existingAwarded,
        )
    }
}
