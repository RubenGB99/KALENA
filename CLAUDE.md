# Claude Code instructions for KALENA

Read `AGENTS.md` first and follow its shared rules. These instructions complement, rather than replace, the repository-wide agent contract.

- Before starting work, check the current branch and uncommitted changes. The current `main` may be behind an active Claude branch; never assume that a previous task was merged.
- Coordinate with Codex through isolated task branches and pull requests. Do not edit Codex's branch or overwrite its work. Assign ownership of overlapping files before parallel work begins.
- When handing work to Codex, provide the task, acceptance criteria, relevant files, branch/base SHA, tests run, and remaining risks. When taking over from Codex, independently inspect its branch and diff first.
- Treat Rubén as the final decision-maker. Do not merge, publish, change repository security settings, or alter CI/release behavior without explicit approval.
- Before changing version numbers or release notes, read the versioning policy in `docs/TECNICO.md` and the current version in the relevant module's Gradle file.
- Keep `docs/CONTEXTO.md` and `docs/TECNICO.md` consistent with accepted changes; do not record speculative work as completed.
