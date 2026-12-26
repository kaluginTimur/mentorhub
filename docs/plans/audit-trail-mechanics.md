# Common mechanics of the audit trails

Branch: `chore/audit-trail-mechanics`
Roadmap item: none

## Scope

**Goal.** Reading and writing the history of a subject lives in one place, so that the next history (notes, assignments) takes ready mechanics instead of a third copy, and a defect is fixed once. The copies have drifted already: `TrackAuditTrail` treats a change without fields apart, `UserAuditTrail` does not (task 1 found that the treatment was not needed: Jackson 3 writes and reads such a record).

**Approach.**

1. A class `AuditTrail<C>` in the public part of the module `audit`: finds the action by name, skips an unknown one with one warning per action, skips an entry whose details cannot be read, with a warning, builds the page (`totalItems` counts the skipped entries), and converts a change to JSON and back. A change without fields is handled the same way for every subject, without a list of its types.
2. One record `RecordedChange<C>` in `audit` in place of `RecordedTrackChange` and `RecordedUserChange`.
3. `TrackAuditTrail` and `UserAuditTrail` stay as thin wrappers that pass their subject type and their actions with the types of their details. `audit` still knows no action of another module and depends on no domain module; access is checked by the owning module.
4. `InvitationAuditTrail` stays as it is: it only writes ready details.
5. Decision 0005 says that the mechanics of a history live in `audit`, since it names the module's public API.

Weighed and rejected: a base class the two extend (ties the modules to its internals for the same amount of code); no wrappers at all (the subject type and the actions would spread over the services).

**Tests.** Behavior does not change: the existing tests pass with their checks unchanged (imports and declared types may change). One ordinary test without an id in `audit` for a change without fields, unless something there already checks it.

**Requirements.** Searched: audit, and the histories of tracks and user administration. AUD-6 and AUD-7 describe the behavior and do not change. No contract, migration or screen changes.

## Tasks

| Task | Who | Status |
|---|---|---|
| 1. `AuditTrail<C>` and `RecordedChange<C>` in `audit`, both trails turned into wrappers, the test of a change without fields | backend-dev | done |
| 2. The sentence in decision 0005, and the backend guide's line on histories, which named the old way | coordinator | done |
| 3. Review and verification (backend, docs) | reviewer, verifier | done; the one minor finding fixed |

## Partial work

## Decisions

- 2026-12-26: "подтверждаю, AuditTrail отдельным chore следом" (from the change repeated-code-rule: the mechanics move in this change, although pull request 92 left the classes apart)
- 2026-12-26: "подтверждаю, создавай ветку и начинай" (the goal, the approach and the path as in Scope)
- 2026-12-26: "исправляй замечания. логгер принимаю, коммить" (the review finding is fixed; the logger `com.mentorhub.audit.AuditTrail` of both warnings is accepted; the change is accepted and committed)

## Handover

- Waiting for: `/pr`
- To read: `git diff origin/main...HEAD`
- Documents changed:
  - `docs/architecture/decisions/0005-audit-log.md`, changed: the public API of `audit` names `AuditTrail`; "depends on no other module" became "on no domain module", since it uses the open module `shared`; its Why says the same
  - `docs/development/backend.md`, changed: the line on histories in Audit names `AuditTrail` in place of `AuditLog.findBySubject` and no longer retells the skipping of unknown actions; shortened, no passage added or widened
- State: tasks 1 and 2 done; `backend-dev` ran the backend verification: 1139 tests, pass. A detail it chose: both warnings now come from the logger `com.mentorhub.audit.AuditTrail`, their text unchanged
- Verification by `verifier`: backend 1139 tests, docs checks, all pass. Review: non-blocking, behavior the same for every action of both modules
- Open questions: none
- Guide passages added or widened: none

## Agents

| Agent | Model | Id |
|---|---|---|
| backend-dev (task 1) | default | ac620a4ec3ad38a78 |
