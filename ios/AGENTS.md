# iOS instructions

Follow [the repository instructions](../AGENTS.md). This is a native
SwiftUI app; Android remains an independent implementation of the same
checklist format and behavior.

## Implementation

- Use platform controls, standard navigation, accessible labels, and
  Dynamic Type. Keep touch targets usable and verify Hebrew and mixed
  RTL/LTR content rather than forcing one direction on the whole app.
- Keep observable UI state on the main actor. Run disk work and expensive
  parsing off the main thread; use asynchronous networking. An `async`
  function alone does not make a blocking operation nonblocking.
- Serialize persistence so rapid progress updates cannot overwrite newer
  state. Write atomically, preserve recoverable data, and surface errors.
- Keep progress identities stable for unchanged items after editing.
  Distinguish duplicate topics and items. Reset progress only when the
  user requests it or the corresponding item no longer exists.
- Respect security-scoped file access and release it when finished.
  Bound imported data and handle cancellation without losing edits.
- Use standard push/back and sheet transitions. Large panels must keep
  a clear navigation context and support normal dismissal gestures.
- Preserve standard text editing and keyboard behavior. Forms must work
  with the software keyboard and an external keyboard.

## Build and verification

- The source of the Xcode project is `ios/project.yml`. Generate it with
  `xcodegen generate --spec ios/project.yml` from the repository root.
- Build `ios/FlexiCList.xcodeproj` with scheme `FlexiCList`. Use an iOS
  Simulator destination for development and disable signing for simulator
  builds. Keep DerivedData and generated projects ignored.
- Run focused model and persistence tests before UI verification. Check
  list navigation, completion, reset, reload, and edited item identity
  when those behaviors change.
- Verify affected layouts and gestures in the simulator. For forms, check
  keyboard presentation and dismissal; for adaptive layouts, check both
  portrait and landscape and a larger text size.
- Sign only when a device build is needed. Keep team IDs, profiles, device
  identifiers, and local overrides in ignored local files. Preserve the
  installed app's data when updating it.
- Installation does not prove launch or correct behavior. Report each
  observed result separately, and distinguish simulator checks from a
  physical device check. Do not launch for an install-only request.
