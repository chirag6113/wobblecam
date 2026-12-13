# WobbleCam

Android camera app: 3D characters in your room, funny face effects, music, and video recording. Kotlin, Jetpack Compose, CameraX, OpenGL ES, ML Kit face detection.

    .\gradlew.bat assembleDevDebug testDevDebugUnitTest

Two flavours: `dev` installs as "WobbleCam Dev" (`com.wobblecam.app.dev`) next to the real app, `prod` is the real app (`com.wobblecam.app`). Day-to-day work and testing use `devDebug`.

## Where things are (`app/src/main/java/com/wobblecam/app`)

- `Filters.kt` – categories and face effects. `CharacterPackage.kt` – GLB characters, shipped or added by the user. See `docs/CHARACTERS.md`.
- `gl/Glb.kt`, `gl/GlbRenderer.kt` – reads, animates and draws GLB models.
- `gl/GlEngine.kt`, `gl/Programs.kt` – draws camera, face warp and character into the preview and the video together.
- `record/` – video encoder, face tracking, music (`Music.kt`, `MemeMusic.kt`) and the sound board (`Memes.kt`), all synthesised on the phone. The tunes in `MemeMusic.kt` are ours, traditional, or by composers who died over a century ago.
- `ui/` – screens: `Welcome.kt` (splash, onboarding), `Browse.kt` (home, filters, trending, settings), `RecordScreen.kt` (camera), `Videos.kt`. `Store.kt` – saved videos, gallery export, sharing.

Characters are placed using the motion sensor and an assumed eye height of 1.25 m. They stay put when the phone turns, but not when the person walks; that needs ARCore.

## Reference app

The APK study, the feature comparison and the recommended next steps are in `docs/APK_REPORT.md`. None of that app's code or assets are used here.
