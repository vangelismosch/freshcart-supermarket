# SM-035 · 🐞 Bug: Monthly report doesn't match the stores' own numbers

| Field | Value |
|---|---|
| **Task ID** | SM-035 |
| **Type** | Bug |
| **Title** | Sales reports include/miss orders around the start and end of the requested period |
| **Severity** | Major — finance uses these reports for monthly closing |
| **Estimated difficulty** | ●●●○○ (3/5) |
| **Builds on** | SM-019, SM-020 |
| **Reported by** | Finance (Maria, Athens HQ) |

## User story

As a **finance manager**, I want **report periods to contain exactly the orders placed on those days**, so that **FreshCart's numbers match the stores' tills and our books**.

## Bug report

**Summary**
For March 2026, the sales-by-category report (`from=2026-03-01&to=2026-03-31`) doesn't match the till system. When finance compared order by order:
- some orders placed **late in the evening of 31 March** are **missing**;
- some orders placed **in the first hours of 1 April** are **included**;
- February shows the same kind of difference at both ends of the month.

They also tried single days: `from=2026-03-15&to=2026-03-15` returns **noticeably lower** numbers than the till for that day (sometimes even an empty list).

**Expected** *(finance's definition)*
"A day" in every report means a **calendar day in Greece** (we're a Greek chain; all stores are in Greece). The period `from`–`to` includes **every order placed from the start of `from` until the end of `to`, Athens local time**.

**Actual**
Differences at the period boundaries, as above. Middle-of-month orders always match.

**Additional info**
- Reports for other date ranges show the same pattern at their first and last day.
- Finance noticed the difference at the end of March was a bit different from the one at the end of February. ("Wasn't there a clock change in March?")

## Acceptance criteria (for the fix)

- [ ] Root cause(s) in the PR — there may be **more than one**.
- [ ] Regression tests with **boundary fixtures**: orders placed just before/after midnight Athens time at the start and end of a period; a single-day report; and a period that includes the **daylight-saving change** (last Sunday of March 2026 = 29 March, when Greek clocks jump from 03:00 to 04:00).
- [ ] All report endpoints (SM-019 and SM-020) behave consistently — the date-to-time conversion lives in **one** place.
- [ ] Any business-specific setting your fix relies on is **configuration** (a `@ConfigurationProperties` value), not a constant hard-coded in several places.
- [ ] CI green.

---

## Lesson: boundary value analysis & reconciliation

### 1. Boundary value analysis

Bugs love edges. For any range, test **just inside**, **exactly on**, and **just outside** each boundary — not only a value in the middle.

```
           from                                   to
  ─────────|━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━|─────────
       ✗   ✓                                      ✓   ✗
   just    exactly                          last     just
   before  at start                         moment   after
```

For dates and times, also think about: different time zones, daylight-saving changes, month/year ends, leap years, single-day ranges.

### 2. Reconciliation

When two systems disagree, compare them **record by record**, not just totals: export both lists, join them on an id or timestamp, and look at what's in one but not the other. The pattern of the differences ("only near midnight") usually points straight at the cause.

### 3. Time types refresher (from SM-011)

`Instant` / `TIMESTAMPTZ` = a moment on the global timeline. `LocalDate` = a calendar date **without** a place. `ZonedDateTime` = a moment **as seen in a specific place**. Know which of these each variable in your code really is.

## Investigation guide

1. Build a small fixture with orders at, e.g., 31 March 21:30Z, 31 March 22:30Z, 31 March 23:30Z, 1 April 00:30Z… Convert each to Athens local time by hand (watch out — Athens is UTC+3 after 29 March).
2. Call the report and compare with what finance expects.
3. Find where the request's dates become the query's parameters. Write down exactly which instants are used as start and end.

## Hints

<details>
<summary>Hint 1</summary>

Look at the actual SQL parameter values (bind logging, or a debugger) for `from=2026-03-15&to=2026-03-15`. What instants are they?
</details>

<details>
<summary>Hint 2</summary>

Ask two separate questions: (a) is the **end** of the range calculated right? (b) **whose** midnight is used?
</details>

<details>
<summary>Hint 3</summary>

`LocalDate.atStartOfDay(ZoneId)` handles DST correctly — and a half-open range `[start of from, start of the day after to)` avoids "end of day" precision problems entirely.
</details>

## Definition of done

Fix + boundary/DST regression tests + config property merged via PR. CI green.

## Self-check before opening the PR

- [ ] My fixtures include orders on both sides of both boundaries.
- [ ] The DST case is tested.
- [ ] One place converts report dates to instants.
