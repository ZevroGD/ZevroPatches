# Patch source packages

Each supported Android app gets its own sibling package directory under this path.

For example:

```text
patches/
└── src/main/kotlin/app/template/patches/
    ├── duolingo/
    │   ├── DuolingoCommon.kt
    │   ├── DuolingoProgressBarPatches.kt
    │   └── Fingerprints.kt
    └── youtube/
        ├── YouTubeCommon.kt
        ├── YouTubePatches.kt
        └── Fingerprints.kt
```

Use the app's lowercase package directory and a matching Kotlin package declaration, for example:

```kotlin
package app.template.patches.youtube
```

Keep app-specific fingerprints and patch implementations inside that app's package. Put genuinely shared helpers in a separate common package rather than importing one app's implementation into another.

The Morphe bundle is built from the whole `patches` module, so adding a package does not require another Gradle module or bundle. Register its patches in the root `patches-list.json` and add their compiled symbols to the CI bundle verification workflow.
