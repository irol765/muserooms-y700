# Changelog

All notable changes to this fork are recorded here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/). Releases are on
[GitHub Releases](https://github.com/muserooms/android/releases). For every difference from
[nuitsjp/echo-muse](https://github.com/nuitsjp/echo-muse), see
[docs/ja/fork-changes.md](docs/ja/fork-changes.md) (Japanese).

## [Unreleased]

## [0.5.8] - 2027-01-01

A build of this fork for the Lenovo Legion Y700 (TB320FC, 2560x1600) only; not an upstream release.

- The volume is the owner's again. The app's automatic volume management is taken out
  whole: nothing raises the voice call stream to follow the music (`syncVoice`), nothing
  turns the music down while Muse talks or speaks (`duck`/`restore`), nothing takes a
  step off the music for the voice (`makeRoom`, the `top` cap), and Muse's voice is no
  longer turned up to a song's loudness (`LoudVoice` and its learned lift are gone, with
  the trims that fed the recorded voice's player volume and the chimes' volume).
  Muse's voice, the recorded voice and the chimes play on their stream at the level set
  for it, and the music keeps its level through a conversation. `CallVolume` keeps only
  the music's own level for the controls that set or show it, the music's fade-out, and
  the phone-call mute marker. On the phone, the caller's loudness now reads the voice
  stream as it is and the volume keys move that stream directly; a call no longer has
  its volume set for it at the start. The volume keys, the on-screen volume, and the
  volume commands work as before, as the owner's own settings. Documents that described
  the old behaviour (bluetooth-music, user-guide, fork-changes) are corrected with it.
- Updates come from this fork's own releases now. `UPDATE_REPOSITORY` in
  `app/build.gradle.kts` names `irol765/muserooms-y700` instead of the upstream
  `muserooms/android`, so the in-app updater looks for, downloads and verifies the
  releases this fork itself publishes.
- The fork's version numbers are plain three-part numbers from this release on.
  The `-y700.N` suffix is gone: the updater reads a version as three numbers and
  could make nothing of `0.5.0-y700.8`, so no update could ever have been found.
  The volume change above was first built and tagged as 0.5.0-y700.8; that build
  was not delivered on its own, and this release supersedes it.

## [0.5.0-y700.7] - 2026-12-31

A build of this fork for the Lenovo Legion Y700 (TB320FC, 2560x1600) only; not an upstream release.

- Push to talk reads as a chat. Muse's reply now sits in a bubble of the same make as
  the question's, on the left against the owner's on the right, where it lay in the
  open before: a pair of bubbles to an exchange, turn under turn. And the question's
  words are cleaned before they show — the transcript the stream carries can bring the
  platform's attachment reference with it (`[file:audio/wav workspace/…/voice_note-….wav]`),
  machine text that is not anything the owner said; the known attachment shapes (file,
  image, audio, video) come out, and a question with no words left takes the "Voice
  message" stand-in. The transcript tap's subscription and receipt matching are
  untouched, and the turns' twenty-keep and scrolling are as they were. Nothing else
  changes: the full-panel window and the widgets' real-resolution drawing of the last
  build stand as they were.


## [0.5.0-y700.6] - 2026-12-31

A build of this fork for the Lenovo Legion Y700 (TB320FC, 2560x1600) only; not an upstream release.

- The room fills the whole panel. The app hid the system bars but had never opted into
  drawing under them, so on the Y700 the window stopped below the status bar's strip:
  a dark band at the top, and a window some 90 px shorter than the 1599 px the geometry
  reads from the maximum window metrics. Shorter by that much, the scene's sideways
  room fell below the standby and talk rest shifts, and the shifted scene showed the
  room view's edge colour at the sides. The window now takes the full panel
  (`setDecorFitsSystemWindows(false)`, the cutout at the short edges). No pan target,
  rest shift or geometry formula changed; on the Echo Show 5 the window already filled
  its panel, so nothing changes there.
- Push to talk reads as a conversation. The talk card keeps the exchanges as turns —
  the owner's words in a quiet bubble on the right, Muse's reply in the open under it,
  turn under turn in a list that scrolls when it outgrows the card — where a lone reply
  floated before. The owner's words never come back in the chat result (`ChatResult`
  holds only Muse's replies, and the turn machinery drops the user's rows), so a
  second subscription on the same chat watches the raw stream for them — the note's
  own message, and the transcript riding with later events — and the delivery matches
  what it caught against the send's receipt; a note whose words never show gets a
  "Voice message" line (`ptt_voice_note`, four languages) instead of an empty question.
  At most twenty turns are kept, in memory only: the card folding away and coming back
  keeps them, a fresh start begins empty, and a note whose send failed never joins
  them. The status line and the hold-to-talk pill are unchanged. No SDK change.
- Widget pages are drawn at the panel's real resolution. A widget page is made for its
  card's 448 CSS px, but the card sits in a layer the canvas scale enlarges — 2.67
  times on this screen — so the page was rasterized at some 448 px across and stretched
  over the 1195 px the card really takes, and its text went soft. `bindWidget` now lays
  the WebView out at the card's real pixels and shrinks the view itself back by the new
  `ScreenGeometry.counterScale`: the page's CSS size and the view's place are unchanged,
  only the raster grows to the panel's own. At the Echo Show 5's scale of 1 nothing
  changes. `ScreenGeometryTest`, `PttTurnsTest` and `PttTranscriptTest` cover the new
  geometry and the turn keeping. One CI fix is in with them: the transcript tap first
  read `ChatReceipt.userIds`, which is internal to the SDK, and now builds the set from
  the receipt's two public ids.
- Checked by CI (unit tests, lint, build) only so far: this build's acceptance frames —
  the room filling the panel on standby, a few push-to-talk turns in the card, a widget
  up close — need the tablet itself and are still to come from the owner.

