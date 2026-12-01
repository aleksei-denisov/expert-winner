# Heating: plan for supporting more than oil

Status: **phases 1–3 implemented, oil unchanged.** Phases 4–6 not started. Written to be used for the Android work and, later, for updating the
web app by hand. Region: Germany (Brennwert, Abschlag, Nebenkosten, Heizkostenverteiler).

## 1. Decisions taken

| # | Question | Decision |
|---|---|---|
| 1 | Heating types in version 1 | Oil (exists), natural gas, pellets, heat pump, district heating (Fernwärme), plus "other (manual meter)". Wood, coal, liquid gas (LPG) and direct electric come after. |
| 2 | One source or several | **Several optional sources** (for example gas plus a wood stove). One source is enough to start. |
| 3 | Web app | The user updates the web app by hand from this document, after the Android side. |
| 4 | Sensors | **Radiator allocators (Heizkostenverteiler)** are the first sensor-like source. |
| 5 | Region | Germany only. |

## 2. Heating types and measuring methods

Each source is of one *type*, and each type uses one of four *engines*.

| Type | Engine | You enter | Consumption comes from |
|---|---|---|---|
| Heating oil | `tank` | Dipstick cm and fill-ups (l, €) | Level drop plus fills (existing `oilCalc`) |
| Natural gas | `meter` | m³ readings | Reading difference, converted to kWh |
| Heat pump | `meter` | Electricity-meter readings, optional heat-meter readings | Electricity used; with heat readings also the efficiency (JAZ) |
| District heating | `meter` | kWh or MWh readings | Reading difference |
| Pellets | `delivery` | Deliveries (kg, €), optional stock check | See section 5.3 |
| Radiator allocators | `units` | Unit counts, yearly statements | Units used times € per unit |
| Other (manual meter) | `meter` | Readings and unit | Reading difference |
| Later: wood, coal | `delivery` | as pellets | as pellets |
| Later: LPG | `tank` | as oil, in l or kg | as oil |
| Later: direct electric | `meter` | readings | reading difference |

The `meter` engine reuses the existing power and water meter model and calculation.

## 3. Data model (state version 3)

```json
{
  "v": 3,
  "meters": { "power": {}, "water": {} },
  "heating": { "sources": [ /* see below */ ] },
  "nk": {},
  "rent": {}
}
```

Fields shared by every source: `id` (string, unique), `type`, `engine`, `name`, `nk` (paid via the landlord's
Nebenkosten), `kwhPerUnit` (energy content of one unit, used for comparing fuels).

**tank** (same fields as the current `oil` object): `tankL` (capacity), `heightCm`, `unit` ("l" or "kg"),
`entries`: a list of `{d, cm}` (dipstick) or `{d, l, eur}` (fill-up).

**meter**: the existing meter fields (`unit`, `price`, `priceUnit`, `base`, `norm`, `abs`, `readings`),
plus `kwhPerUnit` and optional `heat`: `{unit, readings}` for the heat-meter output (heat pump).

**delivery**: `unit` ("kg", "t" or "Rm"), `deliveries`: `{d, amount, eur}`, `checks`: `{d, amount}` (optional stock).

**units**: `readings`: `{d, units}` (sum over all radiators), `statements`: `{d, periodFrom, periodTo, units, eur}`
from the yearly Abrechnung, `unitPrice` (€ per unit; derived from the latest statement, editable).

### Migration from version 2

- v2 has `oil` and no `heating`. If `oil.entries` is non-empty, or the tank size or height was changed, create
  one source `{id:"oil", type:"oil", engine:"tank", ...oil}`. Otherwise `sources` is empty, which means the
  user has not chosen a heating type yet (onboarding is shown).
- The `oil` field is not written any more in v3.
- The Android app and the web app must both read v2 and v3 and write v3.

### Phase 1 as built

- Shared model: `Heating` and `HeatingSource` (tank engine only); `HomeState.heating`.
- `HeatingMigration.kt`: `upgraded()` (v3 oil source wins over a stale `oil` field), `toWire(heatingV3)`.
- `StateRepository(heatingV3Enabled = false)`: off means the v2 format is written exactly as before.
- **Deviation from section 3:** a v3 document still carries the `oil` field next to `heating`, so the web app
  keeps working on v3 documents. `oil` is dropped only once the web app reads `heating`.
- Server: `PUT /api/state` answers **409 `upgrade_required`** when a write would lower `v` or the client's
  `X-State-Schema` is too old (see section 3). The app treats it as "update the app", not as a conflict.
- Tests: `HeatingMigrationTest` (8 cases) and the existing `CalcParityTest` (3 cases) pass.

### Phase 2 as built

- Onboarding (`OnboardingScreen`): "Чем вы отапливаете?", multi-select, or skip. Shown once per device when the
  account has no heating choice and no oil data. Existing oil users are not asked.
- Choice storage: **on the device** (`heating_types` in preferences), not in the account data. Reason: while the
  v2 format is written, an account-level choice would be dropped on the next save. It moves into the account when
  `heatingV3Enabled` is switched on (phase 6).
