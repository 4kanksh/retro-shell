# Retro Shell

**Your phone should wait for you, not the other way round.**

People around the world spend an average of
[3 hours and 46 minutes a day](https://backlinko.com/smartphone-usage-statistics) online on their phones. In India, people spend about
[five hours a day](https://www.deccanherald.com/india/indians-spend-11-lakh-crore-hours-on-their-phones-pushing-a-rs-25-lakh-crore-media-industry-3466751)
on mobile screens, nearly 70% of it on social media, games and videos.

Keep that up from age 15 to 75, and it adds up to:

- **more than 9 years of your life** at 3 hours and 46 minutes a day
- **more than 12 years** at five hours a day

Those are full years, counting every hour of the day and night.

It affects how you feel, too. In a [randomised trial](https://link.springer.com/article/10.1186/s12916-025-03944-z), students who
kept their phone use to two hours a day for three weeks slept better, felt less stressed and had fewer symptoms of depression. The
effects were small to medium, and phone use crept back up once the three weeks were over. Lasting change is easier when the phone
itself helps.

## Make every tap a choice

Retro Shell is an Android home screen that takes the pull out of your phone, and puts some fun back in. It looks like the gadgets
you may have grown up with: a green monitor, a cassette player, a pocket radio, an iPod with a wheel that really turns.

### Less to pull you in

- **Names, not icons.** No colourful icons, badges, feeds or ads asking for your attention.
- **Seven favourites, no more.** Your home screen holds only what you need. Everything else is a swipe and a search away.
- **Hide or rename any app.** Out of sight, out of mind.

### A moment to think

- **A pause before the apps you choose.** Wait 5 seconds first. Each time you open the app that day, the wait grows, up to 30 seconds.
- **"Why are you opening it?"** Reply to someone, look something up, bored, or habit. One tap, and you see your reasons later.
- **"Go back" is always there,** for when you change your mind.

The pause appears when you open an app from Retro Shell, not from a notification or the list of recent apps.

A short pause works. In a [six-week study](https://pmc.ncbi.nlm.nih.gov/articles/PMC9974409/) of another app that does this, people
opened their distracting apps 57% less often.

### See where your time goes

- **Today's use on your home screen,** so it never creeps up on you.
- **The last seven days, app by app,** and the reasons you gave for opening them.

### And make it fun

- **Night:** pure black, as Void, Stars or Snow
- **Day:** black on white
- **Terminal** and **CRT:** a glowing green monitor, flat or curved
- **Cassette** and **Radio:** an old handheld game with a music player, in six colours
- **iPod:** a screen and a click wheel that turns, in charcoal, dimmed silver or lightly smoked

Cassette, Radio and iPod show the song that's playing, with buttons to pause or skip, so you can change the music without opening
the app.

### Private by design

Retro Shell has no internet permission. What it knows about you never leaves your phone.

## Two versions

The home screen, the themes, screen time and the pause are the same in both. Plus adds three features, which need a powerful
permission.

| | Retro Shell | Retro Shell Plus |
|---|---|---|
| Everything described above | Yes | Yes |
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

## What it asks for, and why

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
