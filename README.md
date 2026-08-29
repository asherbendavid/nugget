# Nugget

*A daily "thought for the day" reminder app for Android.*

`cvc.dashingdog.nugget`

---

## What it does

Each day, you set one short "nugget" — a thought, reminder, or intention for the day. It lives
in a persistent notification you'll see all day, and clears itself automatically at midnight.
If you haven't set one by a time you choose, a one-shot reminder nudges you to.

That's the whole app. No feeds, no accounts, no history (yet) — one thought, visible all day,
gone the next.

## Features

- **Persistent daily notification** — shows your nugget for the day; can't be swiped away by
  accident, and updates in real time if you change it.
- **One nugget per day** — re-entering overwrites the previous one.
- **Configurable reminder** — pick a time; if you haven't set a nugget by then, you get a
  one-shot nudge (skipped automatically if you already set one).
- **Survives reboots** — the notification and both alarms are restored automatically after the
  phone restarts, no need to reopen the app.
- **Doze/battery-optimization aware** — warns you (via a persistent in-app banner) if
  battery optimization is likely to kill the reminder or midnight-clear alarms, and again if
  notification permission is off. Both checks reflect live OS state and clear themselves
  automatically once resolved — no need to dismiss or re-check manually.
- **Timezone-shift safe** — midnight-clearing and reminder logic re-validate against the actual
  device date every time they run, rather than trusting a fixed scheduled time, so travel across
  timezones (or a device clock/date-line jump) can't cause the nugget to clear early, late, or
  the reminder to fire on the wrong day. (See [Design notes](#design-notes) below — this was
  built for correctness/completeness even though day-to-day usage is single-timezone.)

## Status

**MVP complete (Phases 1–3 of 4).** Feature-complete against the original v1 scope, confirmed
working on-device including real reboots, a real Doze/battery-optimization edge case, and a
multi-hour manual timezone-shift test.

Built in phases, each with its own on-device verification pass before moving on:

| Phase | Scope | Status |
|---|---|---|
| 1 | Core state model, persistence (DataStore), basic entry UI, real-time notification | ✅ Complete |
| 2 | Real alarm scheduling, reboot survival, boot recovery | ✅ Complete |
| 3 | Notification permission flow, battery-optimization warning, reminder-time config UI, icon polish | ✅ Complete |
| 4 | Share-sheet capture, nugget history (post-MVP) | Not started |

## Tech stack

- Kotlin, XML views (not Compose)
- `minSdk` 29 / `targetSdk` 36
- **DataStore (Preferences)** for today's live state — small, flat, readable from a
  `BOOT_COMPLETED` receiver before any Activity exists
- **AlarmManager** (`setAndAllowWhileIdle`, doze-safe) for the midnight-clear and reminder alarms
- Room DB reserved for the future history feature — not yet added; DataStore isn't suited to a
  growing collection

## Architecture

```
cvc.dashingdog.nugget/
├── data/            NuggetDataStore, NuggetState, NuggetRepository
├── logic/           Pure Kotlin, zero Android deps: MidnightRollover, ReminderScheduler,
│                     DateProvider, PermissionState, BatteryOptimizationState
├── alarms/          AlarmScheduler, MidnightClearReceiver, ReminderReceiver, BootReceiver
├── notifications/   NuggetNotificationManager, ReminderNotificationManager
├── permissions/     PermissionChecker, PermissionRequester
└── ui/              MainActivity, NuggetViewModel, SettingsBottomSheetFragment
```

`logic/` is deliberately framework-free, so every Critical-tier rule (day rollover, reminder
scheduling, boot-state derivation, permission/battery state types) is a fast, deterministic JVM
unit test using an injectable `DateProvider` — no emulator, no real waiting required.

### Reliability approach

This project was built following a personal [DO-178C-inspired reliability
guide](project-reliability-guide.md) — informal requirements and a "must never" list written
before code, components tiered by consequence (Critical/Important/Cosmetic), every branch/state
enumerated up front, and unit tests written alongside the code rather than after. Each phase
produced a handoff/acceptance note (folded into the full design doc) documenting anything that
diverged from the original plan and why — including two real on-device bugs and one entirely
unanticipated requirement (battery-optimization whitelisting) that only surfaced through real
hardware testing, not test suites.

**Test coverage:** 16 JVM unit tests (pure `logic/`, zero DataStore) + 11 instrumented tests
(anything touching DataStore or real OS state), all passing. Boot/alarm/permission-flow behavior
is verified manually on real devices rather than simulated, by design — some of what this app
depends on (real reboot behavior, real Doze enforcement, real notification-permission dialogs)
can't be meaningfully faked in a test harness.

## Design notes

A few decisions worth knowing if you're reading this code cold:

- **No `NuggetOverwritten` state.** Re-saving the same day is just a re-entry into `NuggetSet`
  with new text — there's no separate state, since nothing in the app behaves differently for an
  overwrite (MVP keeps no history).
- **`ReminderScheduler.evaluate()` gates its own skip condition.** A caller receiving `FireNow`
  never needs to separately check "but is a nugget already set?" — that check happens inside
  `evaluate()`, which returns `SkipNow` directly when appropriate. `FireNow` is always safe to
  act on unconditionally.
- **Midnight isn't a fixed timestamp — it's re-validated at fire time.** Every time the
  midnight-clear alarm fires, it re-checks the current date against the nugget's posted date
  before deciding to clear, reschedule, or (for a large eastward shift) hold. This is what makes
  the timezone-shift behavior self-correcting rather than dependent on catching every possible
  shift event.
- **The permission/battery warning bar has no "already dismissed" memory.** It reflects live,
  re-checked-every-resume OS state only. A real, current problem is shown whether it's the first
  launch or the thousandth — deliberately, since suppressing a live warning because it was seen
  before defeats the point of it.
- **Windows dev-machine quirk:** any test calling `NuggetRepository.saveNugget()` — even a single
  write — must be an instrumented test, not a JVM unit test. DataStore's atomic-rename write path
  conflicts with Windows filesystem behavior in a way that isn't visible or guardable from test
  code. This is why the JVM/instrumented test split in this project is stricter than "multi-write
  vs single-write."

## Roadmap (Phase 4, post-MVP)

- **Share-sheet capture** — create/save a nugget directly from the Android share sheet in other
  apps, instead of only through in-app entry.
- **History** — persist past nuggets (Room DB, once the collection needs real queries rather
  than DataStore's flat key-value model), including retaining both entries when a same-day
  overwrite occurs (currently the earlier entry is simply lost).

## Credits & attributions

See [ATTRIBUTIONS.md](ATTRIBUTIONS.md) for inspiration, libraries used, and media credits.

---

*Personal project — built by Chris ([@asherbendavid](https://github.com/asherbendavid)) under
the `cvc.dashingdog` app family: small, ad-free, single-purpose tools built to replace bloated
commercial alternatives.*
