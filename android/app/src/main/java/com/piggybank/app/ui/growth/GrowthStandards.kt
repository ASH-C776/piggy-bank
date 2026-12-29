package com.piggybank.app.ui.growth

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * 中国儿童青少年生长标准（离线内置，与 Web 端 growth-standards*.ts 同源同口径）。
 *
 * 数据来源：
 *   1. WS/T 423—2022《7 岁以下儿童生长标准》：0~7 岁身高/体重/BMI 的 P3~P97 七档百分位。
 *   2. WS/T 612—2018《7 岁~18 岁儿童青少年身高发育等级评价》：7~18 岁身高 -2SD~+2SD。
 *   3. WS/T 586—2018《学龄儿童青少年超重与肥胖筛查》：6~18 岁 BMI 超重/肥胖界值。
 *
 * 注意：7 岁是 423 与 612 的分界，两条标准抽样不同，P97 曲线在此处有约 5cm 抬升（真实差异，未平滑）。
 * 本文件的数据表由 .workbuddy/tools/gen-growth-standards.mjs 从 Web 端 TS 源生成，请勿手工改数。
 */
object GrowthStandards {
    const val SPLIT_AGE = 7.0

    /** 常用百分位对应的 z 值（P3/P10/P25/P50/P75/P90/P97） */
    private val Z = doubleArrayOf(-1.880794, -1.281552, -0.67449, 0.0, 0.67449, 1.281552, 1.880794)
    private val SD_LEVELS = doubleArrayOf(-2.0, -1.0, 0.0, 1.0, 2.0)

