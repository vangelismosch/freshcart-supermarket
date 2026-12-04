# SM-036 · 🐞 Bug: A member could open another member's order

| Field | Value |
|---|---|
| **Task ID** | SM-036 |
| **Type** | Bug |
| **Title** | Order details of one member visible to a different logged-in member |
| **Severity** | 🔴 Critical — security / personal data (GDPR) |
| **Estimated difficulty** | ●●●○○ (3/5) |
| **Builds on** | SM-026, SM-027, SM-031 |
| **Reported by** | Customer support (escalated by the Data Protection Officer) |

## User story

As a **member**, I want **my orders to be visible only to me (and authorised staff)**, so that **my shopping habits and pickup store stay private**.

## Bug report

**Summary**
A member (Eleni) shared a link to one of her orders with her brother so he could pick it up. He opened it in the FreshCart web view **while logged in as himself** and could see the full order: items, prices, pickup store and time.

**Steps to reproduce**
1. Log in as member A, check out, note the order id from the response / Location header.
2. Log in as member B (different account).
3. Request A's order with B's token.

**Expected**
B must not see A's order. The response must not reveal whether an order with that id exists.

**Actual**
B sees A's order (HTTP 200).

**Additional info**
- The DPO asks: "Is this the only place? Please check the whole API for the same kind of problem."
- Order ids are sequential numbers, so guessing other ids is trivial.

## Acceptance criteria (for the fix)

- [ ] **Don't discuss details in public channels** (pretend this repo is public: keep the PR description factual and minimal until merged).
- [ ] Root cause in the PR, and the name of this **vulnerability class**.
- [ ] Regression tests: B gets the agreed status for A's order; A still gets 200; an unknown id gives the **same** response as someone else's id.
- [ ] **Audit:** a table in the PR listing **every** endpoint that takes an id in the path or body, whether it's affected, and why/why not.
- [ ] Your SM-027 access matrix gains rows (or a separate test) for **object-level** access, not just role-level.
- [ ] CI green.

---

## Lesson: handling security bugs

### 1. Priorities change

Security bugs jump the queue. Typical rules in companies:
- Fix fast; keep the fix small and focused.
- Limit who knows the details until it's fixed (no public issue text with an exploit recipe).
- Think about the **whole class** of bug, not just the one instance reported.
- Afterwards: can we see in logs whether it was **exploited**? (Who requested which ids?)

### 2. Tests that assert the *absence* of access

Most tests check that things work. Security regression tests check that things **don't** work for the wrong person — and they must be kept forever.

```java
// library example: a reader must not see another reader's reservation
@Test
void readerCannotSeeSomeoneElsesReservation() throws Exception {
    long reservationOfAnna = createReservationAs(anna);
    mockMvc.perform(get("/api/v1/me/reservations/{id}", reservationOfAnna).with(tokenOf(ben)))
           .andExpect(status().isNotFound());
}
```

### 3. 403 or 404?

- **403**: "it exists, but you can't have it" → reveals existence.
- **404**: "nothing here for you" → doesn't reveal whether the id exists. Usually preferred for user-owned resources.

Decide, document, and be consistent.

## Investigation guide

1. Reproduce with two Postman environments (or two tokens).
2. Find the code path for the endpoint. How does it decide **which** order to return?
3. Audit all endpoints (list them from your SM-027 CSV).

## Hints

<details>
<summary>Hint 1</summary>

Being authenticated and having the right role answers "*may this kind of user call this endpoint?*". What question is **not** being asked?
</details>

<details>
<summary>Hint 2</summary>

Re-read the IDOR section in SM-026.
</details>

## Definition of done

Fix + regression tests + endpoint audit merged via PR. CI green.

## Self-check before opening the PR

- [ ] Unknown id and someone else's id give identical responses.
- [ ] I checked every endpoint with an id, not only orders.
- [ ] My tests use two **real** different users.
