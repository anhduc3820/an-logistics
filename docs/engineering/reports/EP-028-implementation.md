# Implementation report · EP-028 - Performance and maintainability after measurement

## Batch 1 · 2026-12-26 · EP-028-T04 (first half), T03, T02 (first group)

| Task | What changed |
| --- | --- |
| T04 | `infra/ci/first-load-size.mjs` prints the gzip size of the JS and CSS that `index.html` loads at once; a step in `pr.yml` writes it to the job summary. No limit yet |
| T03 | Eight dialogs and drawers moved to their own files, and the vehicle form schema to `vehicleForm.ts`. `DriversPage.tsx` has 232 lines instead of 704, `VehiclesPage.tsx` 287 instead of 777 |
| T02 | The assignment history and the check for busy vehicles and drivers moved from `TripStore` to `TripAssignmentStore` (1,350 to 1,240 lines) |

Notes for the review:

- **T03:** `fleetDialogs.test.tsx` was written first and run on the old pages. It covers every moved dialog and the warning about open trips from EP-018-T03. The dialogs fill their form when they open, in an effect, instead of in the click handler of the page.
- **T02:** compared line by line: apart from `TripRow` being written as `TripStore.TripRow`, every removed line is in the new class. Three existing tests changed, only in how they get the class: `DriverStopActionsPalletTest`, `FailedPickupReleaseTest`, `PlanningRaceIT`.
- **Deviation:** the plan asks for one page per PR. The owner chose one PR per plan (2026-12-25), so each task has its own commit instead.

### Still open

- **T02:** stops and tasks, then `OrderStore`. The plan wants one group at a time, just before the next change in that place.
- **T04, second half:** loading pages on demand needs the size limit of the owner (EP-028-V02).
- **T01:** waits for the load test (EP-009-T04).
