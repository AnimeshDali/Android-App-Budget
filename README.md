# App Budget

An Android app that gives chosen apps a time budget inside a window of the day, and puts a
blocking panel over them once the budget is spent.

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

## Installing it

Every push builds a debug APK in GitHub Actions, so no Android Studio is needed.

1. Open the **Actions** tab and pick the most recent green run on `main`.
2. Download the `app-budget-debug-apk` artifact and unzip it.
3. Copy `app-debug.apk` to the phone and open it. Android will ask you to allow installing
   from that source.
4. Open the app and grant the two permissions it lists, **usage access** and **drawing over
   other apps**. Neither has a pop-up, so the app links to the Settings page for each.
5. Set your limits, press **Save**, then pick a lock length.

To build it yourself you need JDK 17 and the Android SDK:

```
gradle :app:test
gradle :app:assembleDebug
```
