# Closing the invitation of a student who has not signed in when their access ends

Branch: `change/close-invitation-on-end`
Roadmap item: Next #2, "The invitation of a student before they sign in": the part "Ending the enrollment of a student who has not signed in, and disabling them, close their open invitation (owner's decisions, 2026-12-17)". The rest of the item (correcting the email and the name) is a change of its own, `feature/correct-new-student`.

## Scope

Goal: a student who has not signed in and whose enrollment ended, or who was disabled, cannot get back in through their open invitation. Today accepting it enables them again with the student role (INV-12) until an administrator revokes it (INV-6), as the Known limitations of enrollments say.

Approach: the open invitation of such a student is revoked as INV-6 revokes it, in the same change that ends the enrollment or disables the student, whichever way that happens: ending an enrollment (ENR-16), ending a cohort, the access lifecycle (ENR-18), an administrator disabling the user (USR-4). It is audited as a revocation, with the actor of the change that caused it. Returning an ended enrollment (ENR-17) does not reopen it: the coordinator gives a new link (INV-22).

In: a rule in the requirements (invitations, or INV-22 widened), the audit catalog (AUD-7) if it needs it, the two lines of the Known limitations of enrollments about the open invitation and the wrong email reduced to what still holds, the test, the code.
Out: correcting the email and the name of a student who has not signed in (`feature/correct-new-student`); a new invitation status or error type (if one turns out needed, the path is wrong: stop).

Capabilities searched: invitations (INV-6, INV-12, INV-22), user administration (USR-4), enrollments (ENR-16, ENR-17, ENR-18, Known limitations), cohorts (ending a cohort), audit (AUD-7). None describes the closing, and one should.

## Tasks

| Task | Who | Status |
|---|---|---|
| T1 The requirement | designer | done |
| T2 The red test | test-engineer | done |
| T3 The code | backend-dev | done |
| T4 Review and verification | reviewer, verifier | done |

## Partial work

## Decisions

- 2026-12-20: split the roadmap item: closing the invitation first (`change/`), correcting the email and the name as a feature of its own.
- 2026-12-20: "закрывать как revoked" (close it as revoked).
- 2026-12-20: "возврат не переоткрывает" (a return does not reopen it).
- 2026-12-20: an invitation with the student role and another role is not a business case now: "никто не будет приглашать пользователя с ролью student и любой другой существующей в данный момент ролью (ментор, координатор, админ)". INV-23 revokes every open invitation for the email, on an end and on a disabling alike.
- 2026-12-20: the rule holds only for a user who has not signed in, as INV-23 says (open question 1, confirmed).
- 2026-12-20: `INVITATION_REVOKED` keeps no details; the contract does not change (open question 2, variant "а").
- 2026-12-20: the owner asked for a `reviewer` round on the changed requirements, run in parallel with the red tests.
- 2026-12-20: INV-23 approved before the review: "Подтверждаю, одобряю INV-23, запускай тесты".
- 2026-12-20: review findings: "Да, исправляй все семь, без строки про INV-2" (fix all seven; no Known limitations line about an administrator's INV-2 invitation at the moment of an end).
- 2026-12-20: INV-23 with the review fixes approved: "Одобряю INV-23. дальше иди по процессу без привычных промежудочных остановок до финала. коммить по процессу. останавливайся с вопросом ко мне только если обнаружена проблема с требованиями, типа неоднозначной трактовки, или появилась неразрешимая проблема с окружением".
- 2026-12-20: no scenario for the limit to users who have not signed in (review minor 3): "это какая-то экзотика. в реальном использовании приглашения студентов должны проходить всецело через координаторов, а не администраторов".

## Handover

- Waiting for: the owner starts `/pr`.
- To read: this brief; the commit on the branch.
- Documents changed:
  - added `docs/plans/close-invitation-on-end.md` (this brief);
  - changed `docs/requirements/invitations.md`: INV-23 added (6 scenarios); INV-1, INV-6 and INV-22 point to it;
  - changed `docs/requirements/audit.md`: AUD-7, `INVITATION_REVOKED` also written by an end or a disabling, with that person as the actor;
  - changed `docs/requirements/enrollments.md`: ENR-18 points to INV-23; Known limitations: the line about the open invitation removed, the line about a wrong email now says the end revokes the invitation;
  - changed `docs/requirements/user-administration.md`: USR-4 points to INV-23.
- State: requirements, tests and code committed in one commit. Code review: minor 1 and 2 fixed, minor 3 left by the owner's decision. Verification: backend `Tests run: 1109, Failures: 0, Errors: 0, Skipped: 0`, BUILD SUCCESS; docs check, requirements tests and trace pass. No guide passage added. The roadmap item Next #2 still holds both parts: at stage 7 its closing part is removed and the rest (correcting the email and the name) stays for `feature/correct-new-student`.
- Open questions: none.
- On approval: `/pr`.
- On remarks: `/change`.

## Agents

| Agent | Model | Id |
|---|---|---|
| test-engineer (T2) | inherited | aebac47cfde601f58 |
| reviewer (requirements, owner's request) | inherited | ad33eddf694be29ca |
| reviewer (code) | inherited | afdbb4e365c574ada |
| backend-dev (T3) | inherited | af4c4b2abac29949a |
| verifier | inherited | a2d7d854e0861aba8 |