- Settings > Отопление: the same picker, changes apply at once. In the demo the choice lasts for the session only.
- Tab "Масло" is now "Отопление". With oil chosen it shows the oil screen. Without oil it shows
  `HeatingPlaceholder`, which says the measuring screen comes later and keeps the choice.
- Logging out forgets the device's choice (the next user is asked again).
- Types: oil (ready); gas, pellets, heat pump, district heating, allocators, other (picked, "учёт скоро").
- The sources list in the data model (phase 1) is still not written from the choice; that comes with phase 3.

### Phase 3 as built

- Calculations (`shared/calc/HeatingCalc.kt`): meter engine via `meterCalc` plus `energyKwh`; `jaz`;
  `deliveryCalc` (without checks: burned = earlier delivery; with checks: stock balance between checks);
  `unitsCalc` with `unitPriceFrom` (latest statement, € ÷ units). The € per kg of pellets is the price of the
  fuel actually burned.
- Test vectors pinned in `HeatingCalcTest` (units 306.00 € at 3.913/day; pellets 361 days, 8.31 kg/day, 0.26 €/kg;
  JAZ 3.8; gas 100 m³ → 1050 kWh; stock-check case 2800 kg in 31 days).
- Screens (`ui/HeatingSources.kt`), each with its own colour set and visual: gas (pressure dial), district
  heating (flowing pipe), heat pump (JAZ ring, plus optional heat-meter readings), pellets (silo, deliveries,
  stock checks), allocators (radiator fins, yearly statement), other (odometer).
- The Отопление tab is `HeatingRouter`: one chosen type shows its screen; several show a chip row to switch.
- Demo account carries sample data for every type.
- Real accounts: new-source entries are **disabled** until `heatingV3Enabled` is on (the screen says so). They are
  not written in the v2 format, so nothing is saved silently and then lost.
- Not yet: per-radiator allocator readings (v1 sums all radiators), wood/coal/LPG/direct electric screens.

### Server and rollout safety

- Rejecting a lower `v` is **not enough**. An old Android app reads v3, keeps `v: 3` (a declared field), drops
  `heating` (unknown) and fills `oil` with defaults; its next save passes a `v` check and erases the sources.
- So each client sends `X-State-Schema: <n>` on `PUT /api/state`: the highest version it can save without
  losing data. No header means 2.
- The worker answers HTTP 409 `{"error":"upgrade_required","rev":…,"v":<stored v>}` if `data.v` is lower than
  the stored `v`, the schema is lower than the stored `v`, or `data.v` is higher than the schema.
  Old clients treat any 409 as "changed on another device": they reload and overwrite nothing.
- Before the first write that raises `v`, the worker copies the old state to the `snapshots` table
  (`migrations/0002_snapshots.sql`, never cleaned up). The daily backup is not enough, because every save of
  the same day overwrites it. Without the table the upgrade fails and the old state stays.
- A client sends `X-State-Schema: 3` only once its model keeps all of `heating`, including unknown source
  types and fields.
- The Android debug build currently talks to the **production** server. Until the web app is updated, real
  accounts must keep writing v2. Plan: a switch `heatingV3Enabled` (default **off**). While off, real accounts
  behave as today (oil only, v2). The demo account is in-memory and always uses v3, so every new heating type
  can be tried there without touching real data. Turn the switch on only after the web app is updated and deployed.

## 4. Onboarding and interface

- **First run (no sources):** "Чем вы отапливаете?" with cards: Масло, Газ, Пеллеты, Тепловой насос,
  Центральное отопление (Fernwärme), Счётчики на радиаторах, Другое, Пропустить. Multiple choices allowed.
  Then a short setup per source with defaults (tank size and height; kWh per m³; tariff; first reading).
- **Existing oil users:** no question; they keep their oil source.
- **Settings > Отопление:** add, rename, remove sources; change `kwhPerUnit`.
- **Navigation:** the "Масло" tab becomes "Отопление". With more than one source, a switch at the top of the
  screen (like Аренда / Nebenkosten) selects the source. The colour stays rust (the design system keeps one
  colour per category); the deep link `#oil` stays.
- **Hero by type:** tank gauge for tank (with the existing animation); odometer for gas and district heating;
  silo gauge for pellets; efficiency dial for a heat pump with heat readings; unit counter for allocators.
- **House (Дом):** the heating floor is the sum of all sources' monthly cost.
- **Comparison figure:** "cost per kWh of heat" for each source, so years and fuels can be compared.
- **Demo account:** a picker to switch the demo between heating types.

## 5. Calculations

All defaults below are editable and meant to be checked against the user's own bill. Estimates are labelled as
estimates in the interface.

### 5.1 Energy content defaults (`kwhPerUnit`)

| Fuel | Default |
|---|---|
| Heating oil | 10.0 kWh per l |
| Natural gas | 10.5 kWh per m³ (take Brennwert × Zustandszahl from the bill) |
| Pellets | 4.8 kWh per kg |
| LPG (later) | 6.6 kWh per l |
| Wood, beech (later) | about 1,900 kWh per Rm |
| Heat pump JAZ (typical) | 3 to 4 (air), 4 to 5 (ground) |
| Boiler efficiency (heat from fuel) | 0.90 |

