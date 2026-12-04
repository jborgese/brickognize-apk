---
name: ticket-format
description: "Preferred format for writing developer tickets (Jira, Linear, GitHub Issues). Use when drafting, creating, or editing tickets, stories, or issues."
---

# Ticket Format

This repo tracks work in GitHub Issues on `jborgese/brickognize-apk`; there are no epics, sprints, or story points.

Always structure developer tickets with these four sections.

## 1. User Story

Outcome-focused, written from the perspective of who benefits. Never list implementation details here.

```
As a [role], I need [capability] so that [outcome].
```

- Pitch at the right level of abstraction: if the ticket covers multiple related items (e.g. accordion + tabs), generalize ("components", not "accordion").

## 2. Acceptance Criteria

Testable, product-readable bullets, written so a QA or PO can verify them without reading code.

- Describe observable behavior, not implementation.
- One condition per bullet.
- Cover the happy path and key edge cases.
- **Render as checkboxes** in the tracker's native format (`- [ ]` in GitHub issues), not plain bullets, so QA gets a clickable checklist.
- **Group AC under bold sub-headers by feature area** (e.g. **Settings tab**, **Add user**, **API**, **Database**, **Empty state**) so long AC stays scannable instead of one flat list.
- When the ticket defines a new API surface, include endpoint contracts as AC items (method, path, auth requirement, behavior). These are product-observable and belong in AC, not only in callouts.

## 3. Callouts

Developer implementation notes only. Keep it short; if it's obvious, leave it out.

- Fragments and phrases are fine; callouts don't need full sentences.
- Only include things that would genuinely trip someone up or save them meaningful time.
- Include file locations when they're known.
- Short, focused code snippets (under ~10 lines, illustrating a single change) can live inline.
- Large code blocks, detailed migration mappings, or multi-file diffs belong in a **ticket comment**, not the body.
- Flag decisions that need PO sign-off (e.g. exact match semantics, UI copy).
- Note cross-repo or cross-surface impacts (e.g. a shared config change that affects E2E tests).
- **Scope changes go in the body.** When asked to add scope or edit the ticket, update the description (user story, AC, callouts) rather than adding a comment.

**Callout style:** terse implementation breadcrumbs. Each bullet tells the dev where to go and what to touch, with inline code references. Example:

```
- domain: add `archivedAt: Long?` to `BinLocation` and `BinLocationEntity`
- `BinLocationRepository` already saves every entity field; no API change
- update the backup mapper to export `archivedAt` when present, and keep importing older backups
- requires a migration: `ALTER TABLE bin_locations ADD COLUMN archived_at INTEGER`
```

**Order callouts by component in execution/dependency order.** Use a bold component header plus an inline path for each group:

1. **External / prerequisites**: Brickognize API behavior, permissions, device or SDK requirements. Mark "do this first" if they must exist before end-to-end testing.
2. **Domain models** (`domain/model/`): everything else depends on them.
3. **Database** (`data/local/`): entities, DAOs, and a migration; schema before repositories.
4. **Network** (`data/remote/`): API interface and DTO changes.
5. **Repositories and use cases** (`data/repository/`, `domain/usecase/`, with bindings in `di/`).
6. **UI** (`ui/<feature>/`, `ui/navigation/`): screens and ViewModels.

**Cross-story dependencies:** if a callout depends on work in another story, say so explicitly (e.g. "scope creation tracked in Story B" or "prerequisite: Story A must be deployed first").

**Prerequisites:** flag anything that must exist before the ticket can be tested end-to-end (auth scopes, external service setup, another story's deploy) with "do this first" or "prerequisite".

## 4. Rollout

**Test plan:** [What will be tested (unit/integration/e2e/manual), where, and by whom.]
**Legacy / migration handling:** [Data backfill, compatibility shims, one-way migrations, and rollback constraints for existing production data.]

## Workflow

- **Show a draft before creating.** Present the ticket content for review before running any create command.
- **Make the description render as structured content.** Headings, bullets, and checkboxes must render in the tracker, not collapse to flat text. Pass the body with `gh issue create --body-file` so Markdown survives; check the result and fix the description if it flattened.

## Dependencies

- Always record "blocked by #N" / "blocks #N" between related issues.
- When creating a set of related issues, present the full dependency graph before creating any links. Confirm the chain is correct, then create all links in one pass.