## [0.5.0-y700.5] - 2026-12-31

A build of this fork for the Lenovo Legion Y700 (TB320FC, 2560x1600) only; not an upstream release.

- Push-to-talk moves into the talk card. The full-screen note page — a 760x400 card over a
  veil in the middle of the screen — is gone: the standby tap, a tap on the card and the
  wake word now bring up the talk card on the right, which carries a reply area of its own,
  a status line and the hold-to-talk pill; Muse's reply is shown there and spoken as
  before. The reply area is push-to-talk's own: the reply is not merged into the call
  transcript the captions scroll in.
- The talk card stays up while an exchange is under way: recording, waiting for the reply
  and the reply being read aloud each hold it past its usual minute of quiet, each step of
  the exchange starts that minute over, and the card going away closes push-to-talk with
  it, as the page's close button did.
- `beginPttRecording` is no longer gated on a page being open — the card's button arms as
  it starts — and a sent note shows in the UI state (`pttSending`) while its reply is on
  its way. The page's `ptt_title` and `ptt_close` strings are removed in all four
  languages. No SDK change.
- Checked by CI (unit tests, lint, build) only so far: this change's acceptance frames —
  standby, the swipe to the card, talking in the card, the reply in the card — need the
  tablet itself and are still to come from the owner.

## [0.5.0-y700.4] - 2026-12-31

A build of this fork for the Lenovo Legion Y700 (TB320FC, 2560x1600) only; not an upstream release.

- Push-to-talk conversation style, merged from the `ptt-mode` branch: a settings
  choice next to the call mode — live call, or push to talk. In push-to-talk the standby tap
  and the wake word open a note page instead of starting a call; holding its button records a
  voice note that goes over the chat (`LinkSession.sendAndWait` with `ChatMessage.Voice`, no
  call admission), and Muse's reply is shown on the page and spoken through the voice
  service's TTS stream. The choice is kept across restarts. No SDK change.
- First check on a real device, not yet verified: the note is recorded and sent as a 24 kHz WAV,
  this app's capture rate. Whether the voice service takes that rate is untested — the gadget
  board sends 16 kHz. If it refuses the note, a 24 to 16 kHz resample follows in a patch build.

## [0.5.0-y700.3] - 2026-12-31

A build of this fork for the Lenovo Legion Y700 (TB320FC, 2560x1600) only; not an upstream release.

- The standby widget card hangs under the clock (`ScreenGeometry.widgetBox`, WK-424 P3). It stood on the
  panes' bottom line, so on the Y700's 600-unit canvas it sank 120 units below its Echo Show 5 place; it
  now hangs 48 units under the clock's bottom, at 178 on both panels. The full column still fills down
  to the bottom line.
- The call stage visualizer keeps the Echo Show 5's proportions (`ScreenGeometry.stageDp`, WK-424 P4).
  Its dp multiplied by the panel's own density inside the already-scaled canvas; on the Y700 (density
  2.5, 400 dpi, measured on the device) the bars and dots came out about twice too fat. The factor is
  pinned to the Echo reference density (1.21875), so the pixel sizes are the Echo ones.
- The temporary readouts are removed. The display metrics line and the last call's forensics line, which
  the y700.1 and y700.2 builds carried so the Y700's real density and the call setup's failure point
  could be reported from photos, are gone from this build, as those sections recorded they would be.

## [0.5.0-y700.2] - 2026-12-31

A build of this fork for the Lenovo Legion Y700 (TB320FC, 2560x1600) only; not an upstream release.

- Temporary: the display metrics readout moved from the setup screen to the foot of
  the settings device page, so the owner can report the Y700's real size and density from the settings
  without walking the setup again. It is still removed before any final build.
- Temporary: the settings device page also keeps the last call's forensics: the
  furthest stage the call setup reached, the branch that ended the call, and what the server or the
  session returned, in its own words, kept on disk so a call that drops the moment it connects can
  still be read from a photo of the settings. Removed before any final build, with the readout above.

## [0.5.0-y700.1] - 2026-12-31

A build of this fork for the Lenovo Legion Y700 (TB320FC, 2560x1600) only; not an upstream release.

- Full-screen web pages fit the panel (`ScreenGeometry.webPageScaling`, WK-424 P1). A page reads the display
  density as its devicePixelRatio, so on the Y700 pages grew by that factor and ran off the screen. The web panel
  now takes the wide viewport and overview fit the widget pages already used, and starts at the scale that makes
  a page cover the same part of the screen as at the Echo Show 5's density.
- The setup screen's buttons stand under the help text (`ScreenGeometry.setupActionsY`, WK-424 P2). They were
  pinned to the bottom of the design canvas, which is 600 units tall on the Y700, and sank far from the text.
- Temporary: the setup screen shows the display's real size and density in small type at the bottom,
  so one photo of this build can report them. It is removed before any final build.

## [0.5.0] - 2026-12-30

- Muse's voice is as loud as music at the same volume. Songs are made much louder than speech, so the voice sounded small beside them,
  even with no music on. The app measures the voice as it plays and turns it up, by at most 14 dB, without distortion
  (`VoiceLift`). Recorded messages (`sound.speak`, `muserooms.call`) are turned up by as much.
- Muse's voice follows every step of the volume. Its stream has 5 steps and the music 15, so at some volumes it was about 5 dB
  too quiet or too loud (`VoiceSteps`).
- Music plays one level lower than before beside the voice, and its top is one level lower (about 3 dB on an Echo Show 5). The volume
  is taken down by a level once, at the update; the voice stays as loud (`CallVolume.top`, `VoiceSteps.ABOVE_MUSIC`).
- The other side of a phone call is as loud as Muse. It was not turned up, and with the 5 steps of the call volume it was often
  5 dB too quiet besides. The volume keys move it in the music's small steps instead of up to 14 dB at once (`CallLoudness`).
