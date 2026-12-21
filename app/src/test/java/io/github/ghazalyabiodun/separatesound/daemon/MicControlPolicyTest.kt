package io.github.ghazalyabiodun.separatesound.daemon

import android.media.AudioDeviceInfo
import android.media.AudioManager
import io.github.ghazalyabiodun.separatesound.data.ExternalDeviceSummary
import io.github.ghazalyabiodun.separatesound.data.ExternalSinkKind
import io.github.ghazalyabiodun.separatesound.data.MicDeviceInfo
import io.github.ghazalyabiodun.separatesound.data.MicScope
import io.github.ghazalyabiodun.separatesound.service.SeparateSoundService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MicControlPolicyTest {

    @Test
    fun nonBluetoothMicSuppressesBtScoInAllScopeAcrossModes() {
        assertTrue(
            MicPreferenceController.shouldSuppressBluetoothSco(
                targetDeviceType = AudioDeviceInfo.TYPE_BUILTIN_MIC,
                scope = MicScope.ALL,
                audioMode = AudioManager.MODE_NORMAL
            )
        )
        assertTrue(
            MicPreferenceController.shouldSuppressBluetoothSco(
                targetDeviceType = AudioDeviceInfo.TYPE_BUILTIN_MIC,
                scope = MicScope.ALL,
                audioMode = AudioManager.MODE_IN_COMMUNICATION
            )
        )
        assertTrue(
            MicPreferenceController.shouldSuppressBluetoothSco(
                targetDeviceType = AudioDeviceInfo.TYPE_WIRED_HEADSET,
                scope = MicScope.ALL,
                audioMode = AudioManager.MODE_IN_CALL
            )
        )
    }

    @Test
    fun nonBluetoothMicReleasesBtScoDuringCallsWhenMediaOnly() {
        assertTrue(
            MicPreferenceController.shouldSuppressBluetoothSco(
                targetDeviceType = AudioDeviceInfo.TYPE_BUILTIN_MIC,
                scope = MicScope.MEDIA_ONLY,
                audioMode = AudioManager.MODE_NORMAL
            )
        )
        assertFalse(
            MicPreferenceController.shouldSuppressBluetoothSco(
                targetDeviceType = AudioDeviceInfo.TYPE_BUILTIN_MIC,
                scope = MicScope.MEDIA_ONLY,
                audioMode = AudioManager.MODE_IN_COMMUNICATION
            )
        )
        assertFalse(
            MicPreferenceController.shouldSuppressBluetoothSco(
                targetDeviceType = AudioDeviceInfo.TYPE_BUILTIN_MIC,
                scope = MicScope.MEDIA_ONLY,
                audioMode = AudioManager.MODE_IN_CALL
            )
        )
        assertFalse(
            MicPreferenceController.shouldSuppressBluetoothSco(
                targetDeviceType = AudioDeviceInfo.TYPE_BUILTIN_MIC,
                scope = MicScope.MEDIA_ONLY,
                audioMode = AudioManager.MODE_RINGTONE
            )
        )
    }

    @Test
    fun bluetoothOrAutoSelectionNeverSuppressesBtSco() {
        assertFalse(
            MicPreferenceController.shouldSuppressBluetoothSco(
                targetDeviceType = 0,
                scope = MicScope.ALL,
                audioMode = AudioManager.MODE_NORMAL
            )
        )
        assertFalse(
            MicPreferenceController.shouldSuppressBluetoothSco(
                targetDeviceType = AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                scope = MicScope.ALL,
                audioMode = AudioManager.MODE_NORMAL
            )
        )
        assertFalse(
            MicPreferenceController.shouldSuppressBluetoothSco(
                targetDeviceType = AudioDeviceInfo.TYPE_BLE_HEADSET,
                scope = MicScope.ALL,
                audioMode = AudioManager.MODE_IN_COMMUNICATION
            )
        )
    }

    @Test
    fun routingStaysActiveInCommunicationModeOnlyForEnforcedPhoneMic() {
        assertFalse(AudioPolicyController.shouldPauseForAudioMode(AudioManager.MODE_NORMAL, keepExternalRoutingInCall = false))
        assertFalse(AudioPolicyController.shouldPauseForAudioMode(AudioManager.MODE_IN_COMMUNICATION, keepExternalRoutingInCall = true))
        assertTrue(AudioPolicyController.shouldPauseForAudioMode(AudioManager.MODE_IN_COMMUNICATION, keepExternalRoutingInCall = false))
        assertTrue(AudioPolicyController.shouldPauseForAudioMode(AudioManager.MODE_IN_CALL, keepExternalRoutingInCall = true))
        assertTrue(AudioPolicyController.shouldPauseForAudioMode(AudioManager.MODE_RINGTONE, keepExternalRoutingInCall = true))
    }

    @Test
    fun externalRoutingIsKeptInCallsForPhoneAndWiredMicsInAllScope() {
        assertTrue(
            MicPreferenceController.shouldKeepExternalRoutingInCall(
                targetDeviceType = AudioDeviceInfo.TYPE_BUILTIN_MIC,
                scope = MicScope.ALL,
                suppressionPausedForCall = false
            )
        )
        assertTrue(
            MicPreferenceController.shouldKeepExternalRoutingInCall(
                targetDeviceType = AudioDeviceInfo.TYPE_WIRED_HEADSET,
                scope = MicScope.ALL,
                suppressionPausedForCall = false
            )
        )
        assertTrue(
            MicPreferenceController.shouldKeepExternalRoutingInCall(
                targetDeviceType = AudioDeviceInfo.TYPE_USB_HEADSET,
                scope = MicScope.ALL,
                suppressionPausedForCall = false
            )
        )
    }

    @Test
    fun externalRoutingIsReleasedForAutoBluetoothOrRecordingOnlyScopes() {
        assertFalse(
            MicPreferenceController.shouldKeepExternalRoutingInCall(
                targetDeviceType = 0,
                scope = MicScope.ALL,
                suppressionPausedForCall = false
            )
        )
        assertFalse(
            MicPreferenceController.shouldKeepExternalRoutingInCall(
                targetDeviceType = AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                scope = MicScope.ALL,
                suppressionPausedForCall = false
            )
        )
        assertFalse(
            MicPreferenceController.shouldKeepExternalRoutingInCall(
                targetDeviceType = AudioDeviceInfo.TYPE_BUILTIN_MIC,
                scope = MicScope.MEDIA_ONLY,
                suppressionPausedForCall = false
            )
        )
        assertFalse(
            MicPreferenceController.shouldKeepExternalRoutingInCall(
                targetDeviceType = AudioDeviceInfo.TYPE_BUILTIN_MIC,
                scope = MicScope.ALL,
                suppressionPausedForCall = true
            )
        )
    }

    @Test
    fun mergeAvailableMicsPreservesSuppressedBtMicWhileA2dpConnected() {
        val bottom = MicDeviceInfo(
            key = "15|bottom",
            name = "Phone Mic (Bottom)",
            typeLabel = "Built-in",
            deviceType = AudioDeviceInfo.TYPE_BUILTIN_MIC,
            address = "bottom",
            isBuiltIn = true
        )
        val btMic = MicDeviceInfo(
            key = "7|00:00:00:00:00:00",
            name = "SD-1004",
            typeLabel = "Bluetooth",
            deviceType = AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            address = "00:00:00:00:00:00",
            isBuiltIn = false
        )
        val a2dpSink = ExternalDeviceSummary(
            name = "SD-1004",
            typeLabel = "Bluetooth Audio",
            kind = ExternalSinkKind.BLUETOOTH,
            deviceType = AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            address = "23:07:29:7A:E7:D6"
        )

        // While live BT mic is suppressed during a Phone Mic lock and A2DP stays connected, keep BT mic visible.
        val (mergedLocked, cacheLocked) = SeparateSoundService.mergeAvailableMics(
            scannedMics = listOf(bottom),
            allSinks = listOf(a2dpSink),
            cachedBtMics = listOf(btMic),
            isMicLockActive = true
        )
        assertEquals(listOf("15|bottom", "7|00:00:00:00:00:00"), mergedLocked.map { it.key })
        assertEquals(listOf(btMic), cacheLocked)

        // Deduplicate if live BT mic appears alongside cache.
        val (mergedRestored, cacheRestored) = SeparateSoundService.mergeAvailableMics(
            scannedMics = listOf(btMic, bottom),
            allSinks = listOf(a2dpSink),
            cachedBtMics = listOf(btMic),
            isMicLockActive = false
        )
        assertEquals(listOf("15|bottom", "7|00:00:00:00:00:00"), mergedRestored.map { it.key })
        assertEquals(listOf(btMic), cacheRestored)

        // Drop cache once BT A2DP physically disconnects.
        val (mergedDisconnected, cacheDisconnected) = SeparateSoundService.mergeAvailableMics(
            scannedMics = listOf(bottom),
            allSinks = emptyList(),
            cachedBtMics = listOf(btMic),
            isMicLockActive = true
        )
        assertEquals(listOf("15|bottom"), mergedDisconnected.map { it.key })
        assertTrue(cacheDisconnected.isEmpty())
    }
}
