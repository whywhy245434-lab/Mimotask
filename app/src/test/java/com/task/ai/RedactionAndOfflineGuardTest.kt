package com.task.ai

import com.task.ai.guard.GuardAccessibilityService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedactionAndOfflineGuardTest {

    @Test
    fun redactsSensitiveInformationPatterns() {
        val raw = "联系手机 13812345678，邮箱 test.user@example.com，身份证 11010119900101123X，银行卡 6222021234567890123，验证码：849201"
        val redacted = GuardAccessibilityService.redactSensitiveText(raw)

        assertFalse(redacted.contains("13812345678"))
        assertFalse(redacted.contains("test.user@example.com"))
        assertFalse(redacted.contains("11010119900101123X"))
        assertFalse(redacted.contains("6222021234567890123"))
        assertFalse(redacted.contains("849201"))

        assertTrue(redacted.contains("[手机号已脱敏]"))
        assertTrue(redacted.contains("[邮箱已脱敏]"))
        assertTrue(redacted.contains("[证件号已脱敏]"))
        assertTrue(redacted.contains("[卡号已脱敏]"))
        assertTrue(redacted.contains("验证码[已脱敏]"))
    }

    @Test
    fun keepsNormalStudyTitlesUntouched() {
        val studyTitle = "正在播放：线代特征值与特征向量讲解 | 考研数学 408 强化课"
        assertEquals(studyTitle, GuardAccessibilityService.redactSensitiveText(studyTitle))
    }
}
