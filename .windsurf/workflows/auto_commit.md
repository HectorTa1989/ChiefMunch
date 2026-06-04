---
description: Auto-stage, commit, and push changes with AI-generated conventional commit messages
---

# Auto Commit & Push

Automatically stages all modified files, generates a Conventional Commit message, commits, and pushes to the current branch.

## Steps

1. Run `git status` to see which files are modified.
2. Analyze the diff for each file group (backend, frontend, config, docs) to understand what changed.
3. Generate a commit message following **Conventional Commits** format:
   - `type(scope): description`
   - Types: `feat`, `fix`, `refactor`, `docs`, `chore`, `ci`, `test`, `perf`
   - Keep description under 50 characters, use imperative mood
   - Add a blank line + body bullet list if the change is complex
4. Stage all changes with `git add -A`.
5. Commit with the generated message.
6. Push to the current upstream branch using `git push origin $(git branch --show-current)`.

## Examples

- Single fix: `fix(backend): resolve CORS origin mismatch for advisor batch`
- Feature: `feat(frontend): add trade advisor batch recommendations panel`
- Refactor: `refactor(data-fetcher): replace yfinance with direct Yahoo Finance API`
- Config: `chore(docker): remap postgres and redis ports to avoid host conflicts`

// turbo
7. Execute the commit and push commands.