    /** 每一行：[月龄, P3, P10, P25, P50, P75, P90, P97] */
    private val HEIGHT_PCT_0_7: Map<String, List<DoubleArray>> = mapOf(
        "male" to listOf(
            doubleArrayOf(0.0, 47.6, 48.7, 49.9, 51.2, 52.5, 53.6, 54.8),
            doubleArrayOf(1.0, 51.3, 52.5, 53.8, 55.1, 56.5, 57.7, 59.0),
            doubleArrayOf(2.0, 54.9, 56.2, 57.5, 59.0, 60.4, 61.7, 63.0),
            doubleArrayOf(3.0, 58.0, 59.4, 60.7, 62.2, 63.7, 65.1, 66.4),
            doubleArrayOf(4.0, 60.5, 61.9, 63.3, 64.8, 66.4, 67.8, 69.1),
            doubleArrayOf(5.0, 62.5, 63.9, 65.4, 66.9, 68.5, 69.9, 71.3),
            doubleArrayOf(6.0, 64.2, 65.7, 67.1, 68.7, 70.3, 71.8, 73.2),
            doubleArrayOf(7.0, 65.7, 67.2, 68.7, 70.3, 71.9, 73.4, 74.9),
            doubleArrayOf(8.0, 67.1, 68.6, 70.1, 71.7, 73.4, 74.9, 76.4),
            doubleArrayOf(9.0, 68.3, 69.8, 71.4, 73.1, 74.7, 76.3, 77.8),
            doubleArrayOf(10.0, 69.5, 71.0, 72.6, 74.3, 76.0, 77.6, 79.1),
            doubleArrayOf(11.0, 70.7, 72.2, 73.8, 75.5, 77.3, 78.8, 80.4),
            doubleArrayOf(12.0, 71.7, 73.3, 74.9, 76.7, 78.5, 80.1, 81.6),
            doubleArrayOf(13.0, 72.8, 74.4, 76.0, 77.8, 79.6, 81.2, 82.8),
            doubleArrayOf(14.0, 73.8, 75.4, 77.1, 78.9, 80.7, 82.4, 84.0),
            doubleArrayOf(15.0, 74.8, 76.5, 78.1, 80.0, 81.8, 83.5, 85.1),
            doubleArrayOf(16.0, 75.8, 77.5, 79.2, 81.0, 82.9, 84.6, 86.3),
            doubleArrayOf(17.0, 76.8, 78.5, 80.2, 82.1, 84.0, 85.7, 87.4),
            doubleArrayOf(18.0, 77.7, 79.4, 81.2, 83.1, 85.0, 86.8, 88.5),
            doubleArrayOf(19.0, 78.6, 80.4, 82.1, 84.1, 86.1, 87.8, 89.6),
            doubleArrayOf(20.0, 79.6, 81.3, 83.1, 85.1, 87.1, 88.9, 90.6),
            doubleArrayOf(21.0, 80.5, 82.3, 84.1, 86.1, 88.1, 89.9, 91.7),
            doubleArrayOf(22.0, 81.4, 83.2, 85.0, 87.0, 89.1, 90.9, 92.7),
            doubleArrayOf(23.0, 82.2, 84.1, 85.9, 88.0, 90.0, 91.9, 93.7),
            doubleArrayOf(24.0, 82.4, 84.2, 86.1, 88.2, 90.3, 92.2, 94.0),
            doubleArrayOf(27.0, 84.8, 86.7, 88.6, 90.8, 93.0, 94.9, 96.8),
            doubleArrayOf(30.0, 87.0, 88.9, 91.0, 93.2, 95.4, 97.4, 99.4),
            doubleArrayOf(33.0, 89.0, 91.0, 93.1, 95.4, 97.7, 99.8, 101.8),
            doubleArrayOf(36.0, 90.9, 93.0, 95.1, 97.5, 99.9, 102.0, 104.1),
            doubleArrayOf(39.0, 92.7, 94.8, 97.0, 99.5, 101.9, 104.1, 106.2),
            doubleArrayOf(42.0, 94.4, 96.6, 98.8, 101.3, 103.8, 106.1, 108.3),
            doubleArrayOf(45.0, 96.0, 98.3, 100.6, 103.1, 105.7, 108.0, 110.2),
            doubleArrayOf(48.0, 97.6, 99.9, 102.3, 104.9, 107.5, 109.8, 112.2),
            doubleArrayOf(51.0, 99.2, 101.6, 104.0, 106.6, 109.3, 111.7, 114.1),
            doubleArrayOf(54.0, 100.8, 103.2, 105.7, 108.4, 111.1, 113.6, 116.0),
            doubleArrayOf(57.0, 102.4, 104.9, 107.4, 110.2, 113.0, 115.5, 117.9),
            doubleArrayOf(60.0, 104.1, 106.6, 109.1, 112.0, 114.8, 117.4, 119.9),
            doubleArrayOf(63.0, 105.7, 108.2, 110.9, 113.7, 116.6, 119.2, 121.8),
            doubleArrayOf(66.0, 107.2, 109.9, 112.5, 115.5, 118.4, 121.1, 123.7),
            doubleArrayOf(69.0, 108.8, 111.4, 114.1, 117.1, 120.2, 122.9, 125.5),
            doubleArrayOf(72.0, 110.3, 113.0, 115.7, 118.8, 121.9, 124.6, 127.3),
            doubleArrayOf(75.0, 111.7, 114.5, 117.3, 120.4, 123.5, 126.3, 129.1),
            doubleArrayOf(78.0, 113.1, 116.0, 118.8, 122.0, 125.2, 128.0, 130.8),
            doubleArrayOf(81.0, 114.5, 117.4, 120.3, 123.5, 126.7, 129.6, 132.5),
        ),
        "female" to listOf(
            doubleArrayOf(0.0, 46.8, 47.9, 49.1, 50.3, 51.6, 52.7, 53.8),
            doubleArrayOf(1.0, 50.4, 51.6, 52.8, 54.1, 55.4, 56.6, 57.8),
            doubleArrayOf(2.0, 53.8, 55.0, 56.3, 57.7, 59.1, 60.4, 61.6),
            doubleArrayOf(3.0, 56.7, 58.0, 59.3, 60.8, 62.2, 63.5, 64.8),
            doubleArrayOf(4.0, 59.1, 60.4, 61.7, 63.3, 64.8, 66.1, 67.4),
            doubleArrayOf(5.0, 61.0, 62.4, 63.8, 65.3, 66.9, 68.2, 69.6),
            doubleArrayOf(6.0, 62.7, 64.1, 65.5, 67.1, 68.7, 70.1, 71.5),
            doubleArrayOf(7.0, 64.2, 65.6, 67.1, 68.7, 70.3, 71.7, 73.1),
            doubleArrayOf(8.0, 65.6, 67.0, 68.5, 70.1, 71.7, 73.2, 74.7),
            doubleArrayOf(9.0, 66.8, 68.3, 69.8, 71.5, 73.1, 74.6, 76.1),
            doubleArrayOf(10.0, 68.1, 69.6, 71.1, 72.8, 74.5, 76.0, 77.5),
            doubleArrayOf(11.0, 69.2, 70.8, 72.3, 74.0, 75.7, 77.3, 78.8),
            doubleArrayOf(12.0, 70.4, 71.9, 73.5, 75.2, 77.0, 78.6, 80.1),
            doubleArrayOf(13.0, 71.4, 73.0, 74.6, 76.4, 78.2, 79.8, 81.4),
            doubleArrayOf(14.0, 72.5, 74.1, 75.7, 77.5, 79.3, 81.0, 82.6),
            doubleArrayOf(15.0, 73.5, 75.2, 76.8, 78.6, 80.5, 82.1, 83.8),
            doubleArrayOf(16.0, 74.6, 76.2, 77.9, 79.7, 81.6, 83.3, 84.9),
            doubleArrayOf(17.0, 75.5, 77.2, 78.9, 80.8, 82.7, 84.4, 86.1),
            doubleArrayOf(18.0, 76.5, 78.2, 79.9, 81.9, 83.8, 85.5, 87.2),
            doubleArrayOf(19.0, 77.5, 79.2, 80.9, 82.9, 84.8, 86.6, 88.3),
            doubleArrayOf(20.0, 78.4, 80.2, 81.9, 83.9, 85.9, 87.6, 89.4),
            doubleArrayOf(21.0, 79.3, 81.1, 82.9, 84.9, 86.9, 88.7, 90.4),
            doubleArrayOf(22.0, 80.2, 82.0, 83.8, 85.8, 87.9, 89.7, 91.5),
            doubleArrayOf(23.0, 81.1, 82.9, 84.7, 86.8, 88.8, 90.7, 92.5),
            doubleArrayOf(24.0, 81.2, 83.0, 84.9, 87.0, 89.1, 90.9, 92.8),
            doubleArrayOf(27.0, 83.6, 85.5, 87.4, 89.5, 91.7, 93.6, 95.5),
            doubleArrayOf(30.0, 85.7, 87.7, 89.7, 91.9, 94.1, 96.1, 98.1),
            doubleArrayOf(33.0, 87.7, 89.8, 91.8, 94.1, 96.4, 98.4, 100.5),
            doubleArrayOf(36.0, 89.7, 91.8, 93.9, 96.2, 98.5, 100.7, 102.7),
            doubleArrayOf(39.0, 91.5, 93.6, 95.8, 98.2, 100.6, 102.8, 104.9),
            doubleArrayOf(42.0, 93.2, 95.4, 97.6, 100.1, 102.5, 104.8, 106.9),
            doubleArrayOf(45.0, 94.9, 97.1, 99.4, 101.9, 104.4, 106.7, 108.9),
            doubleArrayOf(48.0, 96.5, 98.8, 101.1, 103.7, 106.3, 108.6, 110.9),
            doubleArrayOf(51.0, 98.1, 100.4, 102.8, 105.4, 108.1, 110.4, 112.8),
            doubleArrayOf(54.0, 99.7, 102.1, 104.5, 107.2, 109.9, 112.3, 114.7),
            doubleArrayOf(57.0, 101.3, 103.8, 106.2, 109.0, 111.8, 114.2, 116.7),
            doubleArrayOf(60.0, 103.0, 105.5, 108.0, 110.8, 113.6, 116.1, 118.6),
            doubleArrayOf(63.0, 104.6, 107.1, 109.7, 112.6, 115.4, 118.0, 120.6),
            doubleArrayOf(66.0, 106.1, 108.7, 111.3, 114.3, 117.2, 119.8, 122.4),
            doubleArrayOf(69.0, 107.6, 110.3, 112.9, 115.9, 118.9, 121.6, 124.2),
            doubleArrayOf(72.0, 109.0, 111.7, 114.5, 117.5, 120.6, 123.3, 126.0),
            doubleArrayOf(75.0, 110.4, 113.2, 116.0, 119.1, 122.2, 124.9, 127.7),
            doubleArrayOf(78.0, 111.8, 114.6, 117.4, 120.6, 123.7, 126.6, 129.4),
            doubleArrayOf(81.0, 113.2, 116.0, 118.9, 122.1, 125.3, 128.2, 131.0),
        ),
    )

