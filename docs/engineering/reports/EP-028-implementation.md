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

## Batch 2 · 2026-12-26 · EP-028-T04 (second half), T02 (groups two and three)

| Task | What changed |
| --- | --- |
| T04 | Limit of the owner: 600 KB for the admin app. Locations, fleet map, settlement and both report pages load when they are opened (`router.tsx`). First load 845 to 516 KB. CI fails above the limit |
| T02 | `TripStopStore` holds stops and tasks; `TripStore` has 805 lines instead of 1,240. `OrderContentStore` holds points and items, `OrderSearchStore` search, export and the waiting list; `OrderStore` has 406 lines instead of 893 |

Notes for the review:

- **T04:** `PageLoadStates.tsx` shows a loading state after one second and an error with a reload button. When a page file is missing after a release, the router reloads the page once by itself. The error component is the default of the router, so it now also replaces the English default text for errors while a page is drawn.
- **T04:** the step in `pr.yml` got `shell: bash`; without it `tee` would hide the exit code.
- **T02:** compared token by token with the old files: nothing is missing except `private` on shared helpers, and nothing is new except the frames of the three classes. SQL is unchanged.
- **T02:** `applyStopFieldCorrection` stays in `TripStore`. It also raises the version of the trip, and moving it would have changed more than the place of the code.
- **T02:** the row records `StopRow`, `TaskRow`, `OrderPointRow` and `OrderItemRow` stay where they were, to keep the change small.
- **Tests:** they changed only in how they get the class and in which mock they stub or verify. No assertion was removed.
- **Deviation:** the plan wants each group just before the next change in that place, one per PR. The owner asked on 2026-12-26 to finish the open work now; each group has its own commit.

### Still open

- **T01:** waits for the load test (EP-009-T04).
