# What's new

[日本語](ja/whats-new.md) · [简体中文](zh-CN/whats-new.md) · [繁體中文](zh-TW/whats-new.md)

What changed in MuseRooms, for the people who use it. The same list is under "What's new" in "System" in the settings, and you can ask Muse "What's new?" or "What came with 0.3.0?". Developers find every change in [CHANGELOG.md](../CHANGELOG.md).

## 0.5.8 - 2027-01-01

- The volume is yours now: the app no longer turns Muse's voice up or the music down for a conversation — everything plays at the volume you set.
- App updates now come from this fork's own releases, so when a newer version is out, the app can find it and install it as usual.

## 0.5.0-y700.7 - 2026-12-31

- Push to talk now looks like a chat: your words in a bubble on the right, Muse's answer in a bubble on the left, one exchange after another — and the bubbles hold only the words, nothing else.

## 0.5.0-y700.6 - 2026-12-31

- The room now fills the whole screen, edge to edge.
- Push to talk shows the conversation: what you said, with Muse's answer under it, one exchange after another in the card.
- Widgets on the standby screen are drawn sharp, at the screen's own resolution.

## 0.5.0-y700.5 - 2026-12-31

- Push to talk now happens in the card on the right: slide over or tap to bring it up, hold the button in the card to talk, and Muse's reply shows and plays right there. The big box in the middle of the screen is gone.

## 0.5.0-y700.4 - 2026-12-31

- Settings now let you choose how to talk to Muse: a live call as before, or push to talk — hold the button, speak, and let go to send what you said as a voice note.

## 0.5.0-y700.3 - 2026-12-31

- On the standby screen, the card stays right under the clock instead of sinking to the bottom of this taller screen.
- During a call, the sound bars and dots keep the size they have on the Echo Show 5.
- The two small report lines in the settings are gone, as the last version said they would be.

## 0.5.0-y700.2 - 2026-12-31

- The small line that shows the screen's size and density moved from the setup screen to the bottom of the settings.
- The settings also keep a short line about the last call: how far it got and why it ended. It is there so a photo can report it, and it goes away in the final version.

## 0.5.0-y700.1 - 2026-12-31

- Web pages fit the Y700's screen. They were shown too big and ran off the edges.
- The setup screen's buttons sit right under the words they belong to.
- A small line at the bottom of the setup screen shows the screen's size and density. It is there so a photo can report them, and it goes away in the final version.

## 0.5.0 - 2026-12-30

- Muse's voice is louder and music a little quieter, so they are closer at the same volume.
- The other side of a phone call is louder, and the volume keys change it in smaller steps.
- Your own wake word works during a phone call too.
- The screens are also in Chinese, Simplified and Traditional. "Hey Muse, next song", and your answers to the questions on the screen, work in Chinese too.
- When several people match a name you ask to call, Muse asks you which one instead of showing a list. The person then shows on the call card, where you say yes. <!-- phone.call -->

## 0.4.1 - 2026-12-29

- Fixed: checking for an update could fail, for example when you pressed "Check" many times.
- When an update does not work, the screen tells you.
- In a conversation, your phone's music goes down further when the volume is low, so Muse is easier to hear.

## 0.4.0 - 2026-12-29

- You can start a conversation with a word you like, such as "Hey Jolly", instead of "Hey Muse". It is learned from recordings of your voice and reacts to your voice. Ask Muse to change the wake word. The training needs a computer that Muse can use, or enough room on Muse's VM. <!-- wakeword.record, wakeword.add, wakeword.status -->
- "Wake word" in the settings switches between "Hey Muse" and your own word.
- You can go on speaking right after "Hey Muse", without waiting for the sound: "Hey Muse, what's the weather today?"
- The choices in the settings are joined in one control, so it is easier to see which one is on.

## 0.3.5 - 2026-12-29

