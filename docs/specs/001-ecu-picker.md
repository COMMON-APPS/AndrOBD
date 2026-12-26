# UX-001: Make control-unit selection understandable

Status: Proposed | Owner: AndrOBD maintainers | Revision: 1  
Baseline: AndrOBD V3.0.2, commit `03682fc31668bfd0975d4935a030a91e23f9220c`

## Context and problem

On a fresh installation, AndrOBD defaults to its simulated demo connection. The Android 15 emulator run [#8](https://github.com/COMMON-APPS/AndrOBD/actions/runs/51966596121) captured the actual startup screen (`androbd-demo.png` in the instrumentation artifact): a modal titled "Select ECU address …" with five rows beginning with hexadecimal addresses. It is difficult for a first-time driver to tell which control unit to choose or even whether a real vehicle is connected.

Experienced OBD users still need the exact addresses and protocols. The improvement must make the choice approachable without hiding existing diagnostic information.

## User stories

- As a first-time demo user, I can recognize that data is simulated and identify the engine control module without understanding CAN addresses.
- As an experienced diagnostic user, I can distinguish all discovered control units using their exact address and protocol.
- As someone using a screen reader, dark mode or large fonts, I can understand and select a control unit without relying on color or clipped text.

## Proposed experience

- Use a clear title, **Choose control unit**; in demo mode include visible context that no physical vehicle is connected.
- Show the control-unit name first (for example, engine control module / ECM, transmission control module / TCM). Preserve existing SCM label where meaning is not verified. Use a secondary line for the unchanged hexadecimal address and protocol.
- Display unknown addresses as generic control units with their full original address; never fabricate a module type or protocol.
- Retain an explicit user selection; no automatic choice of a physical ECU, no new connection or command, no change to previously saved selection behavior.
- Keep the existing modal interaction and dismissal/disconnect behavior for this first increment. Make all new display text resource-backed and localizable.
- Use native theme-aware typography, sufficient touch targets, and a scrollable list which remains usable at enlarged font sizes.

## Acceptance criteria

1. Fresh Android 15 demo launch clearly labels the demo as simulated, and offers a readable control-unit selection.
2. Each discovered address maps one-to-one to a row; all original hexadecimal values and recognized protocol labels remain visible. Unknown address rows retain the exact value.
3. Selecting any row calls the existing ECU-selection path with its original numerical address. Existing preference restoration, single-ECU behavior, cancel/back and disconnect remain intact.
4. The user can read the rows in light and dark themes and with large font settings. TalkBack can identify the module, address, protocol and action.
5. Build, JVM tests and all existing Android instrumentation tests pass. Add a focused demo selection regression test and capture before/after emulator screenshots.
6. Test the demo workflow without physical hardware. Do not claim that simulated tests validate real vehicle communication.

## Technical scope

- `MainActivity.selectEcu` and display-only ECU description formatting; resource strings/layout and focused tests.
- No modifications to ELM transport, PID handling, commands, adapter permissions, address inference, connection selection/storage semantics, or DTC clearing.
- Broader onboarding, connection settings, live data/dashboard, fault-code screen design and app architecture are separate future specs.

## Test and delivery plan

1. Capture the current demo ECU dialog, then select a known module and record the resulting screen in CI.
2. Implement the presentation change in small commits; cover known/unknown address labels and original selection mapping.
3. Run the Android 15 emulator smoke test, extend it to select a known demo ECU and verify the active state; retain launch/disconnect coverage.
4. Inspect screenshots for normal and large font sizes, light/dark contrast and row readability. Inspect accessibility semantics.
5. Compare the screenshots to this specification. Merge only when the relevant test suite is green and acceptance criteria are met. Record limitations of untested physical adapter flows.

## Later UX work

After UX-001: spec and test a more explicit first-run connection/demo entry, followed by live-data navigation, dashboard readability, and fault-code views. Prioritize one measurable usability improvement at a time.
