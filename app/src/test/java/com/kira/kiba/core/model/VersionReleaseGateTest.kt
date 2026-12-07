package com.kira.kiba.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 版本上线门控单测（[VersionReleaseGate]）。
 *
 * 核心口径：
 * 1. 未上线版本在运营日之前隐藏，运营日**当天起**可见（`!today.isBefore(until)`）；
 * 2. 屏蔽表没有的版本永远可见（大多数版本不该被闸挡住）；
 * 3. 版本名大小写 / 前后空白不敏感（与 [SongVersionOrder] 同一归一化口径）。
 */
class VersionReleaseGateTest {

    /** 屏蔽表里的未上线版本：舞萌DX 2027，运营日 2026-12-16。 */
    private val releaseDay = LocalDate.of(2026, 12, 16)

    @Test
    fun `运营日之前不显示`() {
        assertFalse(VersionReleaseGate.isVersionVisible("舞萌DX 2027", releaseDay.minusDays(1)))
        assertFalse(VersionReleaseGate.isVersionVisible("舞萌DX 2027", LocalDate.of(2026, 12, 1)))
    }

    @Test
    fun `运营日当天起显示`() {
        assertTrue(VersionReleaseGate.isVersionVisible("舞萌DX 2027", releaseDay))
        assertTrue(VersionReleaseGate.isVersionVisible("舞萌DX 2027", releaseDay.plusDays(1)))
        assertTrue(VersionReleaseGate.isVersionVisible("舞萌DX 2027", LocalDate.of(2027, 1, 1)))
    }

    @Test
    fun `屏蔽表之外的版本永远显示`() {
        assertTrue(VersionReleaseGate.isVersionVisible("舞萌DX 2026", LocalDate.of(2020, 1, 1)))
        assertTrue(VersionReleaseGate.isVersionVisible("maimai FiNALE", releaseDay.minusDays(1)))
        assertTrue(VersionReleaseGate.isVersionVisible("", releaseDay))
    }

    @Test
    fun `大小写与空白不影响判定`() {
        assertFalse(VersionReleaseGate.isVersionVisible("舞萌dx 2027", releaseDay.minusDays(1)))
        assertFalse(VersionReleaseGate.isVersionVisible("  舞萌DX 2027  ", releaseDay.minusDays(1)))
        assertTrue(VersionReleaseGate.isVersionVisible(" 舞萌dx 2027 ", releaseDay))
    }
}