    private val WEIGHT_PCT_0_7: Map<String, List<DoubleArray>> = mapOf(
        "male" to listOf(
            doubleArrayOf(0.0, 2.8, 3.0, 3.2, 3.5, 3.7, 4.0, 4.2),
            doubleArrayOf(1.0, 3.7, 3.9, 4.2, 4.6, 4.9, 5.2, 5.6),
            doubleArrayOf(2.0, 4.7, 5.0, 5.4, 5.8, 6.2, 6.7, 7.1),
            doubleArrayOf(3.0, 5.5, 5.9, 6.3, 6.8, 7.3, 7.8, 8.3),
            doubleArrayOf(4.0, 6.1, 6.5, 7.0, 7.5, 8.1, 8.6, 9.2),
            doubleArrayOf(5.0, 6.6, 7.0, 7.5, 8.0, 8.6, 9.2, 9.8),
            doubleArrayOf(6.0, 6.9, 7.4, 7.9, 8.4, 9.1, 9.7, 10.3),
            doubleArrayOf(7.0, 7.2, 7.7, 8.2, 8.8, 9.5, 10.1, 10.8),
            doubleArrayOf(8.0, 7.5, 8.0, 8.5, 9.1, 9.8, 10.4, 11.1),
            doubleArrayOf(9.0, 7.7, 8.2, 8.7, 9.4, 10.1, 10.8, 11.5),
            doubleArrayOf(10.0, 7.9, 8.4, 9.0, 9.6, 10.3, 11.0, 11.8),
            doubleArrayOf(11.0, 8.1, 8.6, 9.2, 9.8, 10.6, 11.3, 12.0),
            doubleArrayOf(12.0, 8.3, 8.8, 9.4, 10.1, 10.8, 11.5, 12.3),
            doubleArrayOf(13.0, 8.4, 9.0, 9.6, 10.3, 11.0, 11.7, 12.5),
            doubleArrayOf(14.0, 8.6, 9.2, 9.7, 10.5, 11.2, 12.0, 12.8),
            doubleArrayOf(15.0, 8.8, 9.3, 9.9, 10.7, 11.4, 12.2, 13.0),
            doubleArrayOf(16.0, 9.0, 9.5, 10.1, 10.9, 11.7, 12.4, 13.3),
            doubleArrayOf(17.0, 9.1, 9.7, 10.3, 11.1, 11.9, 12.7, 13.5),
            doubleArrayOf(18.0, 9.3, 9.9, 10.5, 11.3, 12.1, 12.9, 13.8),
            doubleArrayOf(19.0, 9.5, 10.1, 10.7, 11.5, 12.3, 13.2, 14.0),
            doubleArrayOf(20.0, 9.7, 10.3, 10.9, 11.7, 12.6, 13.4, 14.3),
            doubleArrayOf(21.0, 9.8, 10.5, 11.1, 11.9, 12.8, 13.7, 14.6),
            doubleArrayOf(22.0, 10.0, 10.6, 11.3, 12.2, 13.0, 13.9, 14.8),
            doubleArrayOf(23.0, 10.2, 10.8, 11.5, 12.4, 13.3, 14.2, 15.1),
            doubleArrayOf(24.0, 10.4, 11.0, 11.7, 12.6, 13.5, 14.4, 15.4),
            doubleArrayOf(27.0, 10.8, 11.5, 12.2, 13.1, 14.1, 15.1, 16.1),
            doubleArrayOf(30.0, 11.2, 12.0, 12.7, 13.7, 14.7, 15.7, 16.7),
            doubleArrayOf(33.0, 11.6, 12.4, 13.2, 14.2, 15.2, 16.3, 17.4),
            doubleArrayOf(36.0, 12.0, 12.8, 13.6, 14.6, 15.8, 16.9, 18.0),
            doubleArrayOf(39.0, 12.4, 13.2, 14.1, 15.2, 16.3, 17.5, 18.7),
            doubleArrayOf(42.0, 12.8, 13.7, 14.6, 15.7, 16.9, 18.1, 19.4),
            doubleArrayOf(45.0, 13.2, 14.1, 15.1, 16.2, 17.5, 18.7, 20.1),
            doubleArrayOf(48.0, 13.6, 14.5, 15.5, 16.7, 18.1, 19.4, 20.8),
            doubleArrayOf(51.0, 14.0, 15.0, 16.0, 17.3, 18.7, 20.1, 21.6),
            doubleArrayOf(54.0, 14.5, 15.4, 16.5, 17.9, 19.3, 20.8, 22.4),
            doubleArrayOf(57.0, 14.9, 15.9, 17.1, 18.4, 20.0, 21.6, 23.3),
            doubleArrayOf(60.0, 15.3, 16.4, 17.6, 19.1, 20.7, 22.4, 24.2),
            doubleArrayOf(63.0, 15.8, 16.9, 18.1, 19.7, 21.4, 23.2, 25.1),
            doubleArrayOf(66.0, 16.2, 17.4, 18.7, 20.3, 22.2, 24.0, 26.0),
            doubleArrayOf(69.0, 16.6, 17.9, 19.3, 21.0, 22.9, 24.8, 27.0),
            doubleArrayOf(72.0, 17.1, 18.3, 19.8, 21.6, 23.6, 25.7, 27.9),
            doubleArrayOf(75.0, 17.5, 18.8, 20.3, 22.2, 24.3, 26.5, 28.9),
            doubleArrayOf(78.0, 17.8, 19.2, 20.8, 22.8, 25.0, 27.3, 29.8),
            doubleArrayOf(81.0, 18.2, 19.7, 21.3, 23.4, 25.7, 28.0, 30.6),
        ),
        "female" to listOf(
            doubleArrayOf(0.0, 2.7, 2.9, 3.1, 3.3, 3.6, 3.8, 4.1),
            doubleArrayOf(1.0, 3.5, 3.7, 4.0, 4.3, 4.6, 4.9, 5.3),
            doubleArrayOf(2.0, 4.4, 4.7, 5.0, 5.4, 5.8, 6.2, 6.6),
            doubleArrayOf(3.0, 5.1, 5.4, 5.8, 6.2, 6.7, 7.2, 7.6),
            doubleArrayOf(4.0, 5.6, 6.0, 6.4, 6.9, 7.4, 7.9, 8.4),
            doubleArrayOf(5.0, 6.0, 6.4, 6.9, 7.4, 7.9, 8.5, 9.1),
            doubleArrayOf(6.0, 6.4, 6.8, 7.2, 7.8, 8.4, 9.0, 9.6),
            doubleArrayOf(7.0, 6.7, 7.1, 7.6, 8.1, 8.8, 9.4, 10.0),
            doubleArrayOf(8.0, 6.9, 7.4, 7.9, 8.4, 9.1, 9.7, 10.4),
            doubleArrayOf(9.0, 7.2, 7.6, 8.1, 8.7, 9.4, 10.0, 10.8),
            doubleArrayOf(10.0, 7.4, 7.8, 8.3, 9.0, 9.6, 10.3, 11.1),
            doubleArrayOf(11.0, 7.6, 8.0, 8.6, 9.2, 9.9, 10.6, 11.4),
            doubleArrayOf(12.0, 7.7, 8.2, 8.8, 9.4, 10.1, 10.9, 11.6),
            doubleArrayOf(13.0, 7.9, 8.4, 9.0, 9.6, 10.4, 11.1, 11.9),
            doubleArrayOf(14.0, 8.1, 8.6, 9.2, 9.8, 10.6, 11.3, 12.2),
            doubleArrayOf(15.0, 8.3, 8.8, 9.3, 10.0, 10.8, 11.6, 12.4),
            doubleArrayOf(16.0, 8.4, 9.0, 9.5, 10.3, 11.0, 11.8, 12.7),
            doubleArrayOf(17.0, 8.6, 9.1, 9.7, 10.5, 11.3, 12.1, 12.9),
            doubleArrayOf(18.0, 8.8, 9.3, 9.9, 10.7, 11.5, 12.3, 13.2),
            doubleArrayOf(19.0, 9.0, 9.5, 10.1, 10.9, 11.7, 12.6, 13.5),
            doubleArrayOf(20.0, 9.1, 9.7, 10.3, 11.1, 12.0, 12.8, 13.8),
            doubleArrayOf(21.0, 9.3, 9.9, 10.5, 11.3, 12.2, 13.1, 14.0),
            doubleArrayOf(22.0, 9.5, 10.1, 10.7, 11.5, 12.4, 13.3, 14.3),
            doubleArrayOf(23.0, 9.7, 10.3, 10.9, 11.7, 12.6, 13.6, 14.6),
            doubleArrayOf(24.0, 9.8, 10.4, 11.1, 11.9, 12.9, 13.8, 14.8),
            doubleArrayOf(27.0, 10.3, 10.9, 11.6, 12.5, 13.5, 14.4, 15.5),
            doubleArrayOf(30.0, 10.7, 11.4, 12.1, 13.0, 14.1, 15.1, 16.2),
            doubleArrayOf(33.0, 11.1, 11.8, 12.6, 13.6, 14.6, 15.7, 16.9),
            doubleArrayOf(36.0, 11.5, 12.3, 13.1, 14.1, 15.3, 16.4, 17.7),
            doubleArrayOf(39.0, 12.0, 12.7, 13.6, 14.7, 15.9, 17.1, 18.4),
            doubleArrayOf(42.0, 12.4, 13.2, 14.1, 15.2, 16.4, 17.7, 19.1),
            doubleArrayOf(45.0, 12.8, 13.6, 14.5, 15.7, 17.0, 18.3, 19.8),
            doubleArrayOf(48.0, 13.1, 14.0, 15.0, 16.2, 17.6, 18.9, 20.5),
            doubleArrayOf(51.0, 13.5, 14.4, 15.4, 16.7, 18.1, 19.6, 21.1),
            doubleArrayOf(54.0, 13.9, 14.8, 15.9, 17.2, 18.7, 20.2, 21.9),
            doubleArrayOf(57.0, 14.3, 15.3, 16.4, 17.8, 19.3, 20.9, 22.6),
            doubleArrayOf(60.0, 14.7, 15.8, 16.9, 18.4, 20.0, 21.6, 23.4),
            doubleArrayOf(63.0, 15.1, 16.2, 17.5, 19.0, 20.7, 22.4, 24.3),
            doubleArrayOf(66.0, 15.5, 16.7, 18.0, 19.6, 21.4, 23.2, 25.1),
            doubleArrayOf(69.0, 15.9, 17.1, 18.5, 20.2, 22.0, 23.9, 26.0),
            doubleArrayOf(72.0, 16.3, 17.6, 19.0, 20.7, 22.7, 24.7, 26.8),
            doubleArrayOf(75.0, 16.7, 18.0, 19.5, 21.3, 23.3, 25.4, 27.6),
            doubleArrayOf(78.0, 17.0, 18.4, 19.9, 21.8, 24.0, 26.1, 28.5),
            doubleArrayOf(81.0, 17.4, 18.8, 20.4, 22.4, 24.6, 26.8, 29.3),
        ),
    )