- The last conversation, on the card beside Muse, can be scrolled back. A tap on it still starts a conversation.
- The Echo Show 5, 1st generation, can take the iPhone's calls after a setup of its own. The steps are in muserooms/echo on GitHub. The lines on calls below are for a device set up this way.
- You can take the iPhone's calls on the Echo Show: answer or decline, mute, end the call, or move it to the iPhone.
- In a call you can say "Hey Muse". The call is on hold while you talk to Muse, and the other person cannot operate Muse. "Hey Muse, hang up" ends the call. <!-- phone.hang_up -->
- You can ask Muse to call someone. The screen asks before every call. Emergency numbers cannot be called. <!-- phone.call -->
- You can ask Muse, by voice or in the chat, to end a call or decline one that rings. <!-- phone.hang_up -->
- You can ask Muse about the iPhone's contacts. They are sent to Muse only if you allow it. <!-- phone.contacts -->
- Calls on the Echo Show can be recorded, and Muse can summarise them. Press "Record" on the call card, or turn on automatic recording in the settings, and after the call say "Summarise the call I just had". <!-- phone.recording, phone.delete_recording, phone.auto_record -->
- The call card shows the photo of the person, from the iPhone's contacts.

## 0.3.4 - 2026-12-29

- The settings have "What's new", to look up what changed at any time. <!-- muserooms.history -->
- The names and messages in the settings are clearer.
- Music fades out quickly when you stop it, instead of cutting off. <!-- media.pause -->
- Music that was playing goes on by itself after a phone call.
- After a phone call, the music's title and buttons work again, and music that has stopped no longer shows as playing.
- Notifications show the icons of apps that are only in your country's App Store.
- The history of your iPhone's notifications and calls is now encrypted on the device.
- In the text of a conversation, what you said no longer slips above Muse's earlier reply.
- While you talk to Muse, what it writes in the same chat shows in the conversation, without a second notification.
- "Hey Muse, show the music player" shows the player on the left of the home screen. <!-- widget.show -->
- You can ask Muse to show the music player while you talk, and use its buttons there. <!-- widget.show -->
- Music played at another speed, such as 2x, shows the pause button and the right position.
- When the phone rings while the screen is dimmed, the screen lights up and shows who is calling.
- You can ask Muse about your calls. They are sent to Muse only if you allow it. <!-- phone.calls -->
- On a phone or tablet, Muse's voice comes from the loudspeaker.

## 0.3.3 - 2026-12-28

- After reading back through a conversation, the "Latest" button goes away as soon as you return to the bottom.

## 0.3.2 - 2026-12-28

- Reading back through a conversation stops at its first line, not in the empty space above it.
- The "Latest" button has a clearer color and place.

## 0.3.1 - 2026-12-28

- More ways of saying yes to a call from Muse are understood.

## 0.3.0 - 2026-12-28

- Your iPhone's incoming calls and notifications show on the screen. <!-- phone.notifications -->
- Muse can call you. Say yes and the conversation starts. <!-- muserooms.call -->
- "Hey Muse" is answered with a sound right away.
- The settings are arranged in groups.
- Muse needs fewer tries to make its room, so it is ready sooner. <!-- scene.brief -->

## 0.2.2 - 2026-12-28

- A widget no longer goes blank after you move it. <!-- widget.show -->
- The room keeps its music and conversation scenes after you change it.

## 0.2.1 - 2026-12-28

- The clock is easy to read in bright and dark rooms.

## 0.2.0 - 2026-12-28

- The app is now called MuseRooms, with a new icon.
- The app updates itself. You can choose the time in the settings. <!-- muserooms.update -->
- Until Muse has made its room, it waits for you in a white one. <!-- display.set_scene -->

## 0.1.2 - 2026-12-28

- You can have up to 100 quick actions. <!-- quick.add -->

## 0.1.1 - 2026-12-28

- Long answers from Muse are no longer cut off.
- A conversation can last up to 30 minutes.

## 0.1.0 - 2026-12-27

- The first version: Muse's room, widgets, conversations with "Hey Muse", and music from your phone. <!-- display.set_scene, widget.save, notice.schedule, media.play, display.open_browser -->
