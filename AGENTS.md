# Repository agent instructions

These rules apply to every coding agent working in KALENA, including Codex and Claude Code.

## Protect the working tree and history

- Never work directly on `main`. Start from the current `main` unless Rubén explicitly asks to continue an existing branch.
- Before editing, inspect `git status`, the current branch, `git log -5 --oneline`, and the diff. Preserve all pre-existing and uncommitted work.
- Use a separate branch for each independent task. Do not share a writable working tree between agents or edit the same files concurrently without an explicit handoff.
- Never force-push, reset a shared branch, discard another agent's changes, or merge automatically.
- Do not merge pull requests, publish releases, create tags, change signing configuration, or alter repository permissions/secrets unless Rubén explicitly authorizes that exact action.
- Keep pull requests narrowly scoped. Separate unrelated fixes and agent-coordination changes from product features.

## Validate before claiming success

- Read `docs/CONTEXTO.md`, `docs/TECNICO.md`, and relevant module documentation before making architectural changes.
- Follow existing patterns and inspect existing tests before adding new abstractions or dependencies.
- Run the narrowest relevant tests first, then broader module checks when practical. Report commands and actual outcomes; never claim a test ran if it did not.
- For Android changes, run `./gradlew :app:testDebugUnitTest` and the relevant build task. For Wear OS, Windows, or shared protocol changes, run the corresponding module tests and builds when available.
- A green build is not proof of correct runtime behavior. Explicitly state device-only, Jellyfin integration, or UI checks that remain unverified.
- Update the appropriate changelog, technical history, and handoff notes when an accepted change changes user-visible behavior or an architectural decision.

## GitHub Actions and releases

- Inspect workflow triggers before pushing. Some workflows call real Jellyfin services, boot an emulator, or publish diagnostic logs; avoid triggering them unnecessarily.
- `.github/workflows/startup-probe.yml` is expensive and should only run when its documented trigger or manual dispatch is intentionally used.
- The Android workflow can publish artifacts and clean up old releases on `main`; the Windows workflow can replace its published MSI. Never push product changes to `main` as a shortcut for testing.
- Prefer a pull request and wait for relevant CI checks before recommending integration. If CI is unavailable, report that limitation and provide local validation evidence instead.
- Never put credentials, tokens, signing material, or private server details in source, commits, logs, prompts, or artifacts.

## Scope and design

- Make the smallest change that fixes the stated problem. Do not opportunistically redesign adjacent features.
- Preserve Kalena's established visual identity, compatibility, application IDs, signing lineage, and versioning rules.
- For animation matching, use `tools/medir_animacion.py` and measured reference material when available; do not estimate by eye when the project rules require measurement.
- Treat `docs/CONTEXTO.md` and `docs/TECNICO.md` as important context, but verify current behavior against the code and tests when documents conflict.
- Ask Rubén before broad refactors, changes to release/CI policy, migrations, destructive operations, or changes that could affect published installs.

## Agent handoffs

When stopping or handing work to another agent, record:
1. Task and acceptance criteria.
2. Branch and latest relevant commit SHA.
3. Files changed and key implementation decisions.
4. Tests actually run and their results.
5. Remaining issues, risks, and dependencies.
6. The next concrete action and how to verify it.

The receiving agent must inspect the actual branch, worktree, and diff before continuing rather than relying only on the handoff summary.
