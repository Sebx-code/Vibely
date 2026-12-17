package com.sebxcode.vibely

import kotlin.test.*
import kotlinx.coroutines.runBlocking
import com.sebxcode.vibely.data.*
import com.sebxcode.vibely.live.LiveState

class DevicePreferencesTest {
    @Test fun displayPreferencesSurviveRecreationAndSystemThemeClearsOverride() = runBlocking {
        val values = mutableMapOf<String,Boolean>()
        val store = object : DevicePreferences {
            override fun get(key: String) = values[key]
            override fun set(key: String,value: Boolean?) {
                if (value == null) values.remove(key) else values[key] = value
            }
        }
        val choices = DisplayChoices(store)
        assertNull(choices.dark)
        assertNull(choices.english)
        choices.cycleTheme()
        assertEquals(false,DisplayChoices(store).dark)
        choices.cycleTheme()
        choices.switchLanguage(false)
        val restored = DisplayChoices(store)
        assertEquals(true,restored.dark)
        assertEquals(true,restored.english)
        restored.cycleTheme()
        assertNull(DisplayChoices(store).dark)
        val api = VibelyApi(ConnectionConfig("http://127.0.0.1:8082","test"))
        try {
            val state = LiveState(api,this,store)
            assertFalse(state.saveData)
            state.saveData = true
            state.signOut()
            assertTrue(LiveState(api,this,store).saveData)
            assertEquals(setOf("english","dataSaver"),values.keys)
        } finally { api.close() }
    }
}