    private val BMI_PCT_0_7: Map<String, List<DoubleArray>> = mapOf(
        "male" to listOf(
            doubleArrayOf(0.0, 11.2, 11.8, 12.5, 13.2, 14.0, 14.8, 15.5),
            doubleArrayOf(1.0, 13.0, 13.6, 14.3, 15.1, 16.0, 16.8, 17.6),
            doubleArrayOf(2.0, 14.3, 15.0, 15.8, 16.7, 17.6, 18.5, 19.5),
            doubleArrayOf(3.0, 14.9, 15.7, 16.5, 17.4, 18.5, 19.5, 20.5),
            doubleArrayOf(4.0, 15.2, 16.0, 16.8, 17.8, 18.8, 19.9, 21.0),
            doubleArrayOf(5.0, 15.3, 16.1, 16.9, 17.9, 19.0, 20.0, 21.1),
            doubleArrayOf(6.0, 15.3, 16.1, 16.9, 17.9, 18.9, 20.0, 21.1),
            doubleArrayOf(7.0, 15.3, 16.0, 16.8, 17.8, 18.9, 19.9, 21.0),
            doubleArrayOf(8.0, 15.3, 16.0, 16.8, 17.7, 18.8, 19.8, 20.9),
            doubleArrayOf(9.0, 15.2, 15.9, 16.7, 17.6, 18.6, 19.6, 20.7),
            doubleArrayOf(10.0, 15.1, 15.8, 16.5, 17.5, 18.5, 19.4, 20.5),
            doubleArrayOf(11.0, 15.0, 15.7, 16.4, 17.3, 18.3, 19.2, 20.3),
            doubleArrayOf(12.0, 14.9, 15.5, 16.3, 17.1, 18.1, 19.1, 20.1),
            doubleArrayOf(13.0, 14.8, 15.4, 16.1, 17.0, 17.9, 18.9, 19.9),
            doubleArrayOf(14.0, 14.7, 15.3, 16.0, 16.8, 17.8, 18.7, 19.7),
            doubleArrayOf(15.0, 14.6, 15.2, 15.9, 16.7, 17.6, 18.5, 19.5),
            doubleArrayOf(16.0, 14.5, 15.1, 15.8, 16.6, 17.5, 18.4, 19.4),
            doubleArrayOf(17.0, 14.4, 15.0, 15.7, 16.5, 17.4, 18.3, 19.2),
            doubleArrayOf(18.0, 14.3, 14.9, 15.6, 16.4, 17.2, 18.1, 19.1),
            doubleArrayOf(19.0, 14.2, 14.8, 15.5, 16.3, 17.1, 18.0, 19.0),
            doubleArrayOf(20.0, 14.2, 14.8, 15.4, 16.2, 17.0, 17.9, 18.9),
            doubleArrayOf(21.0, 14.1, 14.7, 15.3, 16.1, 17.0, 17.8, 18.8),
            doubleArrayOf(22.0, 14.0, 14.6, 15.2, 16.0, 16.9, 17.7, 18.7),
            doubleArrayOf(23.0, 14.0, 14.6, 15.2, 15.9, 16.8, 17.6, 18.6),
            doubleArrayOf(24.0, 14.1, 14.7, 15.3, 16.1, 17.0, 17.9, 18.8),
            doubleArrayOf(27.0, 14.0, 14.5, 15.2, 15.9, 16.8, 17.6, 18.6),
            doubleArrayOf(30.0, 13.9, 14.4, 15.0, 15.8, 16.6, 17.4, 18.4),
            doubleArrayOf(33.0, 13.7, 14.3, 14.9, 15.6, 16.5, 17.3, 18.2),
            doubleArrayOf(36.0, 13.7, 14.2, 14.8, 15.5, 16.3, 17.2, 18.1),
            doubleArrayOf(39.0, 13.6, 14.1, 14.7, 15.4, 16.3, 17.1, 18.0),
            doubleArrayOf(42.0, 13.5, 14.1, 14.7, 15.4, 16.2, 17.0, 17.9),
            doubleArrayOf(45.0, 13.5, 14.0, 14.6, 15.3, 16.2, 17.0, 17.9),
            doubleArrayOf(48.0, 13.4, 14.0, 14.6, 15.3, 16.1, 17.0, 17.9),
            doubleArrayOf(51.0, 13.4, 13.9, 14.5, 15.3, 16.1, 17.0, 17.9),
            doubleArrayOf(54.0, 13.4, 13.9, 14.5, 15.3, 16.1, 17.0, 18.0),
            doubleArrayOf(57.0, 13.3, 13.9, 14.5, 15.3, 16.1, 17.1, 18.1),
            doubleArrayOf(60.0, 13.3, 13.8, 14.5, 15.3, 16.2, 17.1, 18.2),
            doubleArrayOf(63.0, 13.2, 13.8, 14.5, 15.3, 16.2, 17.2, 18.3),
            doubleArrayOf(66.0, 13.2, 13.8, 14.5, 15.3, 16.3, 17.3, 18.5),
            doubleArrayOf(69.0, 13.2, 13.8, 14.5, 15.3, 16.3, 17.4, 18.6),
            doubleArrayOf(72.0, 13.2, 13.8, 14.5, 15.4, 16.4, 17.5, 18.8),
            doubleArrayOf(75.0, 13.1, 13.8, 14.5, 15.4, 16.5, 17.6, 19.0),
            doubleArrayOf(78.0, 13.1, 13.8, 14.5, 15.4, 16.5, 17.7, 19.2),
            doubleArrayOf(81.0, 13.1, 13.7, 14.5, 15.4, 16.6, 17.8, 19.4),
        ),
        "female" to listOf(
            doubleArrayOf(0.0, 11.1, 11.7, 12.3, 13.1, 13.8, 14.5, 15.3),
            doubleArrayOf(1.0, 12.7, 13.3, 13.9, 14.7, 15.5, 16.3, 17.1),
            doubleArrayOf(2.0, 13.9, 14.5, 15.2, 16.1, 17.0, 17.9, 18.9),
            doubleArrayOf(3.0, 14.4, 15.1, 15.8, 16.7, 17.7, 18.7, 19.8),
            doubleArrayOf(4.0, 14.7, 15.4, 16.2, 17.1, 18.1, 19.1, 20.2),
            doubleArrayOf(5.0, 14.8, 15.5, 16.3, 17.3, 18.3, 19.3, 20.5),
            doubleArrayOf(6.0, 14.9, 15.6, 16.4, 17.3, 18.4, 19.4, 20.5),
            doubleArrayOf(7.0, 14.9, 15.6, 16.3, 17.3, 18.3, 19.3, 20.5),
            doubleArrayOf(8.0, 14.8, 15.5, 16.3, 17.2, 18.2, 19.2, 20.3),
            doubleArrayOf(9.0, 14.8, 15.4, 16.2, 17.1, 18.1, 19.1, 20.2),
            doubleArrayOf(10.0, 14.7, 15.3, 16.1, 17.0, 17.9, 18.9, 20.0),
            doubleArrayOf(11.0, 14.6, 15.2, 15.9, 16.8, 17.8, 18.7, 19.8),
            doubleArrayOf(12.0, 14.5, 15.1, 15.8, 16.7, 17.6, 18.5, 19.6),
            doubleArrayOf(13.0, 14.4, 15.0, 15.7, 16.5, 17.4, 18.4, 19.4),
            doubleArrayOf(14.0, 14.3, 14.9, 15.6, 16.4, 17.3, 18.2, 19.2),
            doubleArrayOf(15.0, 14.2, 14.8, 15.5, 16.3, 17.2, 18.1, 19.0),
            doubleArrayOf(16.0, 14.1, 14.7, 15.4, 16.2, 17.0, 17.9, 18.9),
            doubleArrayOf(17.0, 14.0, 14.6, 15.3, 16.0, 16.9, 17.8, 18.7),
            doubleArrayOf(18.0, 14.0, 14.5, 15.2, 15.9, 16.8, 17.7, 18.6),
            doubleArrayOf(19.0, 13.9, 14.5, 15.1, 15.9, 16.7, 17.6, 18.5),
            doubleArrayOf(20.0, 13.8, 14.4, 15.0, 15.8, 16.6, 17.5, 18.4),
            doubleArrayOf(21.0, 13.8, 14.3, 14.9, 15.7, 16.5, 17.4, 18.3),
            doubleArrayOf(22.0, 13.7, 14.3, 14.9, 15.6, 16.5, 17.3, 18.2),
            doubleArrayOf(23.0, 13.7, 14.2, 14.8, 15.6, 16.4, 17.2, 18.1),
            doubleArrayOf(24.0, 13.8, 14.4, 15.0, 15.8, 16.6, 17.4, 18.4),
            doubleArrayOf(27.0, 13.7, 14.2, 14.8, 15.6, 16.4, 17.3, 18.2),
            doubleArrayOf(30.0, 13.6, 14.1, 14.7, 15.5, 16.3, 17.1, 18.0),
            doubleArrayOf(33.0, 13.5, 14.0, 14.6, 15.4, 16.2, 17.0, 17.9),
            doubleArrayOf(36.0, 13.4, 13.9, 14.5, 15.3, 16.1, 16.9, 17.9),
            doubleArrayOf(39.0, 13.3, 13.9, 14.5, 15.2, 16.1, 16.9, 17.8),
            doubleArrayOf(42.0, 13.3, 13.8, 14.4, 15.2, 16.0, 16.9, 17.8),
            doubleArrayOf(45.0, 13.2, 13.7, 14.4, 15.1, 16.0, 16.8, 17.8),
            doubleArrayOf(48.0, 13.1, 13.7, 14.3, 15.1, 15.9, 16.8, 17.8),
            doubleArrayOf(51.0, 13.1, 13.6, 14.3, 15.0, 15.9, 16.8, 17.8),
            doubleArrayOf(54.0, 13.0, 13.6, 14.2, 15.0, 15.9, 16.8, 17.9),
            doubleArrayOf(57.0, 13.0, 13.6, 14.2, 15.0, 15.9, 16.8, 17.9),
            doubleArrayOf(60.0, 13.0, 13.5, 14.2, 15.0, 15.9, 16.9, 18.0),
            doubleArrayOf(63.0, 12.9, 13.5, 14.2, 15.0, 15.9, 16.9, 18.0),
            doubleArrayOf(66.0, 12.9, 13.5, 14.2, 15.0, 16.0, 17.0, 18.1),
            doubleArrayOf(69.0, 12.9, 13.5, 14.2, 15.0, 16.0, 17.0, 18.2),
            doubleArrayOf(72.0, 12.9, 13.5, 14.1, 15.0, 16.0, 17.1, 18.3),
            doubleArrayOf(75.0, 12.8, 13.5, 14.1, 15.0, 16.0, 17.1, 18.4),
            doubleArrayOf(78.0, 12.8, 13.4, 14.1, 15.0, 16.1, 17.2, 18.4),
            doubleArrayOf(81.0, 12.8, 13.4, 14.1, 15.0, 16.1, 17.2, 18.5),
        ),
    )

