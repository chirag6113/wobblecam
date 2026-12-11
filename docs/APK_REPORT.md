# APK report: AR Filter: FYP Funny Filter

`com.filter.ar.effect.camera3d.fyp.meme`, version 1.2.9 (34), Android 9+, targets Android 16.
Base APK SHA-256 `17587BC0…0B0A2481`. 75.9 MB base + 19.5 MB native libraries.

**How it was read.** The installed APK was disassembled (dexdump) and its manifest, layouts, text and config files were read. Nothing was modified, its PairIP tamper protection was left alone, and its server was not contacted. "Seen" means it is in the APK. "Likely" is my reading of it. Part of the code has scrambled names, so "not found" does not prove something is absent.

## 1. Screens (seen)

Splash → language → 3 onboarding pages → welcome → **Home** → filter list → record → preview → save success.
Home also opens Trending, Collection and Settings. Returning users see a "welcome back" page.

## 2. Two recording modes (seen)

| | AR mode | Simple AR mode |
|---|---|---|
| Used when | ARCore works | it doesn't (`USE_FEATURE_SIMPLE_AR`; likely also the fallback when an AR session fails) |
| Camera | ARCore | CameraX |
| 3D drawing | SceneView + Google Filament | Filament |
| Placement | horizontal surfaces only, depth when supported, instant placement off | over the camera picture |
| User hints | scan floor, move slower, more light, look around, tracking lost | none |

Shared controls: joystick, size slider, move buttons, music, mic, change filter, reset position.
Characters have three movement states: idle, walking, running.
The code also has a countdown state with 3/5/10 second icons, and a "take photo" state. Neither has a button in the recording layouts, so they are probably unused.
Recording: H.264 video and AAC audio. Profiles exist for 480p to 2160p, with device tiers (low/mid/high). It stops for low memory, heat, full storage or a stalled camera.

## 3. How filters are delivered (seen in the data models)

The catalogue comes from a server. A filter has: id, name, thumbnail, category, priority, new/hot flags, pro flag, minimum app version, and a link to a package.

The package is downloaded, unpacked and described by a JSON file:

    pathGLB, scale, indexAnimationIdle, indexAnimationWalk, indexAnimationRun,
    listAction: [ { animationIndex, thumbPath, audioPath } ]

So one character is one standard **GLB model with animations**, plus a picture and a **sound for each move**. New characters need no app update. Music and trending videos use the same server.
The catalogue address was not found in readable form.

## 4. Face effects

The store page advertises face effects and ML Kit Face Mesh is inside the APK, but **no code calling it was found**. In this version it is probably left over.

## 5. Ads and money (seen)

- AdMob is the main network, mediated with AppLovin, Meta, Mintegral, Pangle, Unity, ironSource, Vungle and Fyber.
- Built-in ad setup: 47 interstitial entries split by price level and country, 2 splash, 1 app-resume, 12 native, 8 collapsible native. Remote settings can replace them.
- A second full-screen native ad can follow an interstitial. That is the double ad seen on the phone.
- Purchases that remove ads: weekly, weekly on sale, monthly, lifetime. The sale screen has a countdown.
- Seasonal looks: Halloween 15 Oct–2 Nov, Christmas 1–27 Dec, New Year 28 Dec–9 Jan.

## 6. Notifications (seen)

Built-in default is **off**; remote settings can turn it on: up to 3 a day, 8:00–22:00, two filters each, at least 10 minutes after leaving the app. 16 message texts in 4 styles.

## 7. Tracking and privacy (seen)

Firebase Analytics, Crashlytics, Performance, Remote Config and Messaging, plus AppsFlyer. Feedback goes to a `volio.vn` address with device details. The feedback library also calls `api.myip.com`, likely to get the country.

## 8. Ours compared with theirs

| Feature | WobbleCam |
|---|---|
| Simple AR, joystick, size, moves, idle/walk/run | done |
| Sound for each move, recorded into the video | done |
| Countdown 3/5/10 s, photo mode | done |
| Music, mic, flip, flash, change filter, reset | done |
| Review, save, share, Collection, Trending, intro | done |
| Face effects | done (6) |
| GLB character packages with sounds, and adding your own | done, see `CHARACTERS.md` |
| Server catalogue | needs a server (Supabase would fit) |
| Surface AR | needs an ARCore phone to test |
| More languages, rating, feedback, notifications, seasonal looks | not started |
| Ads and purchases | need your AdMob and Play Console accounts |

## Recommended order

1. Server catalogue, so new characters arrive without an update.
2. Languages, rating and feedback.
3. Ads (no back-to-back full-screen ads) and a remove-ads purchase.
4. Surface AR.

Use original or licensed characters only. Their catalogue includes Shrek, Pennywise and a Tesla.
