@AGENTS.md

## Claude Code

- The maintainer's agent-guardrails plugin provides the approval hooks (git commit/push, destructive commands, external writes), Prettier-on-edit (a no-op here, since the repo has no Prettier), the `final-reviewer` agent, and the `epic-planning` and `coding-standards` skills. The plugin is private, so other sessions may not have it; none of it is copied into this repo, and this repo's own docs take precedence over `coding-standards`
- PR review bot guidance: `REVIEW.md` (not this file)
- Area rules: `.claude/rules/` (see the Code Style table in `AGENTS.md`)
- Project skill: `.claude/skills/ticket-format/` for drafting GitHub issues