    /** 每一行：[年龄(岁), -2SD, -1SD, 中位数, +1SD, +2SD] */
    private val HEIGHT_SD: Map<String, List<DoubleArray>> = mapOf(
        "male" to listOf(
            doubleArrayOf(7.0, 113.51, 119.49, 125.48, 131.47, 137.46),
            doubleArrayOf(8.0, 118.35, 124.53, 130.72, 136.9, 143.08),
            doubleArrayOf(9.0, 122.74, 129.27, 135.81, 142.35, 148.88),
            doubleArrayOf(10.0, 126.79, 133.77, 140.76, 147.75, 154.74),
            doubleArrayOf(11.0, 130.39, 138.2, 146.01, 153.82, 161.64),
            doubleArrayOf(12.0, 134.48, 143.33, 152.18, 161.03, 169.89),
            doubleArrayOf(13.0, 143.01, 151.6, 160.19, 168.78, 177.38),
            doubleArrayOf(14.0, 150.22, 157.93, 165.63, 173.34, 181.05),
            doubleArrayOf(15.0, 155.25, 162.14, 169.02, 175.91, 182.79),
            doubleArrayOf(16.0, 157.72, 164.15, 170.58, 177.01, 183.44),
            doubleArrayOf(17.0, 158.76, 165.07, 171.39, 177.7, 184.01),
            doubleArrayOf(18.0, 158.81, 165.12, 171.42, 177.73, 184.03),
        ),
        "female" to listOf(
            doubleArrayOf(7.0, 112.29, 118.21, 124.13, 130.05, 135.97),
            doubleArrayOf(8.0, 116.83, 123.09, 129.34, 135.59, 141.84),
            doubleArrayOf(9.0, 121.31, 128.11, 134.91, 141.71, 148.51),
            doubleArrayOf(10.0, 126.38, 133.78, 141.18, 148.57, 155.97),
            doubleArrayOf(11.0, 132.09, 139.72, 147.36, 154.99, 162.63),
            doubleArrayOf(12.0, 138.11, 145.26, 152.41, 159.56, 166.71),
            doubleArrayOf(13.0, 143.75, 149.91, 156.07, 162.23, 168.39),
            doubleArrayOf(14.0, 146.18, 151.98, 157.78, 163.58, 169.38),
            doubleArrayOf(15.0, 147.02, 152.74, 158.47, 164.19, 169.91),
            doubleArrayOf(16.0, 147.59, 153.26, 158.93, 164.6, 170.27),
            doubleArrayOf(17.0, 147.82, 153.5, 159.18, 164.86, 170.54),
            doubleArrayOf(18.0, 148.54, 154.28, 160.01, 165.74, 171.48),
        ),
    )

