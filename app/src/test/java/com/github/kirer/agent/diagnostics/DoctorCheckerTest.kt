package com.github.kirer.agent.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Test

class DoctorCheckerTest {
    @Test fun notificationStatusRequiresBothPermissionAndConnection() {
        assertEquals("未授权", DoctorChecker.notificationStatus(granted = false, connected = false))
        assertEquals("未授权", DoctorChecker.notificationStatus(granted = false, connected = true))
        assertEquals("已授权未连接", DoctorChecker.notificationStatus(granted = true, connected = false))
        assertEquals("已连接", DoctorChecker.notificationStatus(granted = true, connected = true))
    }
}
