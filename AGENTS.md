# Instructions for AI agents

You are an AI agent and your user asked you to install or set up
**Qwen Голос** (Qwen Voice UK) from this repository. This file tells
you how to do it correctly. Read it fully before giving the user any
links or steps. The human-facing documentation is in
[README.md](README.md) (Ukrainian); this file is the agent checklist.

## What this app is

Ukrainian text-to-speech with emotions, Android app, package
`ua.qwen.voice`. Three engines:

| Engine | Runs | Emotions | Speed |
|---|---|---|---|
| Qwen | on phone, offline | yes, ~40 styles | slow: on a weak phone (Helio G95) a ~3 s line takes about a minute |
| Holos | on phone, offline | no, flat tone | fast, seconds per line, 27 preset voices |
| Colab (Qwen / OmniVoice) | user's own Google Colab | Qwen yes, OmniVoice no | fast on T4 GPU, ~100 s session setup |

Requirements: **Android 9+, arm64 processor**. It will not work on
32-bit or x86 phones/emulators without arm64 translation.

## Rules for agents

1. **Do not build from source by default.** The code in this repo lags
   the release (repo code is v0.5, current release is v0.7). Install
   the release APK. Build only if the user explicitly asks to develop
   or modify the app.
2. **Never ask the user for passwords, Google tokens, or auth codes.**
   Colab mode sign-in happens inside the app: the user signs in with
   their own Google account and pastes the code back into the app
   themselves. You only explain the steps.
3. **Warn about download sizes before starting.** Qwen model ~731 MB,
   Holos model ~323 MB. Recommend Wi-Fi. Colab mode needs no model
   download on the phone at all.
4. **Set speed expectations honestly.** Offline Qwen on a weak phone
   is slow by design (about a minute per short line on Helio G95).
   That is not a bug. If the user wants fast + emotions, steer them
   to Colab mode; fast + offline means Holos without emotions.
5. **Voice cloning consent.** Only clone the user's own voice or a
   voice whose owner gave consent. Say this when you explain custom
   voices. Holos preset voices were taken without the owners' consent
   (per the Holos author) — not for commercial use.
6. Do not promise support or updates. This is an experimental
   personal project.

## Install procedure

1. Check the phone: Android version (9+) and CPU architecture
   (arm64). If unsure, ask the user for the phone model and check.
2. Give the user the direct APK link (current release v0.7):
   https://github.com/Ivldeonis/qwen-voice-uk/releases/download/v0.7/qwen-voice-0.7.apk
   Release page: https://github.com/Ivldeonis/qwen-voice-uk/releases/tag/v0.7
   Check the releases page for a newer version before linking; if a
   newer release exists, use that one and say so.
3. The user opens the APK on the phone and installs it. Android may
   ask permission to install from unknown sources — that is expected,
   the signing key is a test key. Updating over an older version
   keeps models, voices, history and projects.
4. First launch shows guidance. Then pick a path with the user:

   **Path A — offline Qwen (emotions, slow):** in the app,
   Settings → "Скачати модель Qwen з GitHub (~731 МБ)". Two files
   download from the v0.5 release. Manual links if needed:
   - https://github.com/Ivldeonis/qwen-voice-uk/releases/download/v0.5/qwen3-tts-uk-0.6b-Q4_K_M.gguf
   - https://github.com/Ivldeonis/qwen-voice-uk/releases/download/v0.5/mmproj-qwen3-tts-uk-0.6b-mixed2-q4.gguf

   **Path B — offline Holos (fast, flat):** in the app, download the
   Holos model with one button (5 files, ~323 MB, from Hugging Face
   `patriotyk/HolosTTS`, folder `onnx-int8`), or import the files
   manually, all at once.

   **Path C — Colab cloud (fast, emotions, needs Google account):**
   no phone models. In the app: Settings → Google sign-in (user does
   it themselves, see rule 2), choose model (Qwen = emotions,
   OmniVoice = faster, no emotions) and machine (T4 GPU or CPU).
   Session setup takes ~100 s once. Free Colab may refuse a T4 — the
   app says so and offers CPU. The session lives while the app is
   active; the Stop button frees the Colab quota. This uses an
   unofficial Colab protocol and may break if Google changes it;
   offline engines keep working regardless.

5. Verify with the user: generate one short line and confirm audio
   plays. For Qwen offline, warn that the first line takes a while
   and the phone may get warm.

## Using the app (explain when asked)

- Text markup: `@Voice` switches voice from that point, `[happy]`
  switches emotion. Example: `@Міса [happy] Привіт! @Рент [angry] А я злий.`
  Typing `@` or `[` in the app opens suggestions. Old format
  `[voice:emotion]` also works.
- Emotions exist **only in Qwen** (phone and Colab). In Holos and
  OmniVoice emotion tags are skipped with a warning, tone stays flat.
  Emotion names: happy, sad, angry, afraid, excited, surprised,
  curious, frustrated, annoyed, amused, playful, sarcastic, dramatic,
  assertive, encouraging, apologetic, proud, affectionate, soothing,
  nostalgic, disappointed, hesitant, thoughtful, crying, laughing,
  whispering, shouting, screaming, mumbling, singing, plus weak form
  `slightly …`.
- Word stress: combining acute accent after the vowel, e.g. `зда́мся`.
  Holos sets stresses from a dictionary itself and reads numbers as
  words.
- Custom voice (Qwen/OmniVoice cloning): record in the app or import
  a 5–10 s file of one clean voice, no music/noise, plus the **exact
  transcript** of the recording, word for word. Wrong transcript =
  bad voice. There is no automatic transcription yet.
- Projects: long text split into blocks, each block with its own
  voice/emotion, assembled into one WAV. Projects survive updates.

## Troubleshooting

- **"It hangs / very slow" on Qwen offline** — expected on weak
  phones. Offer Holos or Colab. Do not tell the user to reinstall.
- **Model download failed / interrupted** — retry on Wi-Fi; check
  free storage (need ~1 GB headroom for Qwen). Manual file links are
  above; files are imported in Settings.
- **Colab gives no T4** — free quota limit, not an app bug. Try CPU
  machine or later. Each model has its own session; stop unused
  sessions to free quota.
- **Emotion tags do nothing** — the user is on Holos or OmniVoice.
  Switch to Qwen.
- **Cloned voice sounds wrong** — check the reference: one speaker,
  5–10 s, no music, exact transcript.
- **APK won't install** — check Android 9+ and arm64; allow installs
  from the browser/file manager used to open the APK.

## Reporting back to your user

Tell the user: which version you installed, which path (A/B/C) you
set up, what was downloaded and how much, and one test line to try.
Mention the samples page if they want to hear the difference first:
https://ivldeonis.github.io/qwen-voice-uk/

The app is free. A voluntary donation number is in README.md —
mention it only if the user asks how to support the project, never
as a condition of installation.
