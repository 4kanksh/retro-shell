# Retro Shell

A retro-themed, distraction-free home screen for Android that makes a smartphone feel like a simple phone.

Your apps are just names: up to seven favourites on the home screen, and a searchable list of the rest when you swipe up.
There are no icons, badges, feeds or ads. The app has no internet permission, so nothing it knows can leave your phone.

## Two versions

| | Retro Shell | Retro Shell Plus |
|---|---|---|
| All themes, app list, screen time, pause before opening an app | Yes | Yes |
| Block YouTube Shorts and Instagram Reels | No | Yes |
| Double-tap the home screen to lock the phone | No | Yes |
| "Ask for how long": a pause when your chosen time in an app is up | No | Yes |
| Needs Android's accessibility permission | **Never** | For the three features above |

**Retro Shell is the one to start with.** Choose Plus only if you want the extra features and accept what the accessibility
permission means. Both are on the [releases page](../../releases), and need Android 10 or newer. They count as the same app, so
installing one replaces the other and keeps your settings.

### What the accessibility permission means

It is one of the most powerful permissions on Android. An app that has it can see what is on your screen and act for you, such as
pressing Back. Retro Shell Plus uses it only to:

- notice Shorts and Reels, and leave them. It looks at the screen of YouTube and Instagram, only while you block their short videos
- turn the screen off when you double-tap
- show the pause when your time in an app is up, for which it checks which app is open

Nothing is stored or sent. It still has consequences:

- **Banking and payment apps, including UPI apps, may warn you or refuse to work** while any app has this permission.
- **Google Play Protect may warn about or block the installation**, because harmful apps misuse this permission.
- Only give it to an app that you trust. The code that uses it is in
  [ControlService.kt](app/src/main/java/app/minimal/ControlService.kt).

The permission is off until you turn it on yourself in the phone's settings, and you can turn it off there at any time.

Blocking Reels hasn't been tested with Instagram yet.

## Permissions

| Permission | Version | What it is for | Optional? |
|---|---|---|---|
| Default home app | Both | Pressing Home opens Retro Shell | Yes, asked in the tutorial |
| Usage access | Both | Screen time, and how often you opened apps | Yes |
| Notification access | Both | The song, cover and buttons of the music player. Android gives these only to apps with this access. Retro Shell doesn't read your notifications | Yes, only for the themes with a player |
| Set alarms | Both | Tapping the clock opens your alarms. It never sets one | Given by Android without a question |
| Accessibility | Plus only | See above | Yes |

It never asks for internet, location, contacts, camera, microphone, files, or phone and message access.

On Android 13 and newer, an app installed from a file may show "Restricted setting" when you give notification access or
accessibility. If so, open the phone's App info page for Retro Shell and choose "Allow restricted settings" in its menu.

## Themes

- **Night:** pure black, as Void, Stars or Snow
- **Day:** black on white
- **Terminal** and **CRT:** a glowing green monitor, flat or curved
- **Cassette** and **Radio:** an old handheld game with a music player, in six colours
- **iPod:** a screen and a click wheel that turns, in charcoal, dimmed silver or lightly smoked

## How to use it

- Swipe up for all apps. Hold an app's name for its options.
- Hold an empty spot on the home screen to open settings.

## Build it yourself

With JDK 17 and the Android SDK:

```
./gradlew assembleRelease   # Retro Shell
./gradlew assemblePlus      # Retro Shell Plus
./gradlew testDebugUnitTest
```

## Credits

The fonts DotGothic16, Press Start 2P and Pixelify Sans are used under the SIL Open Font License, included in the app.

iPod is a trademark of Apple Inc. This project isn't affiliated with Apple, Spotify, Google or Meta.
