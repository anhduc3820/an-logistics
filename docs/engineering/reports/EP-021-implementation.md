# Implementation report · EP-021 - Map pin for one-off addresses

## Batch 1 · 2026-12-26 · EP-021-T01

The point editor moved from `OrderFormPage.tsx` to `OrderPointsEditor.tsx`, and the three field components that both use to `OrderFormFields.tsx`. The page has 456 lines instead of 713. The queries for parties and locations moved with the editor. Both new files are in the coverage list.

`orderPoints.test.tsx` was written first and run on the old form: it adds, edits and removes points and compares the whole request body. It passes unchanged after the split.

### Next task

EP-021-T02 (map pin), blocked by DEC-21.
