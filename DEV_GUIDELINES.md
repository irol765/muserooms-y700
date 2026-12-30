# Development guidelines for this fork

This repository is a fork of [muserooms/android](https://github.com/muserooms/android),
kept for one device: a Lenovo Legion Y700 tablet (TB320FC, 2560x1600) used by the owner.
It exists because the app's screens were drawn for the Echo Show 5's 960x480 panel and its
density, and on the Y700 web pages grow past the screen and cannot be used.

## Scope

- This fork changes **geometry and density adaptation only**: how screens, panes and web
  pages are sized and scaled on a large, high-density panel. Nothing else.
- Every change is the smallest one that fixes the screen it names. If a symptom has a small
  landing spot, do not move shared formulas to reach it. In particular the
  `ScreenGeometry` scale/design-canvas formulas stay as upstream has them unless a change
  here is impossible without them, and that is recorded with its reason.
- No behaviour, feature, protocol or SDK changes. The Muse Gadget SDK stays the JitPack
  dependency upstream pins; it is never vendored or edited here.

## Staying mergeable with upstream

- Keep upstream's structure, names and style, so upstream changes can be merged in.
- When upstream restructures an area this fork has touched, align with upstream first,
  then re-apply this fork's adaptation on top. Do not let the fork's shape drift.
- Fork-only changes live on the `y700` branch. `main` mirrors upstream and is never
  committed to directly.

## Credentials

- **No credential ever enters this repository**: no tokens (`mgst_…`, access or refresh
  tokens), passwords, keystores or keys, in code, documents, tests or history.
- The release keystore exists only as the repository secrets
  `RELEASE_KEYSTORE_BASE64` and `MUSE_ROOMS_KEY_PASSWORD`, which `release.yml` reads.
  The key itself is kept outside the repository by the fork's maintainer.
- Check the diff for credentials before every commit (see also `AGENTS.md`).

## Tests

- Every change ships with unit tests for the pure logic it adds or moves
  (`ScreenGeometry` and friends are plain Kotlin on purpose). Geometry changes assert the
  numbers on both the Echo Show 5 (960x480) and the Y700 (2560x1600).
- Before pushing, CI must be green: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
  is what `ci.yml` runs (with lint).

## Temporary code

- Temporary debugging code (for example a readout of the real display metrics) must be
  marked in the code with a `TEMP-<ticket>` comment, land as its own commit so it can be
  reverted in one piece, and be listed in the change notes of the build that carries it.
- Temporary code is always removed before a build is called final. A build that still
  carries it is a candidate, never the final package.
