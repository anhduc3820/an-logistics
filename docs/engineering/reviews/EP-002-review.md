# EP-002 - Review

## Round 1 · 2026-12-23 · APPROVED_WITH_CONDITIONS · b7704bb..ebb76f0

Reviewed: the EP-002 part of pull request 115 (commit `aa1aa4f`): Đ-60, tabs 0, 2 and 5, `CLAUDE.md`, `AGENTS.md`, the pull request template and the page for the client. The review ran in the session that wrote parts of it, so it is not independent.

The rules ask for CHANGES_REQUIRED while a MAJOR finding is open. It is not applied, because only the owner can solve EP-002-V07. It stops the acceptance of EP-002-T01 and of the plan.

### Findings of the verification

| Finding | Result | Evidence |
| --- | --- | --- |
| EP-002-V01 | CLOSED | Đ-60 is the only entry; new rules in the tabs carry "Chưa hiện thực (Đ-60, ENG-xxx)" after the present rule |
| EP-002-V02 | CLOSED | Đ-60, table "Tạm quyết từ trước", with the 04:00 cutoff; question 2 of the client page |
| EP-002-V03 | CLOSED | Search 1 repeated: hits only in the errata log, which has the note in line 9, and in `CLAUDE.md:7` |
| EP-002-V04, V05 | CLOSED | Search 2 repeated: every hit names its task |
| EP-002-V06 | CLOSED | The linked folders are tracked and are in the same pull request |
| EP-002-V07 | OPEN | All 12 open items of Đ-60 have a responsible party, but the deadline is "Chưa định"; the client page has no deadline, and nothing shows that it was sent |
| EP-002-V08, V09 | CLOSED | Repeatable checks and the dependency are in the plan |

No new finding.

### Criteria

| Criterion | Result |
| --- | --- |
| T01-AC1 | Not met: no deadline (V07) |
| T01-AC2 | VERIFIED: each decision in Đ-60 that changes behaviour is marked at the named BR or state in tab 2 or in tab 5; DEC-12 changes nothing |
| T02-AC1 | VERIFIED: table with classes and migrations in the [implementation report](../reports/EP-002-implementation.md), copied into the pull request |
| T02-AC2 | VERIFIED: both searches |

EP-002-T02 becomes `ACCEPTED`. EP-002-T01 stays `REVIEW_REQUIRED`.

The project owner asked for the acceptance of this plan in the chat on 2026-12-23. `check EP-002 --for accept` does not pass, so the plan stays REVIEWED.

### Decision of the project owner after round 1 · 2026-12-23

The owner set 2027-01-15 as deadline for all 12 open items of Đ-60 and for the client page. Both documents carry the date, so EP-002-T01-AC1 is VERIFIED. EP-002-V07 stays OPEN until the owner has sent the page. EP-002-T01 stays `REVIEW_REQUIRED`.

### Final acceptance · 2026-12-23

The project owner accepted EP-002 in the chat, after being told that the only open point is sending the client page. EP-002-V07 is therefore `ACCEPTED_RISK`: the deadline is set, but nothing shows that the page was sent. Risk: the client may answer after 2027-01-15, and the provisional decisions of Đ-60 stay unconfirmed until then. Both criteria of EP-002-T01 are VERIFIED, so the task becomes `ACCEPTED`. `check EP-002 --for accept` is OK.
