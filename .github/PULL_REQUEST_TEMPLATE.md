<!--
Please write in English, and keep this template. A pull request without an agreed issue, or with boxes left open and no reason given, may be closed.
Not finished testing? Open it as a draft.
-->

## Issue

Closes #

## What changes

<!-- In your own words: what people see or can do now, and why this way. A few sentences. -->

## How I tested it

| Device | Android / LineageOS version | What I did, and what happened |
| --- | --- | --- |
| Echo Show 5, 1st generation | | |
| Another Android device | | |

<!-- For a change on the screen: a picture before and after, with made-up names and numbers. -->

## Use of AI

<!-- Which tool, and for what: code, tests, documents, this text. Write "None" if you did not use any. -->

## Checklist

**Agreed first**

- [ ] The issue above exists, and a maintainer agreed there to this change.
- [ ] This pull request does that one thing and nothing else.
- [ ] **UI or UX** (how it looks, what it says, how it is used, a setting, a default): a maintainer approved the design itself in the issue, with a picture or a description of each step, before I wrote the code. Or: this changes neither.

**Tested on real devices**

- [ ] I installed this build on a real device and used the change myself. Unit tests and an emulator alone are not enough.
- [ ] I tested it on an Echo Show 5, the main target.
- [ ] I tested it on another Android device too.
- [ ] I tried what is next to it as well: "Hey Muse", a conversation, and the standby screen still work.

**Read by a person**

- [ ] A person (me) has read every line of this change, also what an AI wrote.
- [ ] I can explain what it does and why, without asking an AI, and I will answer the review myself.
- [ ] No agent opened this pull request on its own.

**Ready to merge**

- [ ] `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` passes, and new behavior has tests.
- [ ] I followed [AGENTS.md](https://github.com/muserooms/android/blob/main/AGENTS.md): documents and texts on the screen are updated in every language.
- [ ] There are no tokens, names, phone numbers, serial numbers or addresses in the code, pictures and logs.

<!-- If a box does not apply, or you do not have the device, leave it open and say why here. -->
