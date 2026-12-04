# SM-034 · 🐞 Bug: More units sold than we had in stock (flash sale)

| Field | Value |
|---|---|
| **Task ID** | SM-034 |
| **Type** | Bug |
| **Title** | Orders exceeded available stock during the olive oil flash sale |
| **Severity** | Critical — customers paid for goods we can't deliver |
| **Estimated difficulty** | ●●●●● (5/5) |
| **Builds on** | SM-018, SM-026, SM-033 |
| **Reported by** | Warehouse lead + Store operations |

## User story

As the **shop owner**, I want **FreshCart to never sell more units than we have**, so that **every paid order can be fulfilled**.

## Bug report

**Summary**
Last Saturday 10:00–10:05 we ran a flash sale: **"Extra Virgin Olive Oil 1L"** at 40% off, members only, **stock set to 50** right before. The product page showed stock 0 by 10:03. The warehouse received orders for **57** units. Seven customers had to be refunded.

**Steps to reproduce**
Not reproducible by clicking through the app — one checkout at a time always behaves correctly (QA tried: with stock 3, ordering 2 + 2 gives a correct "Not enough stock" on the second order).

**Expected**
The total quantity in orders for a product never exceeds the stock that was available. Customers who come too late get the "Not enough stock" message.

**Actual**
During the sale: sum of ordered units = 57, stock set at start = 50, stock now = 0. No errors in the logs.

**Additional info**
- ~900 members had the push notification; most opened the app within the first minute.
- Normal days: no complaints.

## Acceptance criteria (for the fix)

- [ ] **Impact analysis first:** a SQL query (in `docs/incidents/SM-034.sql`) that, for a given product and time window, compares units ordered vs. stock available, and lists the orders placed after stock would have run out. Run it on a reproduction in your perf/dev DB.
- [ ] Root cause in the PR, including why single-user testing couldn't find it.
- [ ] A regression test: e.g. stock 5, **20 members check out 1 unit each at the same moment** → exactly 5 succeed (201), 15 get 422, final stock 0, sum of ordered units = 5. Run it 10× in a row without failures.
- [ ] Mixed quantities too: stock 10, parallel orders of 3, 3, 3, 3 → at most 3 succeed and stock never goes below 0.
- [ ] A short **postmortem** in `docs/incidents/SM-034-postmortem.md` (template below).
- [ ] CI green.

---

## Lesson: incidents, data forensics and postmortems

### 1. In an incident: stop the bleeding, then understand

Order of work: (1) limit damage (e.g. disable the sale), (2) measure impact with data, (3) find root cause, (4) fix + regression test, (5) postmortem. Developers often jump straight to (4) — resist that.

### 2. Forensic SQL

Questions to answer with queries: *How many orders? Which ones? In what order did they commit? Which ones were "too late"?* Window functions (SM-020) are perfect for "running total of units by time":

```sql
-- library example: running total of reservations per book over time
SELECT r.id, r.reserved_at, r.copies,
       SUM(r.copies) OVER (PARTITION BY r.book_id ORDER BY r.reserved_at, r.id) AS running_total
FROM reservations r
WHERE r.book_id = :bookId AND r.reserved_at BETWEEN :start AND :end
ORDER BY r.reserved_at, r.id;
```

### 3. Root cause analysis: the "5 Whys"

Keep asking *why* until you reach something you can change in process or design, not just one line of code:
> Why were 57 sold? → Why did several checkouts see enough stock? → Why …? → …

### 4. Postmortem template (blameless)

```markdown
# Incident: <title>
## Summary            (2–3 sentences)
## Impact             (customers, money, duration — with numbers from your SQL)
## Timeline           (times, what happened, who noticed)
## Root cause         (technical, plain language)
## What went well / what went badly
## Action items       (owner, ticket id)
```
"Blameless" = we analyse the system and process, not "who messed up".

## Investigation guide

1. Re-create the scenario in a test (you built the parallel-request harness in SM-033).
2. Run it and confirm you can oversell.
3. Read the checkout code imagining **many** requests at once. What does each read, decide and write?
4. Research how PostgreSQL and JPA let concurrent transactions safely update the same row. Pick a strategy; compare with at least one alternative in the PR.

## Hints

<details>
<summary>Hint 1</summary>

QA's single-user test passes. The sale had hundreds of users within seconds. What's fundamentally different?
</details>

<details>
<summary>Hint 2</summary>

Between the moment a checkout **reads** the stock and the moment it **writes** the new stock, what can other transactions do to that same row?
</details>

<details>
<summary>Hint 3</summary>

Keywords to research (pick what fits): *lost update*, *optimistic locking* (`@Version`), *pessimistic locking* (`SELECT … FOR UPDATE` / `@Lock`), *conditional update* (`UPDATE … WHERE stock >= ?` and check the affected row count). Think about deadlocks if an order contains several products.
</details>

## Definition of done

Impact SQL, fix, regression tests, postmortem merged via PR. CI green.

## Self-check before opening the PR

- [ ] My regression test oversold **before** the fix.
- [ ] Multi-product orders can't deadlock (or I explained how I prevent it).
- [ ] The postmortem has numbers, a timeline and action items.
