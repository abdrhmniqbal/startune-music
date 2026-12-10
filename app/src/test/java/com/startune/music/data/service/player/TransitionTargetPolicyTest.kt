package com.startune.music.data.service.player

import androidx.media3.common.C
import androidx.media3.common.Player
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class TransitionTargetPolicyTest {

    @Test
    fun resolveNextTransitionIndex_respectsShuffleOrderViaPlayerNextIndex() {
        val next = resolveNextTransitionIndex(
            currentAbsoluteIndex = 2,
            queueSize = 10,
            repeatMode = Player.REPEAT_MODE_OFF,
            playerNextIndex = 7,
            activeWindowStartIndex = 0,
            activePlayerUsesWindowedQueue = false,
        )

        assertThat(next).isEqualTo(7)
    }

    @Test
    fun resolveNextTransitionIndex_wrapsToZeroOnRepeatAllAtEndOfQueue() {
        val next = resolveNextTransitionIndex(
            currentAbsoluteIndex = 9,
            queueSize = 10,
            repeatMode = Player.REPEAT_MODE_ALL,
            playerNextIndex = C.INDEX_UNSET,
            activeWindowStartIndex = 0,
            activePlayerUsesWindowedQueue = false,
        )

        assertThat(next).isEqualTo(0)
    }

    @Test
    fun resolveNextTransitionIndex_returnsCurrentIndexOnRepeatOne() {
        val next = resolveNextTransitionIndex(
            currentAbsoluteIndex = 4,
            queueSize = 10,
            repeatMode = Player.REPEAT_MODE_ONE,
            playerNextIndex = 5,
            activeWindowStartIndex = 0,
            activePlayerUsesWindowedQueue = false,
        )

        assertThat(next).isEqualTo(4)
    }

    @Test
    fun resolveNextTransitionIndex_mapsWindowedPlayerNextIndexToAbsoluteIndex() {
        val next = resolveNextTransitionIndex(
            currentAbsoluteIndex = 150,
            queueSize = 500,
            repeatMode = Player.REPEAT_MODE_OFF,
            playerNextIndex = 51,
            activeWindowStartIndex = 100,
            activePlayerUsesWindowedQueue = true,
        )

        assertThat(next).isEqualTo(151)
    }

    @Test
    fun resolveNextTransitionIndex_returnsUnsetAtQueueEndWithRepeatOff() {
        val next = resolveNextTransitionIndex(
            currentAbsoluteIndex = 9,
            queueSize = 10,
            repeatMode = Player.REPEAT_MODE_OFF,
            playerNextIndex = C.INDEX_UNSET,
            activeWindowStartIndex = 0,
            activePlayerUsesWindowedQueue = false,
        )

        assertThat(next).isEqualTo(C.INDEX_UNSET)
    }

    @Test
    fun computeTransitionPollDelayMs_scalesWithPlaybackSpeed() {
        // 4_000 ms of media at 2.0x speed is 2_000 ms wall-clock -> 250 ms poll step.
        assertThat(computeTransitionPollDelayMs(4_000L, 2.0f)).isEqualTo(250L)
        // 4_000 ms of media at 0.5x speed is 8_000 ms wall-clock -> 1_000 ms poll step.
        assertThat(computeTransitionPollDelayMs(4_000L, 0.5f)).isEqualTo(1_000L)
        // 100 ms of media at 2.0x speed is 50 ms wall-clock -> 50 ms.
        assertThat(computeTransitionPollDelayMs(100L, 2.0f)).isEqualTo(50L)
        // 30 ms of media at 2.0x speed is 15 ms wall-clock -> clamped to 15 ms.
        assertThat(computeTransitionPollDelayMs(30L, 2.0f)).isEqualTo(15L)
    }

    @Test
    fun usbDacBypassPolicy_onlyBypassesWhenSettingAndUsbDacAreActive() {
        assertThat(isUsbDacAudioDeviceType(android.media.AudioDeviceInfo.TYPE_USB_DEVICE)).isTrue()
        assertThat(isUsbDacAudioDeviceType(android.media.AudioDeviceInfo.TYPE_USB_HEADSET)).isTrue()
        assertThat(isUsbDacAudioDeviceType(android.media.AudioDeviceInfo.TYPE_USB_ACCESSORY)).isTrue()
        assertThat(isUsbDacAudioDeviceType(android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)).isFalse()

        assertThat(shouldBypassEffectsForDac(disableEffectsOnDac = true, usbDacConnected = true)).isTrue()
        assertThat(shouldBypassEffectsForDac(disableEffectsOnDac = true, usbDacConnected = false)).isFalse()
        assertThat(shouldBypassEffectsForDac(disableEffectsOnDac = false, usbDacConnected = true)).isFalse()
    }
}