    /** 每一行：[年龄(岁), 超重界值, 肥胖界值]，半岁一档 */
    private val BMI_CUTOFF: Map<String, List<DoubleArray>> = mapOf(
        "male" to listOf(
            doubleArrayOf(6.0, 16.4, 17.7),
            doubleArrayOf(6.5, 16.7, 18.1),
            doubleArrayOf(7.0, 17.0, 18.7),
            doubleArrayOf(7.5, 17.4, 19.2),
            doubleArrayOf(8.0, 17.8, 19.7),
            doubleArrayOf(8.5, 18.1, 20.3),
            doubleArrayOf(9.0, 18.5, 20.8),
            doubleArrayOf(9.5, 18.9, 21.4),
            doubleArrayOf(10.0, 19.2, 21.9),
            doubleArrayOf(10.5, 19.6, 22.5),
            doubleArrayOf(11.0, 19.9, 23.0),
            doubleArrayOf(11.5, 20.3, 23.6),
            doubleArrayOf(12.0, 20.7, 24.1),
            doubleArrayOf(12.5, 21.0, 24.7),
            doubleArrayOf(13.0, 21.4, 25.2),
            doubleArrayOf(13.5, 21.9, 25.7),
            doubleArrayOf(14.0, 22.3, 26.1),
            doubleArrayOf(14.5, 22.6, 26.4),
            doubleArrayOf(15.0, 22.9, 26.6),
            doubleArrayOf(15.5, 23.1, 26.9),
            doubleArrayOf(16.0, 23.3, 27.1),
            doubleArrayOf(16.5, 23.5, 27.4),
            doubleArrayOf(17.0, 23.7, 27.6),
            doubleArrayOf(17.5, 23.8, 27.8),
            doubleArrayOf(18.0, 24.0, 28.0),
        ),
        "female" to listOf(
            doubleArrayOf(6.0, 16.2, 17.5),
            doubleArrayOf(6.5, 16.5, 18.0),
            doubleArrayOf(7.0, 16.8, 18.5),
            doubleArrayOf(7.5, 17.2, 19.0),
            doubleArrayOf(8.0, 17.6, 19.4),
            doubleArrayOf(8.5, 18.1, 19.9),
            doubleArrayOf(9.0, 18.5, 20.4),
            doubleArrayOf(9.5, 19.0, 21.0),
            doubleArrayOf(10.0, 19.5, 21.5),
            doubleArrayOf(10.5, 20.0, 22.1),
            doubleArrayOf(11.0, 20.5, 22.7),
            doubleArrayOf(11.5, 21.1, 23.3),
            doubleArrayOf(12.0, 21.5, 23.9),
            doubleArrayOf(12.5, 21.9, 24.5),
            doubleArrayOf(13.0, 22.2, 25.0),
            doubleArrayOf(13.5, 22.6, 25.6),
            doubleArrayOf(14.0, 22.8, 25.9),
            doubleArrayOf(14.5, 23.0, 26.3),
            doubleArrayOf(15.0, 23.2, 26.6),
            doubleArrayOf(15.5, 23.4, 26.9),
            doubleArrayOf(16.0, 23.6, 27.1),
            doubleArrayOf(16.5, 23.7, 27.4),
            doubleArrayOf(17.0, 23.8, 27.6),
            doubleArrayOf(17.5, 23.9, 27.8),
            doubleArrayOf(18.0, 24.0, 28.0),
        ),
    )

