# Danfe Watch

An Android app that gives chosen apps a time budget inside a window of the day, and puts a
blocking panel over them once the budget is spent.

| Dark | Out of time | Light |
|---|---|---|
| ![](docs/screenshots/screen-dark.png) | ![](docs/screenshots/blocked-screen.png) | ![](docs/screenshots/screen-light.png) |

## What it does

- **Watches the apps you pick.** Instagram and Reddit by default, changeable to anything
  with a launcher icon.
- **Two budgets at once.** A daily allowance and a weekly one. Whichever runs out first
  blocks the app.
- **Only inside a window.** 17:00 to midnight by default. Use outside the window is neither
  counted nor blocked.
- **A lock on the settings.** Lock them for a day, a week or a month. Until it expires the
  limits can be made stricter but never looser, apps can be added to the list but not taken
  off, the window can widen but not narrow, and the lock cannot be cut short.

- **Counts the time you save**, against how you used the same apps in the same hours before.
- **Asks where that time went.** Working out, gaming, studying, or activities of your own. Graphs
  show how much was saved, from which apps, and what it was put towards. Choose and order them
  from the menu.
- **A danfe.** The Himalayan monal, in 3D. It watches your finger, minds being poked in the eye, likes having its
  neck stroked, and will turn its back on you if you keep at it. Sounds can be switched
  off.

## Installing it

No Android Studio needed. Open this on the phone itself:

**[Download the APK](https://github.com/AnimeshDali/Danfe-Watch/releases/latest)**

1. Tap the `.apk` under Assets. Android will ask you to allow installing from your browser.
2. Open it when the download finishes, and install.
3. Open the app and grant the two permissions it lists, **usage access** and **drawing over
   other apps**. Neither has a pop-up, so the app links to the Settings page for each.
4. Choose your hours and apps and press **Save**. Press **Lock** to set your limits, and to be
   held to them for a day, a week or a month if you want.

From 0.7.0 on, a new version installs over the old one and keeps your settings. Version 0.6.0
and earlier have to be uninstalled first, which clears them.

The time you have saved is also kept in `Downloads/Danfe Watch/danfe-watch-progress.txt`, which
stays on the phone if the app is uninstalled. To put it back after installing again, open the
menu, tap **Restore my progress** and pick that file. On Android 9 and earlier, choose where to
keep it from the menu first. The limits and the lock are not in the file.

Every push also builds an APK in the **Actions** tab, but those are zipped and only
downloadable while signed in to GitHub.

To build it yourself you need JDK 17 and the Android SDK:

```
gradle :app:test
gradle :app:assembleDebug
```
