# EP-002 - Implementation

## Batch 1 · 2026-12-22 · T01, T02 · not committed

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-002-T01 | `docs/dinh-chinh-dac-ta.md` (Đ-60 and index row), `docs/02-nghiep-vu.md` (state SKIPPED, BR-06, 08, 13, 22, 23, 24, 27, 29), `docs/05-ung-dung-tai-xe.md` (`TRIP_COMPLETED`, `SOS_RAISED`), `EP-002-client-confirmation.md` | Search 2: 11 marks, all with a task |
| EP-002-T02 | `CLAUDE.md`, `AGENTS.md`, `.github/pull_request_template.md`, tabs 0, 2, 5, errata log, driver release runbook, comment in `driver-trip-execution.spec.ts` | Search 1: only history left. Prettier: passed. `pnpm verify`: exit 0, 202 tests |

### Statements about unbuilt features, checked against the code (T02-AC1, copy into the PR)

| Statement | Result | Evidence |
| --- | --- | --- |
| Tracking page `/t/{code}` | Built | `GetTrackingPageUseCase`, `V202612151100__notification_create_tracking_and_outbound.sql` |
| Recurring orders (Đ-49) | Built | `GenerateRecurringOrdersJob`, `V202612151000__ordering_create_recurring_orders.sql` |
| Business-day cutoff, WeChat channel (Đ-48) | Built | `V202612141200__reporting_business_date_cutoff.sql`, `V202612141000__ordering_add_wechat_channel.sql` |
| Shift hours report | Built | `ShiftHoursReportUseCase`, `V202612161200__reporting_create_shift_view.sql` |
| Pallet return, BR-33 (Đ-50) | Built | `TaskProofPolicy`, `V202612161010__dispatch_stop_tasks_add_pallets.sql` |
| Photo retention per customer (Đ-51) | Built | `ProofObjectRetentionJob`, `V202612161110__execution_create_proof_purges.sql` |
| Web Push, APNs on the server, email, Vietmap geocoding | Built, not run on staging | `WebPushSender`, `ApnsPushSender`, `SesEmailSender`, `VietmapGeocodingProvider` |
| Real GPS adapter | Not built | `tracking/infrastructure` holds only `SimulatedPositionProvider` |
| Zalo ZNS | Not built | Only a comment in `OutboundMessageSender` |
| iOS shell | Not built | `mobile/` holds only `android/` |
| Misa AMIS export | Not built | No match in the backend or the admin app |
| Branch scope for orders and trips | Not built | Đ-46 point 4 postpones it; ENG-701 |
| `ops/monthly-report` | Not built | `ops/` holds `audit`, `perf`, `restore-check`, `seed` |

Deviations from the plan:

- DEC-05 and DEC-09 are written at BR-23 and BR-08, which the plan did not list. BR-04, BR-05 and BR-28 needed no change: no decision contradicts them.
- `docs/05-ung-dung-tai-xe.md:163` called BR-33 unbuilt as well. The verification missed it; corrected in T02.
- `CLAUDE.md` named `ops/monthly-report`, which does not exist; corrected.
- The PR template also got the question whether `CLAUDE.md` and the tabs are still true.
- `README.md` needed no change beyond the owner's own edits.

Open issues:

- V07: the owner sets the deadlines in Đ-60 and in the client page, and sends the page.
- V06: `docs/engineering/`, `docs/improvement-plan/`, `docs/project-audit/` and `.claude/` are still untracked. Merge them before or with the guidance.
- `ops/monthly-report` is specified in tabs 8 and 9, but has no task in the backlog.
- `docs/improvement-plan/00-overview.md` still says that each task adds its own Đ entry. Đ-60 replaces this; the source was not edited.

Next task: none. Next: `/review-plan EP-002`.
