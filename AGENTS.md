# Repository instructions

## Scope

- Write source code, comments, and project documentation in clear US English.
- Complete the authorized task. Keep unrelated changes intact. Do not
  merge, push, publish, or rewrite Git history unless the user asks.
- Prefer a small, readable solution. Add a dependency only when the
  platform APIs and existing code cannot reasonably do the job.

## Navigation and documentation

- Read the relevant instructions again when starting work in a new area.
  For iOS, also read [the iOS guide](ios/AGENTS.md).
- Start with [README.md](README.md) for current behavior and build steps.
  Android code is under `app/src/main`; iOS code is under `ios/`.
- Use `rg` to find symbols and document headings. Read the relevant files
  or sections instead of whole directories. Skip generated outputs and
  dependency caches when searching.
- Update usage and build documentation in the same change as a feature.
  Keep README for users; keep agent rules in these instruction files.
- Use short paragraphs and useful headings. Prefer lines near 75
  characters; keep commands and links intact. Verify relative links.

## Code and data

- Keep parsing, progress rules, persistence, and views separate enough to
  test behavior without driving the UI.
- Preserve Markdown compatibility between platforms. Check flat and
  topic-based lists, repeated items, empty input, Unicode, and RTL text
  when changing the format or progress identity.
- Keep UI responsive. Network requests have timeouts, size limits, and
  visible errors. Do not hide failed saves or overwrite unreadable data.
- Keep vendor archives, downloaded models, dependency caches, generated
  projects, build outputs, and signed artifacts out of Git. Keep local
  signing settings, device identifiers, credentials, and keys out of
  source code, documentation, commits, and reports.

## Verification

- Run the smallest checks that can expose a defect in the change. Before
  reporting completion, run the affected tests and build the changed app
  target. Broaden checks only when shared behavior or failures require it.
- Test behavior and boundary cases, including persistence after reload;
  avoid tests that merely repeat implementation details.
- For documentation-only changes, check formatting, links, and the diff.
  Do not build applications just because a document changed.
- Use `caffeinate -i` for long builds and test runs on this Mac.
- State which checks ran and their results. Distinguish a successful
  build, automated tests, simulator interaction, installation, launch,
  and a check on a physical device. Do not claim unobserved results.
- Review `git diff --check` and the final diff. Stage only task files if
  committing; use a concise English summary and explain non-obvious why.

## References

- [Usage and build](README.md)
- [iOS instructions](ios/AGENTS.md)
- [Release requirements](RELEASING.md)
- [Privacy policy](PRIVACY.md)
