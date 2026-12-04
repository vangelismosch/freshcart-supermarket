# SM-032 · 🐞 Bug: "Browse all products" is slow with bigger pages

| Field | Value |
|---|---|
| **Task ID** | SM-032 |
| **Type** | Bug |
| **Title** | Product list/search becomes slow when the page size is large |
| **Severity** | Major — affects every member using the mobile app's "Browse all" screen |
| **Estimated difficulty** | ●●●○○ (3/5) |
| **Builds on** | SM-014, SM-016, SM-029 |
| **Reported by** | Mobile team (via Slack), confirmed by QA on the perf environment |

## User story

As a **member**, I want **the product list to load quickly however many products are shown**, so that **browsing feels instant**.

## Bug report

**Summary**
The mobile app recently switched its "Browse all" screen from `size=20` to `size=100`. Since then the screen takes 1–3 seconds to load. Smaller pages feel fine.

**Steps to reproduce** (perf dataset from SM-029)
1. Start the app against `freshcart_perf`.
2. `curl -s -o /dev/null -w "%{time_total}\n" "http://localhost:8080/api/v1/products?size=10"`
3. Same with `size=50` and `size=100`.

**Expected**
Response time roughly independent of page size within the allowed range (≤ 100) — well under 300 ms.

**Actual (QA's measurements)**

| size | time |
|---|---|
| 10 | ~0.15 s |
| 50 | ~0.9 s |
| 100 | ~1.8 s |

**Additional info from the reporters**
- "It feels like it got worse a few weeks ago — I *think* around the time member prices / discounts were released, but I'm not sure."
- The DBA noticed the database's *queries per second* graph spikes whenever the mobile team runs their test suite, although CPU on the DB host stays low.
- Searching with filters (`q=…`, `categoryId=…`) shows the same pattern.

## Acceptance criteria (for the fix)

- [ ] Root cause identified and explained in the PR under a **"Root cause"** heading (what, where, since which change).
- [ ] A **regression test** that fails before the fix and passes after it (think about *what* to assert so the test is fast and reliable — timing assertions in CI are flaky).
- [ ] `size=100` responds in < 300 ms on the perf dataset; times for 10/50/100 recorded in the PR.
- [ ] API responses are unchanged (same JSON, same prices). Existing tests still pass.
- [ ] CI green.

---

## Lesson: measure, don't guess — and `git bisect`

### 1. A debugging loop for performance bugs

1. **Reproduce** with numbers (you have a table — good).
2. **Observe** what the system does during one request: logs, SQL log, statistics, timings.
3. Form **one** hypothesis, change **one** thing, measure again.
4. Keep notes. The PR's "Root cause" section is built from them.

Useful tools you already know: SQL logging (`org.hibernate.SQL: debug`), Hibernate statistics, `EXPLAIN ANALYZE`, `curl -w`.

### 2. Finding *when* something broke: `git bisect`

If "it used to be fast", Git can find the commit that changed it with a **binary search** over history:

```bash
git bisect start
git bisect bad                 # current commit is slow
git bisect good <old-commit>   # a commit you know was fast (e.g. the merge of SM-014)
# Git checks out a commit halfway in between. Build, run, measure, then tell Git:
git bisect good   # or: git bisect bad
# ...repeat (≈ log2(number of commits) steps)...
# Git prints: "<sha> is the first bad commit"
git bisect reset               # back to where you were
```

You can even automate it: `git bisect run ./scripts/is-it-fast.sh` (exit code 0 = good, 1 = bad).

### 3. Writing a performance regression test without timing

Assertions like "takes < 300 ms" are flaky on CI machines. Instead, assert on something **deterministic** that correlates with the slowness — think about what you observed in step 2 above.

## Investigation guide

1. Reproduce the table yourself.
2. Turn on SQL logging, make **one** request with `size=10`, then one with `size=100`. Compare the logs.
3. Optional: bisect to find the commit that introduced it.
4. Write the failing regression test **before** fixing.
5. Fix, re-measure, update the PR.

## Hints

<details>
<summary>Hint 1</summary>

What is different in the database's work between `size=10` and `size=100`? Not just "more rows" — look at **how many statements** run.
</details>

<details>
<summary>Hint 2</summary>

Look at everything that happens **per product** while building the response. Is any of it talking to the database?
</details>

<details>
<summary>Hint 3</summary>

Could the data needed for all products on the page be fetched **once** for the page, and then looked up in memory? Your `PriceCalculator` doesn't care where its inputs come from.
</details>

## Definition of done

Fix + regression test + "Root cause" section + measurements merged via PR. CI green.

## Self-check before opening the PR

- [ ] My regression test failed before the fix (I saw it red).
- [ ] The test doesn't assert on wall-clock time.
- [ ] Prices in responses are identical before/after.
