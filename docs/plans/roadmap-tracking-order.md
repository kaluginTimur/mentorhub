# Roadmap: the order of the tracking items before the track page

Branch: `chore/roadmap-tracking-order`
Roadmap item: none

## Scope

Goal: the order of Next follows what depends on what before the track page is reorganized. Whether mentors stay recorded on ended enrollments and finished cohorts after leaving the track is decided first, since the filter by mentor and what the page shows depend on it; the shared backend helpers come before the enrollments list in full, which would otherwise add another copy of the check of a search text.

Approach: only `docs/roadmap.md` changes. "Mentors kept after leaving the track, reconsidered" moves from Ideas to the first place in Next, its text kept, with a line that it is decided before the filters of the enrollments and the track page reorganized; the choice itself is a change of its own. "Shared backend helpers" moves to the second place, with the reason. The other items keep their order.

Out: deciding the mentors question; any other item.

Capabilities searched: enrollments (ENR-13, ENR-15), cohorts (COH-9). An edit of the roadmap is not behavior, so no requirement describes it and none should.

## Tasks

| Task | Who | Status |
|---|---|---|
| T1 Reorder Next in `docs/roadmap.md` | designer | done |

## Partial work

## Decisions

- 2026-12-16: confirmed the goal, the approach and the path (`chore/roadmap-tracking-order`): "да, подтверждаю".
- 2026-12-16: accepted the edit and asked to commit it: "да, коммить".

## Handover

- Waiting for: `/pr`, started by the owner.
- To read: `git diff origin/main -- docs/roadmap.md`.
- Documents changed:
  - changed `docs/roadmap.md`: "Mentors kept after leaving the track, reconsidered" moved from Ideas to Next 1, with a sentence that it is decided before the enrollments list in full and the track page reorganized; "Shared backend helpers" moved from Next 7 to Next 2, with the reason; the other items of Next keep their order (3 to 8).
- State: T1 done and committed, accepted by the owner; reviewer clean; verification of docs passes (check-docs, requirements tests, trace).
- Open questions: none.
- On approval: `/pr`.
- On remarks: `/chore roadmap-tracking-order`.

## Agents

| Agent | Model | Id |
|---|---|---|
| reviewer | default | a5ba93c3b33443596 |
| verifier | default | ac861a878d99124af |
