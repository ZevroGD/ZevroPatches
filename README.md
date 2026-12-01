# Zevro Patches

A collection of community-made patches for Android apps, built for [Morphe](https://github.com/MorpheApp).

Patches are organized by target app. Each app has its own compatibility requirements, while all patches are distributed together in one Morphe bundle.

## Supported apps

### Duolingo

**Package:** `com.duolingo`  
**Currently supported version:** `6.98.4 (2463)`

#### Lesson progress

| Patch | Description |
|---|---|
| Linear lesson progress | Removes Duolingo's experimental nonlinear progress curve, making the lesson bar fill in proportion to completed steps. |
| Constant speed lesson progress | Animates the lesson bar at a constant speed, with duration proportional to the distance travelled. Options: full-bar duration (default 5000 ms) and an optional cap on long updates (off by default). |
| Disable Rive lesson progress bar | Uses the standard Android progress bar instead of Duolingo's experimental Rive animation. |

Enable all three for linear, constant-speed lesson progress. Other progress bars, including quest progress, are unaffected.

#### Leagues

| Patch | Description |
|---|---|
| Remove leagues | Disables leaderboards, removing Leagues and the Diamond Tournament. Attempts to open the Leagues tab are redirected to Learn. |
| Block leagues notifications | Blocks push notifications related to leagues, leaderboards, tournaments, and friend nudges. |

#### Video calls

| Patch | Description |
|---|---|
| Remove video calls | Removes the video call tab and related promotions in session-end screens, app-open screens, the Practice Hub, and selected Plus screens. |
| Remove video call path nodes | Removes video call levels from the learning path. **Experimental; disabled by default.** |
| Hide video call quests | Hides the two daily quests that require completing a video call. |

## Repository structure

All app patches are built into the same Morphe bundle. Source code is separated by target app:

```text
patches/src/main/kotlin/app/template/patches/
├── duolingo/
│   ├── DuolingoCommon.kt
│   ├── DuolingoProgressBarPatches.kt
│   ├── DuolingoLeaguesPatches.kt
│   ├── DuolingoVideoCallPatches.kt
│   ├── DuolingoQuestPatches.kt
│   └── Fingerprints.kt
└── <another-app>/
    └── ...
```

The patch catalog in `patches-list.json` contains the user-facing descriptions, target package names, supported app versions, defaults, and options for every patch.

## Adding support for another app

1. Create a new package directory under `patches/src/main/kotlin/app/template/patches/`, named after the target app.
2. Add that app's patch source files and fingerprints in the new directory. Keep the Kotlin package declaration consistent with the directory.
3. Add each new patch to `patches-list.json`, including its target Android package name and supported app version(s).
4. Update the bundle verification step in `.github/workflows/build.yml` to check for the new patch classes and patch symbols.
5. Build and test the combined bundle, then update the README's supported-app section.

Do not put another app's patches in the Duolingo directory. Separate packages keep fingerprints and patch implementations from different apps from becoming tangled.

## Compatibility

Compatibility is listed separately for each app above and in the Morphe patch catalog. A patch targeting one app or version should not be assumed to work with another.
