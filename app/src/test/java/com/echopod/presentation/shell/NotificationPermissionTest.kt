package com.echopod.presentation.shell

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationPermissionTest {

    @Test
    fun onlyAsksOnce_onAndroid13AndAbove_whenNotGranted() {
        assertTrue(shouldRequestNotificationPermission(sdkInt = 33, granted = false, alreadyAsked = false))
        assertFalse(shouldRequestNotificationPermission(sdkInt = 32, granted = false, alreadyAsked = false))  // 12L 没有这个权限
        assertFalse(shouldRequestNotificationPermission(sdkInt = 35, granted = true, alreadyAsked = false))
        assertFalse(shouldRequestNotificationPermission(sdkInt = 35, granted = false, alreadyAsked = true))  // 拒绝过不再问
    }
}
