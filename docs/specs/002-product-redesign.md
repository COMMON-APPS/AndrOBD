# AndrOBD — product UI/UX redesign

Status: Proposed / implementation in milestones | Revision: 1

## Direction

A calm, driver-readable diagnostic workspace, not a generic dashboard with
speedometer decoration. Make the distinction between **offline**, **demo**,
**adapter connecting**, **vehicle ready**, and **saved recording** unambiguous.
Never show invented health scores, live values, or "no faults" before evidence.

The current experience relies on a logo splash, toolbar icons, and a service
submenu. The actual Android 15 emulator baseline and UX-001 make the problems
visible: little guidance about connection, unfamiliar ECU terms, and unclear
next actions. Preserve technical depth while making the common path discoverable.

![Proposed Home, Live Data and Fault code visual concept](../design/androbd-redesign-concept.png)

## Navigation and information architecture

| Destination | User goal | Primary information / action |
| --- | --- | --- |
| Home | Know whether and what is connected | Session card, adapter setup, demo, recordings; when ready, visible read-only shortcuts |
| Live data | See what the vehicle is reporting | Search/filter; readable value + unit + name; selected metrics / dashboard and chart actions |
| Fault codes | Understand diagnostic findings | Stored/pending/permanent categories, code and description, clear distinction between no codes and unavailable data |
| Vehicle / session | Identify the current module, adapter, vehicle | Protocol, ECU address, vehicle information; settings, recording and export access |
| Advanced | Access expert tools | Freeze frames, tests, extensions, PID settings, logs, existing capabilities |

Keep existing routes and features available during the migration. Do not hide
advanced functions permanently; do not add new vehicle commands. Use an
eventual persistent top-level navigation model only after the current
Activity/back-stack and state are covered by tests. Screen-specific actions
belong on their screen. Destructive actions stay behind explicit confirmation.

## Visual system

- Native Material 3, dark and light themes; purposeful blue-green accent
  (light #006B68, dark #79D7D0). Surfaces light #F3F6F8 / dark #10191F;
  cards #FFFFFF / #1B2930; on-surface #14262E / #E4F0F2;
  muted #4B626C / #A9C1C7. Use resource-backed semantic tokens, not per-screen literals.
- Warning #875200 / #FFD18B, error #A12C32 / #FFB3B5. State is always
  conveyed in text, not just color.
- Typography: 28sp page heading, 20sp section heading, 16sp body,
  14sp supporting label; large numerals with unit adjacent where relevant.
  Respect font scaling; no fixed-height text rows or clipped notices.
- 16dp page gutters, 8dp rhythm, 16–20dp card corners, 48dp minimum
  interactive target; native ripple and focus affordance. Generous space
  for scanning but no giant empty hero images.
- Clear session context wherever data is shown. Simulated data is labeled;
  values retain units and PID/ECU details remain accessible.
- Preserve system/forced theme choice, RTL, localization, TalkBack, and
  portrait/landscape. Test at least normal and 1.3x font, dark and light.
  All displayed strings live in resources. Do not invent translations.

## Milestones (SDD + incremental refactor)

1. UX-001 ECU picker: names first, protocol/address preserved, demo context
   and readable headers. Independent prerequisite; complete visual checks.
2. UX-002 Home / session entry: replace passive splash with purposeful UI,
   explicit fresh-install demo vs adapter setup, session status, recordings,
   and read-only entry points. Preserve existing configured auto-connect,
   USB intents and file intents. Implement one reusable presentation component
   and scoped semantic color resources. Existing diagnostic and adapter code stays.
3. UX-003 Live data: redesign rows/filters/empty states; introduce a
   presentation model with no transformation of diagnostic data; keep charts,
   multiselect and dashboards functional.
4. UX-004 Faults and vehicle details: restructure the code list and metadata,
   test stored/pending/permanent/no-data states and existing clear confirmation.
5. UX-005 Navigation & architecture: extract feature UI controllers/state
   from MainActivity once each path is covered. Introduce shared components,
   reduce duplicated UI state, and evaluate navigation only after parity.

## UX-002 acceptance criteria

- With no adapter preference a launch shows offline home, no simulated or
  physical session started. Demo action starts the existing simulation without
  writing a different adapter preference; selecting ECU still works.
- A saved adapter/demo preference still uses the existing startup flow. A
  configured physical adapter is clearly separate from demo; setup opens the
  existing settings. Existing permission checks and connection paths are reused.
- Active demo home shows explicit "Demo session" / simulated data; user can
  reach Live data, Fault codes and Vehicle info through direct read-only
  entry points (same existing OBD service routes) and disconnect. No session
  means no enabled diagnostic shortcuts. A connecting physical adapter must
  not be described as vehicle-ready.
- Saved-recording entry opens existing file selection; attribution, version,
  translation link and hidden ListView compatibility remain.
- Light/dark and large-font home is readable with scrolling. Build and tests
  pass; emulator captures offline, dark offline, ECU picker and active demo
  screens. Add tests for offline entry, explicit demo and navigation.
- No new transport, diagnostic interpretation, write commands, or physical
  vehicle testing claims. Report hardware validation limitations explicitly.

## Delivery gate

Commit the spec first. Build in separate reversible PRs, record actual
emulator evidence and regression results, then merge only when accepted.
Future screens use this visual language but their sketches are proposals, not
evidence of already implemented functionality.