- The owner's own wake word works in a phone call. Only "Hey Muse" did (`OwnerWakeEar`).
- The screens are translated into Chinese, Simplified (`zh-CN`) and Traditional with Taiwan's wording (`zh-TW`), and so are the
  documents for people who use the app (`docs/zh-CN/`, `docs/zh-TW/`). Quick actions, the words that end a conversation or a phone
  call, and the answers to a question on the screen are understood in Chinese. A permission takes only a whole answer (`ChineseAnswers`).
- Muse settles whom to call (`phone.call`). When several people or numbers match, nobody is called and Muse gets them (`result: choose`),
  after the question about the contacts, and asks the owner in the conversation. The list to choose from on the screen is gone. The
  one person then shows on the call card, which takes the conversation's place, with "Cancel" and "Call"; a yes or no said aloud
  counts as before.
- The sample screens for pictures (`ACTION_PREVIEW_UI`) are in the language of the screen (`PreviewSamples`), and sample notices are not kept.
- The list of quick actions names a widget in the language of the screen. In English it showed the Japanese word, such as 天気.

## [0.4.1] - 2026-12-29

- The update check no longer uses GitHub's API, which takes 60 requests an hour from all devices of a network together. Past that,
  the check said it failed, and Update did not install. It reads the address of the latest release's page and `SHA256SUMS` instead.
- GitHub is asked for a new version at most once a minute, by the settings, Muse (`muserooms.update`) and an update together. "Check"
  is off meanwhile, and Muse gets the last answer.
- An update started by hand or by Muse that did not work says so on the screen. It ended without a word, after "Updating". A failed
  check is logged.
- Music goes at least 18 dB under Muse's voice in a conversation. At low volumes it went down by 9 dB only, and drowned the voice.

## [0.4.0] - 2026-12-29

