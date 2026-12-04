# Data model: profile, modules, contracts, mortgage

Status: **version 3 is switched on in both clients; version 4 (see below) adds price history, home facts and events.**
The rest of this paragraph describes how version 3 was introduced. Format was first **defined in state version 3 and implemented in the shared code and the web app, switched off**
together with the heating format (`HEATING_V3` in `public/index.html`, `heatingV3Enabled` in `StateRepository`).
Only the web onboarding / module settings screen uses `profile.housing` and `modules` so far (behind the same flag). Real accounts keep writing version 2 until the flag is switched on in both clients.

Why inside version 3: version 3 (heating) has not been released to any real account. Putting everything planned
for the next screens into it means clients are switched over once, and one `upgrade_required` lock-out, instead of
one per feature. Fields added after the release will need their own version.

## New keys (all optional; absent in version 2)

```json
{
  "v": 3,
  "profile":   { "housing": "", "showHouse": false },
  "modules":   ["power", "water", "heating", "rent", "nk"],
  "contracts": [ { "id": "c1", "target": "power", "provider": "", "tariff": "", "start": "2025-04-01",
                   "end": "2027-03-31", "noticeDays": 42, "autoRenew": true, "remindDays": [28, 7], "note": "" } ],
  "mortgage":  { "lender": "", "principal": 0, "balance": 0, "balanceDate": "", "rate": 0, "monthly": 0,
                 "payDay": 0, "start": "", "fixedUntil": "", "end": "" }
}
```

- **`profile.housing`**: `""` not chosen yet, `"none"` the person does not track housing expenses (meters only),
  `"rent"`, `"own"` (no payments) or `"mortgage"`.
  **`showHouse`**: draw the house on the summary screen (off by default).
- **`modules`**: ids of the modules switched on: `power`, `water`, `heating` (every heating source), `rent`, `nk`.
  Absent = the person has not chosen yet, which shows onboarding. A module that is switched off is hidden;
  its data stays. Where a person has chosen only oil, `modules` is `["heating"]`.
- **`contracts`**: `target` is a module id or `"mortgage"` (end of the fixed interest period). The reminder
  deadline is `end` minus `noticeDays`; reminders go out `remindDays` days before it.
- **`mortgage`**: every figure is typed in by the person; nothing is calculated in the first version.
  A full calculator (repayment plan, special repayments) can be added later without changing these fields.

## Migration when the format is switched on

Existing accounts must see the same screens as before:
- `modules` is derived from data: a module counts when it holds data (readings or a tariff for power and water,
  oil entries or any heating source for heating, payments or a monthly amount for rent and Nebenkosten).
  Nothing in use yet (new account) leaves `modules` absent.
- `profile.housing` becomes `"rent"` when there are rent payments or a monthly rent; otherwise it stays `""`.
- `contracts` starts empty; `mortgage` stays absent.

The rules are the same in `mobile/shared/.../model/HeatingMigration.kt` (`derivedModules`, `toWire`) and
`public/index.html` (`derivedModules`, `migrateProfile`), with the same test vectors in
`ProfileModulesTest.kt` and `tools/test_web_migration.mjs`.

## Wire formats

- Version 2: exactly what the web app wrote before; none of `heating`, `profile`, `modules`, `contracts`,
  `mortgage`.
- Version 3: `oil` stays and `heating` mirrors it (see `docs/heating-plan.md`), plus the keys above.
- Lists are merged by the offline merge (`StateMerge.kt` / `mergeState`) like the other lists: items added on
  either side are kept, removed items stay removed.

## Version 4: price history, home facts, events

Version 3 is released and the Android model drops unknown keys when it saves, so these fields have their own number:
the worker answers `upgrade_required` to a client that could not keep them. No D1 migration is needed (the state is
one JSON document) and the worker code is unchanged.

```json
{
  "v": 4,
  "meters":  { "power": { "tariffs":   [ { "d": "2000-01-01", "price": 30, "base": 96 },
                                        { "d": "2027-01-01", "price": 34, "base": 96 } ],
                          "abschlags": [ { "d": "2000-01-01", "eur": 45 } ] } },
  "profile": { "areaM2": 85, "persons": 2, "hotWaterFromHeating": true, "plz": "50667" },
  "events":  [ { "id": "e1", "d": "2026-12-04", "target": "power", "label": "New fridge" } ]
}
```

- **`tariffs`, `abschlags`** (power, water and heating sources of the meter engine): an entry applies from `d` until
  the next one; the first also applies before its date. Without a list, `price`, `base` and `abs` apply to all time,
  so existing data calculates as before. Those three single fields hold the values in force when last saved.
  A list starts on the first change of an existing value; `2000-01-01` stands for "from the beginning".
  Oil, pellets and allocators already have dated costs (fill-ups, deliveries, statements).
- **`profile.areaM2`, `persons`, `hotWaterFromHeating`, `plz`**: optional, absent = not told.
- **`events`**: `target` is a module id, or `""` for the whole home.
- `profile` facts and `events` are stored and kept by both clients; no screen edits them yet.

## Not in this slice

The onboarding and module settings screen exists in the web app only, behind the same flag (`setupView` in
`public/index.html`); the Android screens come next. Not done: contracts and mortgage screens,
households (shared access), the offline operation log and `POST /api/sync`, push tokens and server-side
reminders. The client-side merge
already protects offline records, so `/api/sync` waits until shared households need it.
