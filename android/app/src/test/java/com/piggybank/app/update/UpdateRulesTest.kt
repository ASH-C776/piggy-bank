package com.piggybank.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 版本规则的唯一判据单测（对应方案 §4.1）。
 * 判反的表现是「永远提示有新版」或「从不提示」，所以公式/过滤/优先级都要钉死。
 */
class UpdateRulesTest {

    @Test
    fun `解析标准三段版本号_与 build gradle 公式一致`() {
        // 2.0.0 → 20000，与 app/build.gradle.kts 的 appVersionCode 逐字一致
        assertEquals(20000, parseVersionCode("2.0.0"))
        assertEquals(20001, parseVersionCode("2.0.1"))
        assertEquals(20100, parseVersionCode("2.1.0"))
        assertEquals(10505, parseVersionCode("v1.5.5"))
        assertEquals(3300, parseVersionCode("v0.33.0"))
    }

    @Test
    fun `剥离 v 前缀与预发布后缀`() {
        assertEquals(20000, parseVersionCode("v2.0.0"))
        assertEquals(20000, parseVersionCode("V2.0.0"))
        assertEquals(20000, parseVersionCode("2.0.0-beta"))
        assertEquals(20000, parseVersionCode("2.0.0-rc.1"))
        assertEquals(20000, parseVersionCode("2.0.0+build7"))
    }

    @Test
    fun `不足三段按 0 补`() {
        assertEquals(20000, parseVersionCode("2"))
        assertEquals(20100, parseVersionCode("2.1"))
    }

    @Test
    fun `脏数据与非法段一律拒绝`() {
        assertNull(parseVersionCode(""))
        assertNull(parseVersionCode("latest"))
        assertNull(parseVersionCode("1.2.3.4"))
        assertNull(parseVersionCode("1.2.x"))
        assertNull(parseVersionCode("-1.0.0"))
        assertNull(parseVersionCode("10000.0.0"))
        assertNull(parseVersionCode("99999.0.0"))
    }

    @Test
    fun `跨端取版本号最高者`() {
        val gitee = UpdateInfo("2.0.0", 20000, "https://gitee.com/x.apk", "gitee")
        val github = UpdateInfo("2.0.1", 20001, "https://github.com/x.apk", "github")
        val picked = pickLatestUpdate(listOf(gitee, github), currentCode = 20000)
        assertEquals(github, picked)
    }

    @Test
    fun `同版本时 Gitee 优先`() {
        val gitee = UpdateInfo("2.0.1", 20001, "https://gitee.com/x.apk", "gitee")
        val github = UpdateInfo("2.0.1", 20001, "https://github.com/x.apk", "github")
        val picked = pickLatestUpdate(listOf(gitee, github), currentCode = 20000)
        assertEquals("gitee", picked?.source)
    }

    @Test
    fun `等于或低于当前版本不更新`() {
        val same = UpdateInfo("2.0.0", 20000, "https://x/a.apk", "gitee")
        val old = UpdateInfo("1.9.9", 19909, "https://x/b.apk", "gitee")
        assertNull(pickLatestUpdate(listOf(same, old), currentCode = 20000))
        assertNull(pickLatestUpdate(emptyList(), currentCode = 20000))
    }

    @Test
    fun `旧服务端版本风格的 release 不会误判成更新`() {
        // GitHub 现有 v1.5.5（10505）< 安卓 2.0.0（20000），不能弹更新
        val legacy = UpdateInfo("1.5.5", 10505, "https://x/PiggyBank-1.5.5.apk", "github")
        assertNull(pickLatestUpdate(listOf(legacy), currentCode = 20000))
        assertTrue(pickLatestUpdate(listOf(legacy), currentCode = 20000) == null)
    }
}
