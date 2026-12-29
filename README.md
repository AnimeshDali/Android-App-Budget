# App Budget

An Android app that gives chosen apps a time budget inside a window of the day, and puts a
blocking panel over them once the budget is spent. Built for one case: Instagram and Reddit,
30 minutes between them, after 5pm, with a weekly cap as well, and settings that cannot be
loosened until the lock runs out.

## What it does

- **Watches the apps you pick.** Instagram and Reddit by default, changeable to anything
  with a launcher icon.
- **Two budgets at once.** A daily allowance and a weekly one. Whichever runs out first
  blocks the app, so a quiet Monday cannot be spent all at once on Saturday.
- **Only inside a window.** 17:00 to midnight by default. Use outside the window is neither
  counted nor blocked.
- **A lock you cannot talk yourself out of.** Lock the settings for a day, a week or a
  month. Until it expires the limits can be made stricter but never looser, apps can be
  added to the list but not taken off, the window can widen but not narrow, and the lock
  itself cannot be cut short.

## What it cannot do, which you should read before trusting it

**It cannot stop you uninstalling it.** Android gives no ordinary app that power. Clearing
the app's data in Settings also wipes the lock. The lock makes getting around the limits a
deliberate act rather than an idle one, and that is the whole of what it does. If you need
more than that, the limits have to sit somewhere you do not control, such as a router or a
family-managed account.

**It needs two permissions that Android does not ask for in a dialog.** Usage access and
drawing over other apps are both granted by hand in Settings. The app links straight to
both pages. Revoke either and blocking stops, which the notification will say.

**Some phones kill background services.** On several makes, exempting the app from battery
optimisation is the difference between it working and silently not working. There is a
button for that in the app.

**A gap in the weekly figure is reported, not hidden.** A week's use cannot be rebuilt from
Android's event log, which only goes back a few days, so each day's total is written down as
it is measured. A day when the app was not running leaves no record. The app then says the
week's figure is at least that much rather than exactly that much.

**The block is a few seconds late.** The watcher checks every two seconds, so an app can
run a little past its budget before the panel appears.

## Installing it

No Android Studio needed. Every push builds a debug APK in GitHub Actions.

**Before the first build.** The workflow file is not in the repository yet, because the
token it was pushed with lacked GitHub's `workflow` scope. Grant it with
`gh auth refresh -s workflow` and add `.github/workflows/build.yml`, after which every
push builds an APK.

1. Open the **Actions** tab, pick the most recent green run on `main`.
2. Download the `app-budget-debug-apk` artifact and unzip it.
3. Copy `app-debug.apk` to the phone and open it. Android will ask you to allow installing
   from that source.
4. Open the app and grant the two permissions it lists.
5. Set your limits, press **Save**, then pick a lock length.

To build it yourself you need JDK 17 and the Android SDK:

```
gradle wrapper          # once, if you want ./gradlew
gradle :app:test        # the unit tests
gradle :app:assembleDebug
```

## How it is put together

The rules are kept apart from Android so they can be tested without a phone.

| File | What it holds |
|---|---|
| `usage/UsageCalculator.kt` | Turns screen events into how long each app was on screen. No Android classes. |
| `usage/BudgetPolicy.kt` | The window, the week, and the decision to block. No Android classes. |
| `usage/SettingsGuard.kt` | What the lock allows. No Android classes. |
| `usage/DailyLedger.kt` | The per-day record the weekly total is built from. No Android classes. |
| `usage/BudgetStatusReader.kt` | Ties the four together over the real event log. The service and the screen both call it, so they cannot disagree. |
| `usage/UsageEventReader.kt` | The only file that touches `UsageStatsManager`. |
| `service/BudgetService.kt` | The foreground service that checks every two seconds. |
| `service/BlockOverlay.kt` | The blocking panel. |
| `ui/BudgetScreen.kt` | The one screen. |

The first four files have unit tests covering the cases that are easy to get wrong: a
session that straddles the window opening, a phone put down with no pause event, an app
switch with no pause event, a stale record for today, a missing day, and every way the lock
can be loosened.

## Status

Written and compiled, **not yet tested on a phone**. The unit tests pass in CI and cover the
arithmetic and the lock, but nothing has checked how the overlay behaves on a real device.
Treat the first week as a trial.

## Licence

MIT. See `LICENSE`.