    // ── 基础数学 ────────────────────────────────────────────────
    private fun erf(x: Double): Double {
        val sign = if (x < 0) -1.0 else 1.0
        val ax = abs(x)
        val a1 = 0.254829592; val a2 = -0.284496736; val a3 = 1.421413741
        val a4 = -1.453152027; val a5 = 1.061405429; val p = 0.3275911
        val t = 1.0 / (1.0 + p * ax)
        val y = 1.0 - ((((a5 * t + a4) * t + a3) * t + a2) * t + a1) * t * exp(-ax * ax)
        return sign * y
    }

    fun normalCdf(z: Double): Double = 0.5 * (1.0 + erf(z / sqrt(2.0)))

    private fun lerp(a: Double, b: Double, t: Double) = a + (b - a) * t

    private fun normalizeSex(sex: String?): String? = when (sex?.trim()?.lowercase()) {
        "male", "m", "男", "男孩" -> "male"
        "female", "f", "女", "女孩" -> "female"
        else -> null
    }

    private fun interpPctRow(rows: List<DoubleArray>, months: Double): DoubleArray? {
        if (rows.isEmpty()) return null
        val first = rows.first()
        if (months <= first[0]) return first.copyOfRange(1, 8)
        val last = rows.last()
        if (months >= last[0]) return last.copyOfRange(1, 8)
        for (i in 0 until rows.size - 1) {
            val a = rows[i]; val b = rows[i + 1]
            if (months >= a[0] && months <= b[0]) {
                val t = (months - a[0]) / (b[0] - a[0])
                return DoubleArray(7) { c -> lerp(a[c + 1], b[c + 1], t) }
            }
        }
        return null
    }

    private fun rowUnder7(sexKey: String, ageYears: Double, table: Map<String, List<DoubleArray>>, inclusive: Boolean = false): DoubleArray? {
        if (ageYears < 0) return null
        if (if (inclusive) ageYears > SPLIT_AGE else ageYears >= SPLIT_AGE) return null
        return interpPctRow(table.getValue(sexKey), ageYears * 12.0)
    }

    private fun valueAtZ(row7: DoubleArray, z: Double): Double {
        if (z <= Z[0]) return row7[0] + (row7[1] - row7[0]) * ((z - Z[0]) / (Z[1] - Z[0]))
        if (z >= Z[6]) return row7[6] + (row7[6] - row7[5]) * ((z - Z[6]) / (Z[6] - Z[5]))
        for (i in 0 until Z.size - 1) {
            if (z >= Z[i] && z <= Z[i + 1]) return lerp(row7[i], row7[i + 1], (z - Z[i]) / (Z[i + 1] - Z[i]))
        }
        return row7[3]
    }

    private fun zAtValue(row7: DoubleArray, v: Double): Double {
        if (v <= row7[0]) return Z[0] + (Z[1] - Z[0]) * ((v - row7[0]) / (row7[1] - row7[0]))
        if (v >= row7[6]) return Z[6] + (Z[6] - Z[5]) * ((v - row7[6]) / (row7[6] - row7[5]))
        for (i in 0 until row7.size - 1) {
            if (v >= row7[i] && v <= row7[i + 1]) return lerp(Z[i], Z[i + 1], (v - row7[i]) / (row7[i + 1] - row7[i]))
        }
        return 0.0
    }

    /** 在有序表上按第一列线性插值出整行（除首列外） */
    private fun interpRow(rows: List<DoubleArray>, x: Double): DoubleArray? {
        if (rows.isEmpty()) return null
        if (x <= rows.first()[0]) return rows.first().copyOfRange(1, rows.first().size)
        val last = rows.last()
        if (x >= last[0]) return last.copyOfRange(1, last.size)
        for (i in 0 until rows.size - 1) {
            val cur = rows[i]; val nxt = rows[i + 1]
            if (x >= cur[0] && x <= nxt[0]) {
                val t = (x - cur[0]) / (nxt[0] - cur[0])
                return DoubleArray(cur.size - 1) { c -> lerp(cur[c + 1], nxt[c + 1], t) }
            }
        }
        return null
    }

