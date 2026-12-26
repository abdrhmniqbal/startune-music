package com.startune.music.data.service.player

import androidx.media3.common.C
import androidx.media3.common.Player
import com.google.common.truth.Truth.assertThat
import com.startune.music.data.model.AudioOutputMode
import org.junit.jupiter.api.Test

class TransitionTargetPolicyTest {

    @Test
    fun resolveNextTransitionIndex_respectsShuffleOrderViaPlayerNextIndex() {
        val next = resolveNextTransitionIndex(
            currentAbsoluteIndex = 2,
            queueSize = 10,
            repeatMode = Player.REPEAT_MODE_OFF,
            playerNextIndex = 7,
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
        )

        assertThat(next).isEqualTo(4)
    }

    @Test
    fun resolveNextTransitionIndex_returnsUnsetAtQueueEndWithRepeatOff() {
        val next = resolveNextTransitionIndex(
            currentAbsoluteIndex = 9,
            queueSize = 10,
            repeatMode = Player.REPEAT_MODE_OFF,
            playerNextIndex = C.INDEX_UNSET,
        )

        assertThat(next).isEqualTo(C.INDEX_UNSET)
    }

    @Test
    fun hasTimeToRescheduleTransition_needsTwoSecondsOfSongLeft() {
        assertThat(hasTimeToRescheduleTransition(180_000L, 170_000L, 1f)).isTrue()
        assertThat(hasTimeToRescheduleTransition(180_000L, 179_000L, 1f)).isFalse()
        assertThat(hasTimeToRescheduleTransition(180_000L, 176_000L, 2f)).isTrue()
        assertThat(hasTimeToRescheduleTransition(180_000L, 177_000L, 2f)).isFalse()
        assertThat(hasTimeToRescheduleTransition(C.TIME_UNSET, 0L, 1f)).isTrue()
    }

    @Test
    fun crossfadeEndHold_resumesOnlyThePauseTheCrossfadeCaused() {
        val hold = CrossfadeEndHold()
        hold.onPlayWhenReadyChanged(
            playWhenReady = false,
            reason = Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM,
            sleepTimerPausesAtEnd = false
        )
        assertThat(hold.isHeld).isTrue()
        assertThat(hold.release(sleepTimerPausesAtEnd = false)).isTrue()
        assertThat(hold.isHeld).isFalse()

        hold.onPlayWhenReadyChanged(
            playWhenReady = false,
            reason = Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST,
            sleepTimerPausesAtEnd = false
        )
        assertThat(hold.isHeld).isFalse()

        hold.onPlayWhenReadyChanged(
            playWhenReady = false,
            reason = Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM,
            sleepTimerPausesAtEnd = true
        )
        assertThat(hold.isHeld).isFalse()
        assertThat(hold.release(sleepTimerPausesAtEnd = true)).isFalse()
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

    @Test
    fun processingBypassPolicy_bitPerfectUsbBypassesWithoutDacOrToggle() {
        // Bit-perfect output means no processing, whether or not a DAC is connected
        // yet and whether or not the DAC effects toggle is on.
        assertThat(
            shouldBypassProcessing(
                disableEffectsOnDac = false,
                usbDacConnected = false,
                audioOutputMode = AudioOutputMode.BIT_PERFECT_USB,
            )
        ).isTrue()
        assertThat(
            shouldBypassProcessing(
                disableEffectsOnDac = true,
                usbDacConnected = true,
                audioOutputMode = AudioOutputMode.SYSTEM_DEFAULT,
            )
        ).isTrue()
        assertThat(
            shouldBypassProcessing(
                disableEffectsOnDac = true,
                usbDacConnected = false,
                audioOutputMode = AudioOutputMode.PCM_FLOAT,
            )
        ).isFalse()
        assertThat(
            shouldBypassProcessing(
                disableEffectsOnDac = false,
                usbDacConnected = true,
                audioOutputMode = AudioOutputMode.SYSTEM_DEFAULT,
            )
        ).isFalse()
    }
}
