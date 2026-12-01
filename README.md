# Zevro Patches

A collection of patches for the Duolingo Android app, focused on lesson progress, leagues, and video calls.

**Currently targets Duolingo 6.98.4 (2463).**

## Lesson progress

- **Linear lesson progress:** Makes the lesson progress bar fill proportionally to completed steps, removing Duolingo's experimental nonlinear progress curve.
- **Constant speed lesson progress:** Animates progress at a constant speed, with duration based on the distance travelled. Includes options for the full-bar duration and an optional cap on long updates.
- **Disable Rive lesson progress bar:** Uses the standard Android progress bar instead of Duolingo's experimental Rive bar.

The three progress patches can be enabled together for a linear, constant-speed lesson progress bar. Other progress bars, such as quest progress, are unaffected.

## Leagues

- **Remove leagues:** Disables leaderboards, removing Leagues and the Diamond Tournament from the app. Attempts to open the Leagues tab are redirected to Learn.
- **Block leagues notifications:** Blocks push notifications related to leagues, leaderboards, tournaments, and friend nudges.

## Video calls

- **Remove video calls:** Removes the video call tab and related promotions in session-end screens, app-open screens, the Practice Hub, and selected Plus screens.
- **Remove video call path nodes:** Removes video call levels from the learning path. This patch is experimental and disabled by default.
- **Hide video call quests:** Hides the two daily quests that require completing a video call.

## Compatibility

These patches currently target **Duolingo 6.98.4 (2463)** on Android. They are not intended for other app versions.
