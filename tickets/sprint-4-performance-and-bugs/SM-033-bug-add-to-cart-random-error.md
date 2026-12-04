# SM-033 · 🐞 Bug: "Something went wrong" when adding to cart (sometimes)

| Field | Value |
|---|---|
| **Task ID** | SM-033 |
| **Type** | Bug |
| **Title** | Adding a product to the cart occasionally fails with a server error |
| **Severity** | Major — members abandon carts; ~2–3% of add-to-cart taps on mobile |
| **Estimated difficulty** | ●●●●○ (4/5) |
| **Builds on** | SM-015, SM-026 |
| **Reported by** | Customer support (ticket #4471, #4480, #4502) |

## User story

As a **member**, I want **"Add to cart" to work every time I tap it**, so that **I don't lose trust in the app or my items**.

## Bug report

**Summary**
Several members report a red "Something went wrong" toast after tapping **Add to cart**. When they refresh, the product is usually in the cart anyway — but sometimes with a lower quantity than they expected.

**Steps to reproduce**
Support can't reproduce it reliably on Wi-Fi. Quotes from tickets:
- #4471: "I was on the train with bad signal. Tapped Add, nothing happened, tapped again → error. Cart shows 1 yoghurt, I wanted 2."
- #4480: "Brand-new account. The very first thing I added gave me an error. Second try worked."
- #4502: "Happened twice today, both times I tapped quickly twice."

**Expected**
Every add-to-cart request succeeds (or fails with a clear 4xx business message, e.g. product unavailable). Two adds of the same product result in the sum of both quantities.

**Actual**
Occasionally **HTTP 500**. The mobile team confirms the app sometimes sends the same request twice within ~100 ms on flaky networks (their retry logic) or on fast double taps.

**Additional info**
- Frequency seems higher for new members.
- No errors seen for `PUT` (change quantity) or `DELETE`.

## Acceptance criteria (for the fix)

- [ ] Root cause explained in the PR ("Root cause" section), including **why** it's intermittent.
- [ ] A **regression test** that reliably reproduces the failure before the fix (not "sometimes").
- [ ] After the fix: parallel adds of the same product never produce a 5xx, and the final quantity equals the **sum** of the successful adds (respecting the 99 limit → 422 if exceeded).
- [ ] The first-ever add for a brand-new member is also safe under parallel requests.
- [ ] No new 5xx under the regression test run 20 times in a row (`@RepeatedTest` or a loop).
- [ ] CI green.

---

## Lesson: reproducing intermittent bugs

### 1. Find the real error behind a 500

Your SM-010 handler logs every unexpected exception with its stack trace. The client only sees "An unexpected error occurred" — **the log has the truth**. Search the log around the time of the failing request and read the **first** `Caused by:`. (In Sprint 5 you'll add request IDs to make this easier.)

### 2. "It happens sometimes" = some condition you haven't controlled yet

Ask: what's different between the failing and the working case? Network? Timing? Data (new vs existing user)? Order of operations? The reporters gave you strong clues — list them.

### 3. Tools to fire requests in parallel

From the shell:
```bash
# macOS / Git Bash: 10 parallel requests
for i in $(seq 1 10); do
  curl -s -o /dev/null -w "%{http_code}\n" -X POST "$URL" \
       -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" -d "$BODY" &
done; wait
```
```powershell
# PowerShell 7
1..10 | ForEach-Object -Parallel {
  (Invoke-WebRequest -Method Post -Uri $using:URL -Headers @{Authorization="Bearer $using:TOKEN"} `
     -ContentType 'application/json' -Body $using:BODY -SkipHttpErrorCheck).StatusCode
}
```

From a test (library example — many readers reserving at the same moment):
```java
int threads = 8;
ExecutorService pool = Executors.newFixedThreadPool(threads);
CountDownLatch start = new CountDownLatch(1);
List<Future<Integer>> results = new ArrayList<>();

for (int i = 0; i < threads; i++) {
    results.add(pool.submit(() -> {
        start.await();                       // all threads wait here…
        return reserveOverHttp(bookId);      // …then fire at the same moment
    }));
}
start.countDown();                           // go!
List<Integer> statuses = new ArrayList<>();
for (Future<Integer> f : results) statuses.add(f.get(10, TimeUnit.SECONDS));
pool.shutdown();

assertThat(statuses).doesNotContain(500);
```
A test like this needs **real** concurrent requests and **real** transactions: use the RANDOM_PORT + `RestClient` setup from SM-028 (MockMvc + `@Transactional` tests share one transaction and hide this class of problem).

## Investigation guide

1. Reproduce with the parallel shell loop against your local app. Count the 500s.
2. Read the log for one failing request. Write down the exception and the SQL state code if any.
3. Write the failing regression test.
4. Think about **all** places in the add-to-cart flow where two simultaneous requests could step on each other.
5. Fix, re-run the test many times.

## Hints

<details>
<summary>Hint 1</summary>

The log message for the 500 mentions a database constraint. Which one, and which tables were involved?
</details>

<details>
<summary>Hint 2</summary>

Picture two requests arriving within a few milliseconds. Walk through your service code line by line for **both** at once: what does each one *read*, and what does each one then *write* based on what it read?
</details>

<details>
<summary>Hint 3</summary>

There are several valid fix strategies, each with trade-offs: letting the database resolve the conflict in a single statement (PostgreSQL has `INSERT … ON CONFLICT … DO UPDATE`), catching the specific conflict and retrying, or locking. Compare at least two in your PR.
</details>

## Definition of done

Fix + reliable regression test + "Root cause" + fix-strategy comparison merged via PR. CI green.

## Self-check before opening the PR

- [ ] My regression test failed **every time** before the fix.
- [ ] I handled both the "same product twice" and the "brand-new member" cases.
- [ ] I didn't fix it by catching *all* exceptions and hiding them.
