package io.github.ghazalyabiodun.separatesound.service

import io.github.ghazalyabiodun.separatesound.data.NotificationCapabilities
import io.github.ghazalyabiodun.separatesound.data.NotificationDisplayMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationModeTest {

    @Test
    fun olderRomExposesNoEnhancedModesAndAlwaysResolvesStandard() {
        val caps = NotificationCapabilities(
            supportsLiveUpdate = false,
            liveUpdateGranted = false
        )
        assertFalse(caps.hasEnhancedModes)
        assertEquals(listOf(NotificationDisplayMode.STANDARD), caps.supportedModes())
        for (mode in NotificationDisplayMode.entries) {
            assertEquals(NotificationDisplayMode.STANDARD, caps.resolveEffectiveMode(mode))
        }
    }

    @Test
    fun liveUpdateRomShowsAutoLiveAndStandard() {
        val caps = NotificationCapabilities(
            supportsLiveUpdate = true,
            liveUpdateGranted = true
        )
        assertTrue(caps.hasEnhancedModes)
        assertEquals(
            listOf(
                NotificationDisplayMode.AUTO,
                NotificationDisplayMode.LIVE_UPDATE,
                NotificationDisplayMode.STANDARD
            ),
            caps.supportedModes()
        )
        assertEquals(NotificationDisplayMode.LIVE_UPDATE, caps.resolveEffectiveMode(NotificationDisplayMode.AUTO))
        assertEquals(NotificationDisplayMode.LIVE_UPDATE, caps.resolveEffectiveMode(NotificationDisplayMode.LIVE_UPDATE))
        assertEquals(NotificationDisplayMode.STANDARD, caps.resolveEffectiveMode(NotificationDisplayMode.STANDARD))
    }

    @Test
    fun liveUpdateNotGrantedStillResolvesLiveMode() {
        val caps = NotificationCapabilities(
            supportsLiveUpdate = true,
            liveUpdateGranted = false
        )
        assertEquals(NotificationDisplayMode.LIVE_UPDATE, caps.resolveEffectiveMode(NotificationDisplayMode.AUTO))
    }

    @Test
    fun shortPillTextCapsLengthAndFormatsVolumeOrRoutingState() {
        val activeWithVolume = NotificationPillHelper.buildShortPillText(
            appLabel = "YouTube",
            externalName = "JL-892",
            routingActive = true,
            fallbackLabel = "Split Audio",
            volumeLabel = "Phone",
            volumePercent = 45
        )
        assertEquals("Phone 45%", activeWithVolume)
        assertTrue(activeWithVolume.length <= 22)

        val activeShort = NotificationPillHelper.buildShortPillText(
            appLabel = "YouTube",
            externalName = "AirPods Pro",
            routingActive = true,
            fallbackLabel = "Split Audio"
        )
        assertEquals("YouTube → AirPods…", activeShort)
        assertTrue(activeShort.length <= 22)

        val idleWithApp = NotificationPillHelper.buildShortPillText(
            appLabel = "YouTube Music Premium",
            externalName = "JL-892",
            routingActive = false,
            fallbackLabel = "Split Audio"
        )
        assertFalse(idleWithApp.contains("→"))
        assertTrue(idleWithApp.length <= 22)

        val idleNoApp = NotificationPillHelper.buildShortPillText(
            appLabel = null,
            externalName = null,
            routingActive = false,
            fallbackLabel = "Split Audio"
        )
        assertEquals("Split Audio", idleNoApp)
    }
}
