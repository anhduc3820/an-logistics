# Implementation report · EP-021 - Map pin for one-off addresses

## Batch 1 · 2026-12-26 · EP-021-T01

The point editor moved from `OrderFormPage.tsx` to `OrderPointsEditor.tsx`, and the three field components that both use to `OrderFormFields.tsx`. The page has 456 lines instead of 713. The queries for parties and locations moved with the editor. Both new files are in the coverage list.

`orderPoints.test.tsx` was written first and run on the old form: it adds, edits and removes points and compares the whole request body. It passes unchanged after the split.

## Batch 2 · 2026-12-26 · EP-021-T02

A point without a catalogue location has the button "Đặt ghim trên bản đồ" (`PointPin.tsx`). The dialog (`PointPinDialog.tsx`) searches with `GET /api/v1/geocode`, shows the map with a pin that can be moved, and has two number fields. The result goes to `lat` and `lng` of the form; the request and the server did not change. `LocationMapPicker` moved out of `LocationsPage.tsx`, and `useLocationMap` draws the geofence only when it gets a radius.

- The default centre of the map is never saved: the save button waits for a chosen position.
- A failed map or search leaves the number fields and the order form usable. The map is loaded on demand inside an error boundary.
- A changed address after pinning shows a reminder; the pin is not removed silently.
- Specification: tab 6 and Đ-75.

Not proven: search quality with the Vietmap key and the look of the published tiles (DEC-21), and whether the provider's terms allow storing a position that was picked from the results without moving the pin.
