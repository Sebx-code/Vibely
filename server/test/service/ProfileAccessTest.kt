package org.example.tinder.server.service

import kotlin.test.*
import org.example.tinder.server.utils.canViewProfile

class ProfileAccessTest {
    @Test fun blockedOrHiddenProfilesAreNotVisibleToOthers() {
        assertFalse(canViewProfile("a","b",true,true))
        assertFalse(canViewProfile("b","a",true,true))
        assertFalse(canViewProfile("a","b",false,false))
        assertTrue(canViewProfile("a","b",true,false))
        assertTrue(canViewProfile("a","a",false,false))
    }
}
