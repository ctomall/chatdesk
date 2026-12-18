package com.ctomall.chatdesk

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreLogicTest {
    @Test
    fun versionTagsMapToMonotonicVersionCodes() {
        assertEquals(1_000_002L, UpdateController.parseVersionCode("v1.0.2"))
        assertEquals(2_000_000L, UpdateController.parseVersionCode("v2.0.0"))
        assertEquals(200_100L, UpdateController.parseVersionCode("0.200.100"))
        assertEquals(0L, UpdateController.parseVersionCode("not-a-version"))
    }

    @Test
    fun seedDataIncludesRequiredDemoFlows() {
        val data = seedData()
        assertEquals(8, data.chats.size)
        assertTrue(data.chats.any { it.id == "kitchen" && it.risk })
        assertEquals("nora", data.chats.first { it.id == "nora" }.id)
        assertTrue(data.messages["kitchen"].orEmpty().first().riskAction == "开始验证")
        assertEquals(5, data.calls.size)
        assertEquals(4, data.statuses.size)
        assertEquals("light", data.settings.theme)
        assertTrue(data.settings.greetingEnabled)
    }

    @Test
    fun appDataSurvivesSerializationRoundTrip() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val original = seedData()
        val decoded = json.decodeFromString(AppData.serializer(), json.encodeToString(original))
        assertEquals(original, decoded)
        assertNotNull(decoded.messages["nora"])
    }

    @Test
    fun updateUiStateDefaultsToInstalledVersion() {
        val s = UpdateUiState()
        assertEquals(BuildConfig.VERSION_NAME, s.currentVersionName)
        assertEquals(BuildConfig.VERSION_CODE.toLong(), s.currentVersionCode)
        assertEquals("idle", s.state)
    }
}