- A wake word of the owner's own that listens to their voice. The owner asks Muse for one. Muse asks which word, and for permission to
  run the training program, [muserooms/wakeword](https://github.com/muserooms/wakeword) v0.1.1, on the owner's computer or on its VM.
  A card leads the owner through 25 lines to say (`wakeword.record`). Muse trains the word from the recordings, calls the owner when it is
  done (`muserooms.call`), and brings the word back (`wakeword.add`). Sending the recordings and changing the wake word each need a press
  on the screen. `wakeword.status`, `wakeword.send` and `wakeword.delete_recordings` go with it, and `muserooms.guide` has the topic wakeword.
  The app runs the word (`OwnVoiceDetector`, about half of one core on an Echo Show 5) in place of "Hey Muse", and has a settings row to
  switch between the two. Recordings and the word are encrypted and go with the pairing. In a phone call "Hey Muse" stays the word.
  The speech model it runs on is fetched and checked when a word is added; it is not in the app. For developers: `ACTION_VOICE` and `ACTION_WAKE_WORD`.
- In the settings, the choices of a row (sensitivity, talk mode, silence, sleep, scene size) are joined in one control, and the
  wake word is picked from a list.
- Words said right after the wake word reach Muse ("Hey Muse, play music" in one breath). The start sound cut off about the
  first 0.6 seconds; it now plays only when nothing follows the wake word (`WakeOpening`).
- The wake word is heard about a second sooner after a conversation.
- LiteRT (TensorFlow Lite) is a new dependency, for that model. Native libraries are compressed in the APK.

## [0.3.5] - 2026-12-29

- The card with the last conversation scrolls, so all that is kept of it can be read back. Touching it to scroll
  started a new conversation. A tap still does.
- The list of people to choose from before a call has more room between its rows.
- The iPhone's calls on the Echo Show (0.3.4) can now be set up by anyone with an Echo Show 5, 1st generation, with
  `setup-calls` of [muserooms/echo](https://github.com/muserooms/echo) v0.2.0; the documents and the list of what is new say so.
- `docs/features.md`: a tour of the features with their screens. `ACTION_PREVIEW_UI` has `phone_ringing`,
  `phone_calling`, `phone_talking` and `muse_calling` for them, and `clock` shows the name as Muse.
- The line with the track playing no longer lies over that card.
- A conversation that opens with a long text goes on to its newest line. It could stay at the first one.

## [0.3.4] - 2026-12-29

- A ringing iPhone wakes the screen from rest. The card with the caller was there, but hidden on the dimmed
  screen. When the ringing stops and nobody touched the screen, it goes back to rest.
- The incoming call card goes away when you answer. It stayed until the call ended, and also came up for a
  call made from the iPhone. During the call the music stays off, as while it rings, and Muse does not listen unless the call is taken here (below).
- The screen edge no longer flashes red, and the Muse mark no longer turns red, when another app takes the
  microphone. Android gives MuseRooms silence then, which was taken for a switched-off mic.
- Groundwork for taking the iPhone's calls on the Echo Show itself (the `phone` package): answering, hanging up,
  both ways of the sound, and a card for the call with the caller's number, and with buttons to answer or decline, then to mute, end the call
  or move it to the iPhone. It does nothing yet on an ordinary device: it needs a system service, `callaudio`,
  that is not released. There the card still only tells who is calling. The sound of a call
  is carried at 16 kHz, so voices are clearer, and waits less in the app. The call has the microphone to itself, in
  the device's own setting for calls. A howl between two phones in one room is taken out.
- The card of a call made from the iPhone names the other end, from the iPhone's contacts, on an Echo Show set up to
  take calls. Muse can look someone up in them (`phone.contacts`) when
  you allow it, once or from now on, and gets only the people who match.
- Muse can read the iPhone's calls, made, answered and missed (`phone.calls`), when you allow it, once or from now on.
  An Echo Show set up to take calls has the iPhone's own list, up to 100 of each; others have the last 7 days.
- The settings have "Muse access" under "Phone": the iPhone's notifications, the call history and the contacts, each
  with what you allowed. `phone.notifications` no longer includes calls, nor other apps' notifications of a call; they are in `phone.calls`, asked about by itself.
- Music that a phone call stopped plays on 2 seconds after the call, unless it was changed on the device or by Muse meanwhile.
- Music over Bluetooth follows its sound (Android's list of what plays) where that differs from the phone's last word: after
  a call the iPhone can stop telling the track and whether it plays. The buttons then sent "pause" whatever was pressed.
  MuseRooms notices this in silence, and connects the music (not the calls) anew, which brings the track back.
- The play button changes at once when pressed; the iPhone's sound can take seconds to follow.
- The music card is no longer kept away for good when the music plays on right after a call, and comes when asked for.
- A caller's name and photo appear during the ring when the contacts are still being copied as it begins.
- The history of the iPhone's notifications and calls is encrypted on the device (AES-256-GCM, key in Android Keystore). One
  kept in plain text by an older version is encrypted when the app starts.
- In a conversation's captions the user's words stand where they were said. They were put above any reply that had begun
  less than 8 seconds before, also when they were an answer to it. Their place is now kept when Muse takes them in.
- During a conversation MuseRooms follows its chat (`/chat/subscribe`, over the control link) and puts what Muse writes there
  into the captions, unless Muse said the same. The Muse app's notification of a message that is in the captions gets no card;
  it stays in the history.
- The music player shows in a conversation. It counted as due only for its few seconds at the front of the home screen, which
  a conversation never started. `widget.show` and `widget.hide` take `music_player`, `widget.list` names it (`built_in`), and
  `media.play` shows it also when the music plays already. `media.show_queue` works in a conversation too.
  Its buttons and playlist take taps there as well (any tap used to close it), and it stays for 20 seconds after a touch.
- Quick actions know the music player: "Hey Muse, show the music player" (音楽プレイヤー表示して, 音楽のウィジェット表示して) shows it on
  the left of the home screen without a conversation. It also stays for its time when the conversation it was asked for in ends.
- `sound.speak` during a conversation tells Muse to write the message in its chat instead, where it shows at once.
- The talk card shows one line, "Tap to talk to" and the avatar's name, instead of two.
- App icons on notifications are looked up in the App Store of the owner's country too (language, then time zone). Apps
  sold only there had no icon.
- The call card shows the photo from the iPhone's contacts. "Use iPhone" moved to the card's top corner.
- Calls taken on the Echo Show can be recorded, for Muse to summarise when you ask (`phone.recording`): with "Record" on
  the call card, or every call once you turn that on in the settings. The last 5 recordings stay on the device for 24 hours, and go to Muse only when you allow it.
- Muse has a guide to the iPhone's notifications, calls and contacts (`muserooms.guide`, topic phone).
- The call history that Muse can read, once you allow it, now has one entry for each call: whether you answered,
  how long you talked, and the number where the hands-free connection gives it. It had one entry for the ring and
  one for the talk, and did not say what came of the call.
- Touching the room while the call card is up no longer opens the talk card behind it, to show when the call ends.
- On a phone, or another device with an earpiece, Muse's voice comes from the loudspeaker. It came from the
  earpiece. It follows the media volume there.
- The labels and messages use the standard wording of an app, in English and Japanese.
  The phrase list no longer suggests "louder" by itself, which did not work without "volume".
- Dates, plurals and lists follow the language of the device, and Android 13 and later offers the app's languages
  in its settings. The build fails when a language lacks a text.
- Muse can call someone through the iPhone when you ask (`phone.call`), on an Echo Show set up to take calls. The screen
  asks you every time, with the name and number, and a card shows the call from dialing to its end. It does not call
  emergency numbers. Muse can also end a call, or decline one that rings (`phone.hang_up`).
  "Hey Muse" works in a call that is taken here, and the call is held while the owner talks to Muse: the other person is
  not played and hears nothing. A "Hey Muse" they say is
  ignored. The call card has a button for it too.
- Music fades out in 0.4 seconds before it is paused, by voice, by Muse or on the card.
- "What's new" in the settings tells what changed in each version, in plain words; Muse reads the same with
  `muserooms.history`, for all versions, one, or those since one, with the commands behind each change, and is told of it
  after an update. On an Echo Show set up to take calls, Muse also reads there what is still in development.
  Releases start with it. It is written in `docs/whats-new.md` and `docs/ja/whats-new.md`.
- The standby screen no longer shows the chat's name at the top right.
- The music card shows the pause button, and pauses, while the phone plays at another speed such as 2x. It showed
  the play button when the phone reported that as fast forward. The time and the bar follow
  the real speed, which is measured, as the phone does not tell it.
- Muse's voice keeps its loudness after a phone call. Android's Bluetooth could leave it at the lowest volume.

## [0.3.3] - 2026-12-28

- The "Latest" button fades away as soon as you scroll back down to the newest words; it stayed for
  four seconds.

## [0.3.2] - 2026-12-28

- Scrolling back through a conversation stops at its first line. It ran on into the blank space above
  the words. A conversation that already fits in the card no longer shows the "Latest" button when dragged.
  That button is now a dark pill centered beside the hang-up button; it was bright blue and covered part of it.
  Words fade to clear at the top and bottom of the card while there is more to scroll to; they were cut off there.
- The setup screen for the SDK token points to the guide in muserooms/echo; it named a script that is no longer
  in this repository.
- The device side moves to its own repository, [muserooms/echo](https://github.com/muserooms/echo):
  the scripts (`install-system-app.sh`, `install-webview.sh`, `set-sdk-token.*`), the system
  overlays and their steps. Its `setup-kiosk.sh` makes an Echo Show running LineageOS a MuseRooms
  kiosk in one command, with only `adb` and `curl`. This repository keeps the app.

## [0.3.1] - 2026-12-28

- A yes to Muse's call written in kanji or katakana ("良いよ、どう？", "イイヨ", "オッケー") is
  taken as a yes; it was taken as a no. "今はいいよ" is a no.

## [0.3.0] - 2026-12-28

- When the device you set is an iPhone ("Share System Notifications" on the iPhone), the Echo Show
  shows its calls and notifications. While it rings, a card in the conversation window shows who is
  calling, with what the iPhone shows under the name; the iPhone's music pauses and its ringtone is
  not played or shown as music; a conversation with Muse waits, and one in progress ends. Muse can
  make an optional "incoming" animation for the room. Notifications show over the clock, two at a time with
  the app's icon, for 8 seconds or until swiped up. In the settings, "iPhone notifications" turns
  them off for each app; an app that is off is neither shown nor kept. The history (7 days, up to
  500) stays on the device. When Muse asks for it with `phone.notifications`, the screen asks the
  owner first ("Deny", "Allow once", "Always allow"), who can also answer by voice. A widget asking
  for hosts gets the same question, during a call too; "Allow once" lasts until Muse saves it again.
  A yes on the screen asks for the PIN as before; a yes by voice counts only when no PIN is needed. A new
  notification wakes the screen from rest once; it rests again when the notifications are gone.
- The room brief lets Muse's body differ from the reference by about 6% of its height (24 px on
  this screen) before remaking a clip, and remakes a clip at most twice, so making a room takes fewer
  rounds.
- The room's state loops are now named connect, listen, think, speak and sleep. Clips saved under the
  older names (connecting, waking, listening, thinking, working, speaking, sleeping) are renamed on
  the device, with no new upload.
- "Hey Muse" plays the connect sound of Muse's own apps right away, as a tap does, in place of the
  short tick and the later connect sound.
- After an update, MuseRooms tells Muse once in the device's own chat to read the room's guides
  again, and the device guide names the version, so Muse answers from what the room can do now.
- Muse can call the owner with `muserooms.call` when it wants to talk something over. The Echo
  Show rings with the avatar's name and the topic and plays Muse's recorded call-out, with what it
  is about in a few words; Muse writes the same words in the chat first, so its log starts there.
  Then the microphone opens for 15 seconds: only a yes ("いいよ", also "いいよ、どうした？") goes on as the
  conversation, in the same call; "no", anything else or silence ends the call. The answer button
  starts it at once. The conversation stays open on the right from the ring to its end.
- When the iPhone stops its music for a moment (a notification's sound), Muse's music loop in the
  room keeps playing instead of jumping back to the main loop.
- `sound.speak` is now the app's own command and only tells the owner something. Muse's voice plays
  at the call volume, and music from the phone goes down while it plays.
- Muse Gadget SDK v0.8.2.
- The settings now list their groups down the left (Talk, Voice commands, Phone, Screen, Muse, This
  device) and show the chosen group's rows on the right.
- The cards on the room (widget, conversation, call) no longer have a border. With a widget shown,
  the date sits beside the time.
- While MuseRooms is connecting to Muse, the gray mark has light running across it; with no Wi-Fi it
  stays still. A conversation no longer starts while the mark is gray: the edge flashes red and it
  tries to connect again at once. A resting Muse VM shows the white mark, and a conversation still
  wakes it.
- Right after the Echo Show starts, the connection to Muse no longer waits out a two-minute retry
  when Wi-Fi comes up a moment later.
- After the Bluetooth app restarts, "Connect automatically" reaches out to the set phone again.
- When only a BLE link to the set phone drops while its music stays connected, MuseRooms no longer
  says the phone is away.
- The Muse mark's moving light no longer stutters.
- A widget now slides in from its own edge of the screen and slides back out to it, as the
  conversation card does.
- A failed command now answers Muse in the official Linux client's shape, a plain message, with the
  muse-gadget-android SDK v0.8.0. The messages that were only a word now say what to do.

- New script `scripts/install-system-app.sh` installs MuseRooms as a system app, so that "Connect
  automatically" can ask the set phone to connect (and `--revert` makes it an ordinary app again).
  See [docs/phone-gate.md](docs/phone-gate.md).
- "Connect automatically" also asks for phone calls (HFP) where they are turned on, besides music.
  It never asks for the phone's Bluetooth tethering. An HFP connection counts as connected for "Talk
  only while the device I set is connected".

## [0.2.2] - 2026-12-28

- New page [docs/rooms.md](docs/rooms.md) (and Japanese): how Muse makes its room with you, with the example pictures.
- The name is written MuseRooms, without a space, on the screen, to Muse and in the documents.
- No more Echo Muse names inside the app: the service is `MuseRoomsService`, log tags start with
  `MuseRooms`, and the notification channel is new (the old one is removed). The key that keeps the
  SDK token and the pairing encrypted is renamed too: on the first start, secrets sealed with the old
  key move to the new one, and the old key is deleted. Nothing to re-enter.
- The device overlays are `MuseRoomsNoBars`, `MuseRoomsVolumePanel` and `MuseRoomsBtCoverArt`; the
  install steps remove the old `EchoMuse…` folders.
- Release signing reads `MUSE_ROOMS_KEYSTORE` and `MUSE_ROOMS_KEY_PASSWORD`, and uses the keystore's
  only key whatever its name.
- A quick request that Muse answers with `widget.show` or `widget.hide` now closes the call, as music
  commands do.
- A quick request in one call no longer keeps the talk card closed in the next call.
- `scene.action` plays the `-night` clip at night, as the home screen does.
- The room's state loop (sleeping, music, speaking) comes back after Muse changes the room.
- A web widget no longer comes back empty after a drag.
- Leaving the settings through Re-pair, the token, or Android settings asks for the PIN next time.
- A tap on the talk card right after a call no longer leaves the screen thinking a call is on.
- The app update asks again just before installing whether a call has started, and drops a failed
  install session.
- Two saves at once (for example a widget and its data) no longer delete each other's download, and
  a widget's settings are written whole, one change at a time.
- The PIN wait is never longer than 15 minutes, even after the clock was changed.
- Wrong `browser.*` arguments answer `invalid_params`.
- The call keeps the device awake for its full length (up to 30 minutes).
- Cleaner shutdown of the screen: web pages, dialogs, and the picture decoder are released.
- Japanese screen text reviewed: shorter labels (for example 「最新：v0.2.1」 instead of
  「最新です」), plain wording, and no spaces between Japanese and English words.

## [0.2.1] - 2026-12-28

- On entering MuseRooms, Muse reads each feature guide to learn what the room can do.
- The clock picks white or deep ink as soon as the room behind changes, and turns deep ink only on a
  really bright wall; each has a strong edge in the other colour so the time always reads.
- The room brief shows Muse an example pair of base pictures (with Jolly, the default Muse character)
  and asks it to put its own avatar in its pictures; the user guide shows the pair too.

## [0.2.0] - 2026-12-28

- Before Muse makes a room, the home screen shows an empty white room with Muse's avatar in the
  middle; it slides left and right like Muse's rooms, and calls keep the same size and height. While
  the avatar downloads after pairing, a ring and "Getting Muse ready" show instead of a blank disc.
- With no widget yet, the left side shows a card on how to ask Muse for one (after the music card
  when that is there).
- Muse makes two base pictures for a room first (the room alone, then with Muse in it, both agreed
  with the owner) and makes the videos from them; the empty room is a rough guide on 960x480.
- Muse knows the device as its room in MuseRooms (ルーム, 部屋 or MuseRooms).
- The app name no longer shows above Muse on the home screen; the clock is always the small one.
- Changing the SDK token to one other than the token used for pairing (such as another Muse account's)
  unpairs at once and deletes the old owner's room, widgets, notices, note and quick actions. Before,
  the old pairing and its data stayed until the app data was cleared.
- The Muse mark on the screen and the connect and disconnect sounds are now included, stated as
  copyrighted works of Meta Platforms, Inc.
- The README no longer warns about Wi-Fi tethering.
- A new app icon: Jolly, from a picture Muse made.
- The app and the repository are now called MuseRooms (was Echo Muse / echo-muse). The release APK is
  `muse-rooms-vX.Y.Z.apk`. The application ID is now `io.github.muserooms` (was `jp.nuits.echomuse`):
  v0.1.x cannot update itself to this version. Uninstall it (after the kiosk "stop it for good" steps
  if you use them), install this one and pair again; nothing carries over. See docs/install.md.
- Updates from GitHub Releases: the app checks 3 minutes after start and every 6 hours, shows a newer
  version on the standby screen, and installs it from the settings (Check, Update), by asking Muse
  (`muserooms.update`), or by itself daily at a set time (3:00 by default; can be off). It installs
  only when the SHA-256 matches SHA256SUMS and the APK is signed with the same certificate, and waits
  for a call to end. Only the release APK as the device owner can update itself.

## [0.1.2] - 2026-12-28

- Muse's room is video (or a picture) only. HTML and three.js scenes are no longer accepted or shown,
  and the scene brief no longer offers them. Widgets are unchanged.
- Up to 100 quick actions can be registered (was 30).

## [0.1.1] - 2026-12-28

### Fixed

- A long reply from Muse could be cut off by the silence timeout: the timer now starts only after
  Muse's reply has fully played. At the call limit, a reply still playing finishes first (up to two
  more minutes). SDK v0.6.5.

### Changed

- A call may run up to 30 minutes (was 5); a quiet call still ends by the silence timeout.

## [0.1.0] - 2026-12-27

The first release of this fork.

### Security

- The settings open only for the owner: at once while the device set for the phone switch is
  connected, otherwise after a passcode of 4 to 8 digits. Allowing a widget's hosts asks the same.
  The passcode is kept as a salted PBKDF2 hash; wrong tries make the next wait longer (30 s,
  doubling up to 15 minutes). ADB can remove it (`ACTION_RESET_PIN`).
- While the kiosk is on, Settings cannot factory-reset the device, boot to safe mode, add or switch
  users, or allow unknown sources.
- The phone switch counts the device as connected only while its A2DP or AVRCP profile is
  connected, not on a bare Bluetooth link, which a device copying the phone's address could raise.
- The SDK token field hides what is typed and keeps it out of the keyboard's learning.
- Each widget page has its own origin (no shared storage). WebRTC is removed before a page runs, in
  every frame it makes; DNS prefetch and service workers are off for widgets.
- An HTML room scene is handed over as text from `https://room.local/`, with no file access.
- The browser opens only http(s) pages, never app links or device files, and downloads nothing;
  unpairing clears its cookies and storage.
- The Muse Gadget SDK from JitPack is checked against SHA-256 hashes (Gradle dependency
  verification); Dependabot no longer bumps it.

### Added

- Documents split for people who use it (`docs/ja/install.md`, recommending the release APK, and
  `docs/ja/kiosk.md` for a dedicated device) and for developers (`docs/ja/development.md`); the
  READMEs are short, with screenshots.
- Releases: a tag builds the signed release APK in GitHub Actions and publishes it with its
  SHA-256 sum (`.github/workflows/release.yml`).
- Screenshots in the README (English and Japanese). The UI preview has a sample clock
  (`ACTION_PREVIEW_UI --es mode clock`) and an English sample conversation; debug builds can show
  the app in another language for screenshots (`ACTION_PREVIEW_LOCALE --es locale en-US`).
- Settings › Room video generation size: Full, or Half (scaled up). At half size Muse makes scenes and clips
  at half the width and height (720x240 on a 960x480 screen), and the device scales them up 2x;
  this uses much less of Muse's video generation allowance. Full is the default.
- The log and the service dump say why the wake word is not being listened for (call, after a
  hang-up, resting, muted and so on), calls refused while the set phone is away, near misses with
  their score, and calls that ended before Muse answered, with the reason. Debug builds can dump
  the last 8 s the detector heard (`ACTION_MIC_TAP`) and score a WAV with the detector
  (`ACTION_WAKE_TEST`).
- The muse.ai panel is now a browser in the app's own WebView: "YouTubeを開いて" or "ブラウザを開いて"
  opens any http(s) site or a search (muse.ai when none is named), and tapping the address bar types
  another address or words to search on Google. A line shows loading, and a video's full screen
  button works. App links and files still do not open. The commands are now `display.open_browser`
  and `display.close_browser` (were `display.open_muse` and `display.close_muse`).
  Muse can use it too: `browser.read` gives the page's text and numbered links, buttons and fields;
  `browser.click`, `browser.type`, `browser.scroll` and `browser.back` act on them, shown on the screen.
  While Muse works it, a blue frame covers the page and takes no touches; the bar's take-over button
  (or back) gives it to the person, and Muse's actions are refused until they press Let Muse do it.
  Muse idle for 45 s gives it back. It never types into a password field. Debug builds can try them from ADB (`ACTION_BROWSER`).
  Its bar has the settings screen's look (colour, round outlined back and close buttons), and it
  fades out on close before the page goes.
- During a call the phone's music really goes down (to about a third) and comes back after. Android's
  ducking had no effect on Bluetooth music (AAudio), so the music stream itself goes down; Muse's voice
  and the chimes play on the voice call stream, kept as loud as the volume setting (SDK v0.6.0,
  `AndroidPcm24kTrack(usage = ...)`). The volume keys and Muse change the level it comes back to.
  Music that starts during the call goes down too, and if the app restarts during a call, the music
  comes back to its level when it starts again.
- Quick actions read varied wording: the device finds what to do and what to do it on in any order
  ("音楽ちょっと止めて", "Stop the music"), and refuses questions. "音量ちょっと下げて" and "画面を明るくして"
  step the volume and brightness; "プレイリストを開いて" opens the music card's list (new
  `media.show_queue`). When the device cannot read a short request, the card waits 3.5 s, and if
  Muse runs one music, volume, brightness or widget command for it, the call closes too.
- `device/volume-panel-overlay/` turns off Android's volume panel, so a volume change from the phone
  shows only Echo Muse's display.
- While music plays, the now-playing card shows for 15 s when it starts or the track changes, then
  the scene returns to the centre and the notice line names the track; tapping it brings the card back.
- The quick action list shows there is more to scroll: the bottom melts into the card, a chevron
  beside the close button nudges, and the top fades once scrolled.
- Widgets carry what the owner calls them (`widget.save`'s `words`, or `widget.words` later), so
  "Hey Muse, 天気予報を表示して" shows one without registering. The settings list every phrase by
  music, widgets and those registered with Muse; each built-in phrase can be switched off. Muse
  registers a quick action by itself when asked for the same simple thing a second time.
- Quick actions: "Hey Muse" and then only a set phrase runs on the device and closes the call.
  Besides the music controls, "天気予報を表示して" shows a saved widget by its topic for a minute and
  "ウィジェット閉じて" closes it. Muse registers more phrases with `quick.add` (up to five steps of
  music, volume, brightness and widget commands); `quick.list` and `quick.remove` manage them. The
  settings have a switch and a list to remove phrases.
- While the phone is connected, the now-playing card stays in the left stack even when nothing plays,
  to play from the screen. When Muse plays or changes the music the card comes forward over a look
  the owner chose earlier; when Muse pauses it the card goes and the scene returns to the centre.
- `media.restart` plays the current track from the start. `media.previous` now always goes to the
  track before: when the phone only went back to the start of the current track, it sends
  "previous" once more. After a track change Muse says 了解 and then the artist and title.
- "Hey Muse, next song" (or previous song, play, pause) while the phone's music is connected:
  the device runs the control and closes the call without opening the conversation card. Muse's
  own copy of the command is answered without acting, so the track does not move twice.
  After the wake word only a short tick plays, so the words can follow in one breath; the
  connect sound plays when the conversation card opens.
- The phone's music plays on, quieter, during a call. When Muse plays or changes the music, the
  now-playing card comes to the front, in a call too. A track change waits up to 2 seconds for the
  phone to report the new track and returns its title and artist; Muse answers in one line after
  acting, naming both.
- An optional `music` loop Muse can make (listening or a DJ set, always saved as `music`): it plays on standby, looping, while the phone's music
  plays through the Echo Show. Muse's scene guide and brief describe it.
- "Connect automatically" in the settings: while the device set for the phone switch is away, the
  Echo Show asks it to connect every 30 seconds. Off by default; it works only when Echo Muse is
  installed as a system app, as Android allows that request only there.
- A setup in four screens in the settings' style: the SDK token, connecting the Muse app, the
  passcode, and a done screen with how to talk and the owner's Muse in a round frame. A bar shows
  the progress. When an update adds a setup
  screen, devices set up earlier see only that screen once after the update.
- Until Muse has made a room, standby shows Muse in a circle in the middle, and the notice line asks
  the owner to say "make the Echo's room". Muse's guide treats that request as the room videos.
- Kiosk mode for the Echo Show 5 1st generation (`checkers`) on LineageOS 18.1, with an overlay
  that removes the system bars and a key layout for the top button.
- Muse's room: the standby screen plays scenes Muse makes, day and night, with panoramas and
  short clips for each call state. Generated video is used as is, never composited.
- Widgets Muse makes and shows on standby and during calls, and daily notices that Muse rebuilds
  at a set time.
- Opening muse.ai full screen when the owner asks to see a space.
- A call screen with captions on a frosted card, an edge glow that follows the voice, and a
  hang-up button.
- End words: saying only a goodbye ends the call.
- The top button rests the screen; a long press mutes the mic. The screen also rests after idle time.
- Talk only while the device you set (a phone or tablet) is connected over Bluetooth, turned on and
  off with a switch in Settings. Trying to talk while it is away flashes the screen edge red once.
- Bluetooth music: music from a phone shows on a now-playing card with play/pause and skip buttons,
  and Muse can read the track and play queue (`media.queue`, `media.play_item`) and control playback.
  A button on the card swaps the track details for the playlist, showing only the rows that fit.
- `scripts/set-sdk-token.sh` for macOS and Linux; both token scripts ask for the token with the input hidden.
- Widget network access per widget: a widget page reaches nothing outside unless Muse lists the host
  in `widget.save` (`hosts`) and the owner allows it on the screen. Answers can be changed in Settings.
- An overlay that turns on AVRCP cover art in the Bluetooth stack (`device/bt-coverart-overlay/`).
- Settings grouped on one screen, opened from the Muse mark.
- GitHub Actions CI, a lockfile for the actions, and Dependabot.
- The screen layout and the sizes Muse is told to make (scenes, clips, widgets) come from the
  device's screen size. On the Echo Show 5 (960x480) everything stays as before.

### Changed

- Widgets, the now-playing card and the talk card sit on frosted glass (a blur of the room), as the
  call's card does. Muse is told to keep widget pages transparent or lightly tinted so the glass
  shows; pages it made earlier keep their own background.
- The talk card and the call's card share one window: a tap on the talk card keeps the window
  where it is and only its contents change, instead of the card leaving and the call's card sliding
  in again.
- Muse's room brief no longer asks for quality first: making videos that way used up most of
  Muse's generation allowance, leaving little for remakes.
- A network error lights the screen's edge red instead of amber, so it is not mistaken for the
  hang-up countdown, which stays amber. The red edge shows for 8 seconds when the error appears,
  then goes off; the message stays.
- Before generating any room video, Muse talks with the owner about what to make, sums up the plan,
  asks "Something like this?", and starts only after the owner agrees; remakes too.
- The room brief puts three things ahead of everything else, and a clip that misses any is remade:
  the same character size, the whole background matching the reference framing, and the same
  character design.
- Muse makes loops that join without a fade: the reference frame starts and ends each loop (or it is
  cut where the motion comes back), and the join is checked, instead of a 0.4 s crossfade that showed
  two of Muse at once. Loops made before keep their fade until Muse makes them again.
- The now-playing card: one line each for the title, artist and phone; words too long for it rest,
  glide to the end and fade back to the start. The elapsed time and the track's length sit at the
  ends of a longer, thicker bar, with the same gap above it as below it; the art fills the room
  above. The playlist button moved to the
  control row, fades between the track and what plays next, and shows only the tracks after the
  current one; a step to the next track slides the list up. It hides when the playing track is not
  in the phone's queue (an iPhone can send another playlist than the one playing).
- The SDK token and the device's tokens are kept encrypted on disk with a key in Android Keystore
  (muse-gadget-android v0.5.0, `AndroidKeystoreSealer`). Plain files from earlier versions are
  encrypted on the next start.
- The Muse Gadget SDK comes from [ttsuru/muse-gadget-android](https://github.com/ttsuru/muse-gadget-android)
  on JitPack (now v0.5.1), and the control link runs on its `GadgetService`.
- With SDK v0.5.1, Muse's voice no longer builds up delay or goes silent when the phone's codec
  answers late, and a Keystore that fails for a moment no longer makes the device look unpaired.
- Reconnects as soon as Wi-Fi returns, and never wakes a sleeping Muse VM from the link loop.
- Crash reports are off by default; the previous owner's data is wiped when the pairing ends.
- README in English for this fork; other documents in Japanese under `docs/ja/`.
- Third-party notices moved to `docs/third-party-notices.md` and list only what this repository contains.

### Removed

- The standby motion from the original app, replaced by Muse's room.

### Fixed

- After the talk card, the home screen's clock came back invisible until the next move; it fades
  back in now.
- A call could end mid-reply with "Incomplete AudioTrack write" when the voice track was full; the
  SDK now waits briefly and keeps the call going (v0.6.4).
- "Hey Muse" missed often on the Echo Show 5, whose microphone runs only at 16 kHz: Android resampled
  it to 24 kHz by linear interpolation, which cost the detector enough to miss a Japanese "Hey Muse".
  The microphone now opens at its own rate and the SDK resamples it (v0.6.2).
- A call that waited on a slow name lookup kept the wake word and taps off for minutes after it was
  hung up. A call still closing after 8 s no longer holds the next one back.
- The wake word sensitivity is kept across restarts; it went back to the default before.
- `scripts/install-webview.sh` refused Google's genuine WebView on macOS: the certificate the device
  trusts is stored without base64 padding, and macOS `base64` dropped its last bytes.
  Its adb calls no longer read the script's input, so an answer piped to "Continue?" reaches it.
- Quick actions also match when the words arrive in katakana (プレイミュージック), with the wake word
  in front (ミューズ、次の曲), or spelled ウイジェット. Debug builds log how the first words were matched.
- "音楽を止めて" and other music phrases with the particle を started a conversation instead of the
  quick action.
- Quick music controls closed the call but did nothing: the device's own command was taken for
  Muse's copy of it and skipped.
- Closing the settings with the close button left the room's video paused until something else
  redrew the screen; it now plays again at once.
