package io.github.muserooms.service

import io.github.muserooms.muse.protocol.AvatarAssets
import io.github.muserooms.muse.wakeword.WakeSensitivity

/** Starts a caption paragraph that the user said; Muse's paragraphs carry no mark. */
const val USER_LINE = '\u2063'


enum class ScreenStage {
    SETUP,
    STANDBY,
    CALL,
}

enum class CallPhase {
    IDLE,
    CONNECTING,
    WAKING_VM,
    LISTENING,
    THINKING,
    SPEAKING,
}

enum class ErrorSeverity {
    NONE,
    NETWORK_WARNING,
    AUTH_REQUIRED,
}

data class MuseRoomsUiState(
    val initialized: Boolean = false,
    val hasMicPermission: Boolean = false,
    val bleName: String = "MuseGadget------",
    val nodeId: String = "gadget-------",
    val hasSdkToken: Boolean = false,
    val sdkTokenFingerprint: String = "Not set",
    val sdkTokenMasked: String = "",
    val isPaired: Boolean = false,
    val needsPairingRepair: Boolean = false,
    val pairedOwnerKey: String = "",
    val chats: ChatTargets? = ChatTargets(),
    val activeChatName: String = "",
    val pairedUsername: String = "",
    val museName: String = "Muse",
    /** A fixed time for the clock in a screenshot preview (ACTION_PREVIEW_UI clock); null shows the real time. */
    val previewTime: java.time.LocalDateTime? = null,
    val linkConnected: Boolean = false,
    /** The device has a working network (validated); false while Wi-Fi is away. */
    val networkUp: Boolean = true,
    /** The link waits for Muse's VM to wake (it rests); a call wakes it, so talk stays allowed. */
    val linkResting: Boolean = false,
    val suspendedVmId: String? = null,
    val linkStatusText: String = "Unpaired",
    val pairingWindowOpen: Boolean = false,
    val pairingRemainingSec: Int = 0,
    val pairingStatusText: String = "",
    val wakeWordEnabled: Boolean = true,
    val wakeSensitivity: WakeSensitivity = WakeSensitivity.DEFAULT,
    val wakeListeningActive: Boolean = false,
    val hardwareMicMuted: Boolean = false,
    /** Muted with the red light turned off (a short press while muted): the owner wants it quiet. */
    val micMuteQuiet: Boolean = false,
    /** Resting: the screen sleeps, with Muse's sleeping clip. */
    val resting: Boolean = false,
    /** How long a call waits through silence before hanging up: 0 short, 1 standard, 2 long. */
    val silenceLength: Int = 1,
    /** The phone that must be connected over Bluetooth for talk; empty when talk is always allowed. */
    /** The "talk only while the set device is connected" switch. */
    val phoneRequired: Boolean = false,
    val phoneName: String = "",
    val phoneConnected: Boolean = false,
    /** The phone's call as the screen shows it, or null. */
    val callFace: io.github.muserooms.phone.CallFace? = null,
    /** The set iPhone's calls. */
    val phoneCalls: PhoneCalls = PhoneCalls(),
    /** The owner's "connect automatically" switch, and whether this install may do it (privileged). */
    val phoneAutoConnect: Boolean = false,
    /** Phone calls taken here are recorded, for a summary by Muse. */
    val recordCalls: Boolean = false,
    /** The call that goes on now is being recorded. */
    val callRecording: Boolean = false,
    val phoneCanReach: Boolean = false,
    /** Resting after idle time still hears the wake word; resting from the top button does not. */
    val restListens: Boolean = false,
    val micRms: Int = 0,
    val callPhase: CallPhase = CallPhase.IDLE,
    val transcriptText: String = "",
    val hangupSeconds: Int = 0,
    /**
     * The first words after the wake word were a short request the device could not read itself:
     * for a moment the screen keeps the conversation card closed, in case Muse runs it as a
     * quick action and the call closes.
     */
    val quickPending: Boolean = false,
    /** The phone call waits while the owner talks to Muse. */
    val phoneHeld: Boolean = false,
    val pinnedNotice: String = "",
    /** Muse's voice from `sound.speak` is playing: the room shows Muse talking. */
    val museSpeaking: Boolean = false,
    /**
     * Muse is calling the owner (`muserooms.call`) and nobody has answered yet: the ring card shows,
     * first while Muse's recorded message plays, then over a call that waits for "いいよ" or "だめ".
     */
    val museCalling: Boolean = false,
    /** The owner said yes to Muse's call: its card stays on while the conversation connects. */
    val museConnecting: Boolean = false,
    /** This conversation answers Muse's call: it opens straight away, on the right. */
    val museCallTalk: Boolean = false,
    /** What Muse is calling about, for the ring card. */
    val museCallTopic: String = "",
    val videoCallEnabled: Boolean = false,
    /**
     * Push-to-talk instead of a realtime call: the owner records a voice note, it goes over
     * the chat (no call admission), and Muse's reply is shown and spoken. The owner's
     * setting, kept across restarts by [PttMode].
     */
    val pttMode: Boolean = false,
    /** Push-to-talk is armed on the talk card: its button, status line and reply area are live. */
    val pttOpen: Boolean = false,
    /** A push-to-talk recording is being taken now. */
    val pttRecording: Boolean = false,
    /** A push-to-talk note has been sent and its reply is still on its way. */
    val pttSending: Boolean = false,
    /** What the talk card's push-to-talk line says: hold to talk, recording, sending, or what went wrong. */
    val pttStatus: String = "",
    /** Muse's last reply, in the talk card's push-to-talk reply area. */
    val pttReply: String = "",
    /**
     * The push-to-talk exchanges on the talk card, oldest first: the owner's words and
     * Muse's reply, a question over its answer. Kept while the app runs — the card
     * folding away and coming back keeps them; a fresh start begins empty, as [pttReply]
     * always did. At most [MAX_PTT_TURNS]; a note whose send failed never joins them.
     */
    val pttTurns: List<PttTurn> = emptyList(),
    val avatarAssets: AvatarAssets = AvatarAssets(),
    /** Muse's avatar is being fetched and none is on the device yet (right after pairing). */
    val avatarLoading: Boolean = false,
    val liveVideoActive: Boolean = false,
    val liveVideoWidth: Int = 0,
    val liveVideoHeight: Int = 0,
    val videoTransport: String = "",
    val errorSeverity: ErrorSeverity = ErrorSeverity.NONE,
    val errorMessage: String = "",
    val setupOverrideStep: Int? = null,
    val postHangupGuardUntilElapsedMs: Long = 0L,
) {
    /**
     * A push-to-talk exchange is under way on the talk card: a recording is being taken, a
     * sent note is waiting for its reply, or the reply is being read aloud. While it lasts
     * the card stays up; it only folds away once the exchange is over and untouched a while.
     */
    val pttBusy: Boolean get() = pttOpen && (pttRecording || pttSending || museSpeaking)

    internal fun observeVm(owner: String, vmId: String, suspended: Boolean): MuseRoomsUiState {
        if (!isPaired || pairedOwnerKey != owner || linkConnected) return this
        // Keep the notice until the control link registers, even if the VM is already starting.
        if (suspendedVmId == vmId) return this
        if (!suspended) return copy(suspendedVmId = null)
        return copy(suspendedVmId = vmId, errorSeverity = ErrorSeverity.NONE, errorMessage = "")
    }

    /**
     * Muse cannot be reached now: paired, but the control link is down and not because the VM rests
     * (a call wakes a resting VM) or a re-pair is needed (that has its own screen). The mark is grey
     * then, and a conversation does not start.
     */
    val linkBlocksTalk: Boolean
        get() = isPaired && !linkConnected && suspendedVmId == null && !linkResting &&
            errorSeverity != ErrorSeverity.AUTH_REQUIRED

    /** Grey and still trying: the network is up, so the link is on its way (moving grey mark). */
    val linkConnecting: Boolean get() = linkBlocksTalk && networkUp

    val effectiveStage: ScreenStage
        get() = when {
            callPhase != CallPhase.IDLE -> ScreenStage.CALL
            setupOverrideStep != null -> ScreenStage.SETUP
            !hasSdkToken || !isPaired -> ScreenStage.SETUP
            else -> ScreenStage.STANDBY
        }

    val effectiveSetupStep: Int
        get() = setupOverrideStep ?: if (!hasSdkToken) 1 else if (!isPaired) 2 else 3
}