    // ── 年龄 ────────────────────────────────────────────────────
    /** 周岁（含小数），birthday 与 onDate 均为 YYYY-MM-DD */
    fun ageInYears(birthday: String?, onDate: String): Double? {
        if (birthday.isNullOrBlank()) return null
        return try {
            val b = LocalDate.parse(birthday.take(10))
            val d = LocalDate.parse(onDate.take(10))
            ChronoUnit.DAYS.between(b, d).toDouble() / 365.25
        } catch (_: Exception) {
            null
        }
    }

    // ── 身高：WS/T 612—2018（7 岁以上）+ WS/T 423—2022（7 岁以下）──
    private fun heightSdRow(sexKey: String, ageYears: Double): DoubleArray? {
        if (ageYears < SPLIT_AGE) return null
        return interpRow(HEIGHT_SD.getValue(sexKey), ageYears)
    }

    fun heightAtZ(sex: String?, ageYears: Double, z: Double): Double? {
        val key = normalizeSex(sex) ?: return null
        if (ageYears < SPLIT_AGE) {
            val r = rowUnder7(key, ageYears, HEIGHT_PCT_0_7) ?: return null
            return valueAtZ(r, z)
        }
        val row = heightSdRow(key, ageYears) ?: return null
        if (z <= -2) return row[0]
        if (z >= 2) return row[4]
        for (i in 0 until SD_LEVELS.size - 1) {
            if (z >= SD_LEVELS[i] && z <= SD_LEVELS[i + 1]) {
                val t = (z - SD_LEVELS[i]) / (SD_LEVELS[i + 1] - SD_LEVELS[i])
                return lerp(row[i], row[i + 1], t)
            }
        }
        return null
    }

    fun zOfHeight(sex: String?, ageYears: Double, heightCm: Double): Double? {
        val key = normalizeSex(sex) ?: return null
        if (ageYears < SPLIT_AGE) {
            val r = rowUnder7(key, ageYears, HEIGHT_PCT_0_7) ?: return null
            return zAtValue(r, heightCm)
        }
        val row = heightSdRow(key, ageYears) ?: return null
        if (heightCm <= row[0]) return -2.0
        if (heightCm >= row[4]) return 2.0
        for (i in 0 until row.size - 1) {
            if (heightCm >= row[i] && heightCm <= row[i + 1]) {
                val t = (heightCm - row[i]) / (row[i + 1] - row[i])
                return lerp(SD_LEVELS[i], SD_LEVELS[i + 1], t)
            }
        }
        return null
    }

    fun heightPercentile(sex: String?, ageYears: Double, heightCm: Double): Double? {
        val z = zOfHeight(sex, ageYears, heightCm) ?: return null
        return normalCdf(z) * 100.0
    }

    /** 体重百分位，仅 0~7 岁有效（7 岁以上国内无公开体重百分位标准） */
    fun weightPercentile(sex: String?, ageYears: Double, weightKg: Double): Double? {
        val key = normalizeSex(sex) ?: return null
        val r = rowUnder7(key, ageYears, WEIGHT_PCT_0_7, inclusive = true) ?: return null
        return normalCdf(zAtValue(r, weightKg)) * 100.0
    }

    fun bmiPercentile(sex: String?, ageYears: Double, bmi: Double): Double? {
        val key = normalizeSex(sex) ?: return null
        val r = rowUnder7(key, ageYears, BMI_PCT_0_7, inclusive = true) ?: return null
        return normalCdf(zAtValue(r, bmi)) * 100.0
    }

    private fun weightAtPercentile(sexKey: String, ageYears: Double, percentile: Int): Double? {
        val idx = when (percentile) { 3 -> 0; 10 -> 1; 25 -> 2; 50 -> 3; 75 -> 4; 90 -> 5; 97 -> 6; else -> return null }
        val r = rowUnder7(sexKey, ageYears, WEIGHT_PCT_0_7, inclusive = true) ?: return null
        return valueAtZ(r, Z[idx])
    }

    // ── 图表参考曲线采样 ────────────────────────────────────────
    data class CurvePoint(val age: Double, val value: Double)

    /** 身高某百分位曲线，覆盖 0~18 岁 */
    fun percentileCurve(sex: String?, percentile: Int, ageFrom: Double, ageTo: Double, steps: Int = 60): List<CurvePoint> {
        val zEntry = when (percentile) { 3 -> Z[0]; 10 -> Z[1]; 25 -> Z[2]; 50 -> Z[3]; 75 -> Z[4]; 90 -> Z[5]; 97 -> Z[6]; else -> return emptyList() }
        val from = maxOf(ageFrom, 0.0)
        val to = minOf(ageTo, 18.0)
        if (to < from) return emptyList()
        val out = ArrayList<CurvePoint>(steps + 1)
        for (i in 0..steps) {
            val age = lerp(from, to, i.toDouble() / steps)
            heightAtZ(sex, age, zEntry)?.let { out.add(CurvePoint(age, it)) }
        }
        return out
    }

    /** 体重某百分位曲线，仅 0~7 岁 */
    fun weightPercentileCurve(sex: String?, percentile: Int, ageFrom: Double, ageTo: Double, steps: Int = 60): List<CurvePoint> {
        val key = normalizeSex(sex) ?: return emptyList()
        val from = maxOf(ageFrom, 0.0)
        val to = minOf(ageTo, SPLIT_AGE)
        if (to < from) return emptyList()
        val out = ArrayList<CurvePoint>(steps + 1)
        for (i in 0..steps) {
            val age = lerp(from, to, i.toDouble() / steps)
            weightAtPercentile(key, age, percentile)?.let { out.add(CurvePoint(age, it)) }
        }
        return out
    }

    // ── 文案 ────────────────────────────────────────────────────
    fun fmtAgeLabel(v: Double): String {
        if (v < 1) return "${maxOf(0, Math.round(v * 12))}月"
        val y = kotlin.math.floor(v).toInt()
        val m = Math.round((v - y) * 12).toInt()
        if (m >= 12) return "${y + 1}岁"
        return if (m == 0) "${y}岁" else "${y}岁${m}月"
    }

    fun heightLevelText(percentile: Double): String = when {
        percentile >= 97 -> "长得特别高"
        percentile >= 75 -> "偏高"
        percentile >= 25 -> "中等"
        percentile >= 3 -> "偏矮一点"
        else -> "需要关注"
    }

    fun heightLevelTextChild(percentile: Double): String = when {
        percentile >= 97 -> "长得特别高"
        percentile >= 75 -> "高高哒"
        percentile >= 25 -> "中等个子"
        percentile >= 3 -> "还在慢慢长"
        else -> "继续加油长高高"
    }
}