### 5.2 Tank and meter engines

- **tank:** unchanged from `oilCalc`, with `unit` and `kwhPerUnit` added. Price per unit is the last fill-up price.
- **meter:** unchanged from `meterCalc`. Energy is `usage × kwhPerUnit`. Cost is `usage × price`, plus the base
  price share, by the same rule `meterCalc` already uses.
- **Heat pump efficiency (JAZ):** `heat delivered / electricity used` over the same period, only when both
  readings exist.

### 5.3 Delivery engine (pellets)

- With stock checks: the same logic as the tank (level at the start plus deliveries minus level at the end).
- Without checks: consumption between two deliveries is estimated as the **earlier delivery's amount**,
  assuming the store was refilled to the same level each time. Price is the weighted average over deliveries.
- The last, still open period is shown as "so far", not extrapolated.

### 5.4 Units engine (radiator allocators)

- Units have no physical meaning, so the **only reliable conversion to euros is the price per unit from the
  yearly statement**: `unitPrice = consumption cost / total building units`. Until a statement exists, cost
  is shown as "units only".
- Between two readings, units are spread evenly per day (same rule as the meters).
- Forecast for the year: if a previous full period exists, scale its remaining curve to the units used so far;
  otherwise extend linearly.
- Optional: the heating share of the Nebenkosten prepayment, to predict the Nachzahlung or refund.

### 5.5 Later sensor-style estimates

- Burner hours × nozzle flow (oil, pellet screw), with the factor corrected after each fill-up.
- Degree-days: fit consumption against outdoor temperature for forecasts and fair year-to-year comparison.
- Automatic import (Home Assistant, CSV). All values are entered by hand at first.

## 6. Test vectors (the web port must produce the same numbers)

| Engine | Input | Expected |
|---|---|---|
| units | Readings 2025-10-01 = 120, 2026-01-01 = 480; unitPrice 0.85 | used 360 units over 92 days = 3.913 per day; cost 306.00 € |
| delivery (no checks) | Deliveries 2024-10-05: 3,000 kg for 780 €; 2025-10-01: 3,200 kg | period 361 days; consumption 3,000 kg = 8.31 kg per day; cost 780 € at 0.26 €/kg |
| heat pump | Electricity difference 3,000 kWh; heat-meter difference 11,400 kWh | JAZ 3.8 |
| tank | Existing oil fixtures | unchanged results |
| migration | v2 with oil entries | one `oil` source with identical entries; no data lost |
| migration | v2 with default empty oil | `sources` empty |

Gas and district heating vectors are taken from `meterCalc` output once the unit conversion is added.

## 7. Android work (files)

- **shared/model:** `State.kt` gets `Heating`, `HeatingSource` and the four engine payloads; version-2 reader.
- **shared/calc:** generalise `OilCalc.kt`; add `DeliveryCalc.kt`, `UnitsCalc.kt`, `HeatingSummary.kt`;
  `SummaryCalc.kt` sums all sources for the heating floor.
- **shared/repo:** v2/v3 migration, the `heatingV3Enabled` switch, a write guard.
- **androidApp:** `AppModel` (selected source, onboarding state, actions per engine); a heating screen that
  replaces the oil screen; an onboarding screen; heating section in Settings; demo picker; heroes per type.
- **Tests:** Kotlin unit tests with the vectors above; migration tests.

## 8. Web app update (for later, by hand)

Places in `public/index.html` that deal with oil (approximate lines; they move):

- `oilCalc` (~301): generalise as in 5.2; add the delivery and units engines.
- `oilView` (~404) and `oilBind` (~549): replace with a heating view that works per source, with the source switch.
- Nebenkosten tracking (~492) and the monthly summary (~579): sum all sources.
- State loading: add the v2 to v3 migration (section 3) and write v3.
- Make sure unknown fields are kept when saving (do not rebuild the state object field by field).
- Then regenerate fixtures with `node tools/make_fixtures.mjs` and extend the Kotlin parity tests.
- Worker `src/index.js`: add the "reject lower `v`" guard. Deploy the worker, web app and Android build together,
  then turn on `heatingV3Enabled` in the Android app.
- README: describe the new heating types and the onboarding.

## 9. Phases

1. **Foundation:** model, migration, switch, guard, tests. Oil behaves as before. *Done when:* existing tests pass
   and migration tests pass.
2. **Onboarding and settings:** type picker, dynamic labels, demo picker.
3. **Meter and delivery engines:** gas, heat pump (with JAZ), district heating, other, pellets.
4. **Allocators (units engine):** readings, statements, price per unit, forecast.
5. **Polish:** per-type heroes and animation, comparison figure, README.
6. **Web update and release:** done by you with section 8; then switch on `heatingV3Enabled`.

## 10. Open items

- Per-radiator readings for allocators (v1 sums all radiators).
- Wood, coal, LPG and direct electric (the engines already exist).
- Degree-day comparison and automatic import.
