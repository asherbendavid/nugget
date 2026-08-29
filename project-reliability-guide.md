# Project Reliability Guide

*A lightweight, DO-178C-inspired workflow for hobbyist projects (Android/Kotlin, VB.NET, ESP32/Arduino, Rust)*

This document is meant to be pasted into a new chat at the start of a new project, so Claude can apply this process step-by-step instead of jumping straight to code.

---

## How to use this doc

At the start of a new project chat, say something like:
> "Here's my reliability guide [paste/attach this doc]. Let's start a new project: [describe project]. Walk me through Step 1."

Then work through the steps in order. Don't skip Step 1 and 2 even for small projects — they take minutes and save hours.

---

## Step 1 — Write the requirements (informally, but in writing)

Before any code is written, define:

- **What must it do?** (the happy path — 3–5 bullet points max)
- **What must it never do?** (the "must never" list — this is the most important part)
- **What inputs/conditions will it actually see in the real world?** (bad GPS fix, no WiFi, malformed file, user double-tapping a button, power loss mid-write, etc.)

> Claude: help me draft these three lists before writing any code. Push back if my "must never" list is too short or too vague.

---

## Step 2 — Identify the high-consequence parts

Not all code deserves equal scrutiny. Quickly tag each major component as:

- **Critical** — wrong behavior causes real harm, data loss, or a safety issue (e.g. overspeed alert logic, financial transaction posting, gate control commands)
- **Important** — wrong behavior is a real bug but recoverable (e.g. trip odometer drift, wrong unit conversion)
- **Cosmetic** — wrong behavior is just annoying (e.g. UI alignment, log message wording)

> Claude: help me sort the components of this project into these three tiers before we design anything, so we know where to spend testing effort.

---

## Step 3 — Design with branches and edge cases in mind

For every `if`/`else`, `when`/`switch`, or state machine, explicitly list:

- Every branch / state
- What triggers each one
- Whether it's been deliberately tested (not just "ran the app and it seemed fine")

> Claude: when proposing a design, list out the branches/states up front and flag any that look untested or unconsidered.

---

## Step 4 — Write unit tests alongside the code (not after)

For **Critical** and **Important** components:

- Write unit tests for the happy path
- Write unit tests for each "must never" item from Step 1
- Write unit tests with deliberately bad/garbage/out-of-range input (robustness testing)
- For stateful logic (state machines, services, parsers), test re-entry/restart conditions explicitly — e.g. "what happens if this function is called a second time," "what happens on reconnect," "what happens if this fires mid-write"

> Claude: propose unit tests as part of implementing any Critical or Important component, not as an afterthought. Use whatever test framework fits the language (JUnit/Robolectric for Kotlin, MSTest/xUnit for VB.NET, built-in `#[test]` for Rust).

**ESP32/Arduino note:** Plain Arduino IDE sketches can't run real unit tests. PlatformIO (VS Code extension) + the Unity test framework can, and supports two test environments:
- **Native tests** — run on the PC, no flashing required. Pull pure logic (state machines, parsing, debounce, OTA flag checks, AT-command response parsing) out into plain C/C++ functions so they can be tested this way — fast iteration, easy to feed garbage/corrupted input.
- **Embedded tests** — same Unity syntax, but flashed to the board, for anything that genuinely needs the hardware (WiFi radio, NVS, GPIO).

This has a real setup learning curve (cryptic build errors, native vs. embedded config takes some fighting) — start with one trivial native test on a new/small project before converting anything existing.

---

## Step 5 — Simulate independent review

Solo dev = no second pair of eyes by default. Force it artificially:

- Before testing your own implementation, re-read the Step 1 requirements fresh and check the code against them line by line
- Where possible, build a separate test harness/tool that exercises the real component without relying on the same assumptions used to build it (e.g. GPX Location Spoofer for Vaart)

> Claude: after implementing a Critical or Important component, do a fresh pass comparing the code against the original requirements/must-never list, and call out anything that doesn't match — even if you wrote the code yourself.

---

## Step 6 — Configuration management (keep it simple)

- Use semantic versioning consistently (already a habit)
- Tag releases in Git so a version number maps to an exact commit
- For multi-repo projects, note which versions of each repo were used together

> Claude: remind me to tag a release in Git once a milestone/version is complete, and keep version numbers consistent across any related repos.

---

## Quick-reference checklist (paste at the top of a new project chat)

- [ ] Requirements written: happy path / must-never list / real-world inputs
- [ ] Components tiered: Critical / Important / Cosmetic
- [ ] Branches/states identified before design
- [ ] Unit tests written alongside Critical/Important code
- [ ] Robustness tests with bad input included
- [ ] Independent re-check against requirements done
- [ ] Release tagged in Git

---

*Adapted from DO-178C principles (requirements traceability, structural coverage, independence of verification, level-of-rigor by consequence, configuration management, robustness testing) — stripped of certification/paperwork overhead, kept as personal engineering discipline.*
