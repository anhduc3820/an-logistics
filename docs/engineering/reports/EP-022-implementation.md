# Implementation report · EP-022 - Visible integrations, event replay and separate migrations

## Batch 1 · 2026-12-25 · EP-022-T02, EP-022-T01 · branch `feat/ENG-506-event-replay`

| Task | Files changed | Tests |
| --- | --- | --- |
| EP-022-T02 | `shared/application/{FailedEventStore,ListFailedEventsUseCase,ReplayFailedEventUseCase,EventRepublisher}.java`, `shared/web/FailedEventController.java`, `docs/runbooks/deploy.md`, `docs/04-api-su-kien.md`, `api/openapi.yaml` | `FailedEventUseCasesTest`, `EventOutboxIT` (2 new) |
| EP-022-T01 | `notification/application/{IntegrationView,ListIntegrationsUseCase}.java`, `notification/web/IntegrationController.java`, `OutboundMessageStore.java`, admin `IntegrationsCard.tsx`, `SettingsPage.tsx`, `infra/bin/smoke.sh` | `ListIntegrationsUseCaseTest`, `settingsAudit.test.tsx`, `smoke.test.sh` |

### Deviations

- Times of the last success and error exist for email only. No table records the outcome of a push message, and the plan adds none.
- A fake adapter counts as `OFF`, because nothing leaves the system.
- The code of T02 was written before its tests; the tests were not seen failing first.
- Web push only: the state of APNs (iOS shell, not built) is not listed.

### Open issues

- An event whose listener method was renamed, while its class still exists, is shown as replayable. The library then finds no listener.
- The smoke account of an environment needs `settings.manage` to print the states; without it the script says so and goes on.

### Next task

EP-022-T03, blocked by EP-009-T02.
