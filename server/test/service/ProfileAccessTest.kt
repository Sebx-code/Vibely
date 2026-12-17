package com.sebxcode.vibely.server.service

import kotlin.test.*
import com.sebxcode.vibely.server.utils.canViewProfile

class ProfileAccessTest {
    @Test fun blockedOrHiddenProfilesAreNotVisibleToOthers() {
        assertFalse(canViewProfile("a","b",true,true))
        assertFalse(canViewProfile("b","a",true,true))
        assertFalse(canViewProfile("a","b",false,false))
        assertTrue(canViewProfile("a","b",true,false))
        assertTrue(canViewProfile("a","a",false,false))
    }
}
