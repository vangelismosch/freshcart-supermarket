# SM-018 · Checkout: turn a cart into an order and reduce stock

| Field | Value |
|---|---|
| **Task ID** | SM-018 |
| **Type** | Feature |
| **Title** | Stock levels, `orders` / `order_items` tables, and an all-or-nothing checkout |
| **Estimated difficulty** | ●●●●○ (4/5) |
| **Builds on** | SM-011 (planned order tables), SM-015, SM-017 |

## User story

As a **member**, I want **to check out my cart and pick it up at a store of my choice**, so that **I get my groceries — and the shop knows exactly what was sold at which price**.

## Acceptance criteria

**Schema — `V6__orders_and_stock.sql`**
- [ ] `products.stock_quantity` — integer, required, default 0, never negative (CHECK).
- [ ] `orders`: `id`, `user_id` (FK), `store_id` (FK → stores), `status` (`PLACED` for now; CHECK), `placed_at`, `subtotal`, `discount_total`, `total` (`NUMERIC(12,2)`).
- [ ] `order_items`: `id`, `order_id` (FK, cascade), `product_id` (FK, restrict), **snapshots** `product_name`, `unit_price`, `discount_percent`, `final_unit_price`, plus `quantity`, `line_total`.
- [ ] Indexes on all FK columns.

**Stock management**
- [ ] `PUT /api/v1/products/{id}/stock` `{ "quantity": 120 }` sets stock (≥ 0) → 200 with the product. Product responses include `stockQuantity`.

**Checkout** — `POST /api/v1/users/{userId}/checkout` `{ "storeId": 2 }`
- [ ] Success → **201** with the order: `id`, `placedAt`, `store { id, name }`, `items[]` (snapshot fields), `subtotal`, `discountTotal`, `total`. *(No Location header yet — the order endpoints arrive in SM-031.)*
- [ ] On success: order + lines saved, **each product's stock reduced** by the ordered quantity, **cart emptied**.
- [ ] Prices are computed with `PriceCalculator` at checkout time (member prices) and **copied** into the order lines; later price changes don't change old orders.
- [ ] Failures (nothing at all must change in the DB):
  - empty cart → **422**;
  - unknown store → **400**;
  - a product became inactive → **422** naming the product;
  - not enough stock for any line → **422** e.g. "Not enough stock for Fresh Milk 1L: requested 5, available 3".
- [ ] Tests prove the **rollback**: after a failed checkout, stock, cart and orders are unchanged.
- [ ] CI green.

---

## Lesson

### 1. Transactions: all or nothing (ACID)

| Letter | Meaning | Here |
|---|---|---|
| **A**tomicity | all statements succeed or none | order saved **and** stock reduced **and** cart emptied |
| **C**onsistency | constraints always hold | stock never negative |
| **I**solation | concurrent transactions don't see each other's half-done work | (more in Sprint 4) |
| **D**urability | committed = stored, even after a crash | |

With `@Transactional` on the service method, Spring opens a transaction, runs your code, and **commits** at the end — or **rolls back** if an exception escapes.

### 2. Rollback rules (a classic trap)

By default Spring rolls back on **unchecked** exceptions (`RuntimeException`, `Error`) — **not** on checked exceptions. Your domain exceptions extend `RuntimeException`, so you're fine. If you ever throw a checked exception, use `@Transactional(rollbackFor = Exception.class)`.

### 3. The self-invocation trap

`@Transactional` works through a **proxy** wrapped around your bean:

```
Controller ──▶ [ Proxy: begin tx ] ──▶ YourService.checkout() ──▶ [ Proxy: commit/rollback ]
```

If a method calls **another method of the same class** (`this.doCheckout()`), the call doesn't pass through the proxy — an annotation on the inner method is ignored. Put `@Transactional` on the **public method that the controller calls**.

### 4. Snapshots: why order lines copy data

An order is a historical **record**. If a manager renames "Fresh Milk 1L" next week or raises its price, last week's receipt must not change. So `order_items` stores the name and prices **as they were at checkout**, and keeps the `product_id` only for linking/reporting.

### 5. Validate everything first, then change things

A clean checkout flow:
```
1. load cart (+ items, products)         read
2. check: not empty, store exists        read
3. for each line: active? enough stock?  read   ← collect ALL problems, or fail on first — decide
4. price each line                       compute
5. create order + lines                  write
6. reduce stock                          write
7. clear cart                            write
```
Even with the transaction as a safety net, validating before writing keeps the logic readable.

### Worked example (library: borrowing several books at once)

```java
@Transactional
public LoanReceipt borrowAll(Long memberId, List<Long> bookIds) {
    Member member = members.findById(memberId).orElseThrow(() -> new NotFoundException("Member " + memberId));
    List<Book> wanted = books.findAllById(bookIds);

    for (Book b : wanted) {
        if (b.getCopiesAvailable() < 1) {
            throw new BusinessRuleException("No copies left of " + b.getTitle());   // → rollback
        }
    }

    Loan loan = loans.save(Loan.of(member, wanted, clock.instant()));   // snapshot titles inside
    wanted.forEach(Book::lendOneCopy);                                  // dirty checking → UPDATEs
    return LoanReceipt.from(loan);
}
```

Test the rollback:
```java
@Test
void failedBorrowChangesNothing() {
    // given: book A has 1 copy, book B has 0 copies
    assertThatThrownBy(() -> service.borrowAll(memberId, List.of(bookA, bookB)))
        .isInstanceOf(BusinessRuleException.class);

    assertThat(books.findById(bookA).orElseThrow().getCopiesAvailable()).isEqualTo(1);
    assertThat(loans.count()).isEqualTo(loansBefore);
}
```

⚠️ If the **test** class is `@Transactional`, the service call joins the test's transaction, and a "rollback" inside it marks the whole test transaction rollback-only. That can make rollback tests confusing. For rollback tests, consider **not** annotating that test class with `@Transactional` and cleaning up yourself (e.g. `@AfterEach` delete, or unique test data). Discuss what you chose in the PR.

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| Stock reduced even though checkout failed | The method isn't transactional (self-invocation, private method, or annotation on the wrong class). |
| `UnexpectedRollbackException: Transaction silently rolled back because it has been marked as rollback-only` | An exception happened inside a nested call in the same transaction and you **caught** it in an outer method. Don't swallow exceptions inside transactions. |
| Old orders show new product names | You read `orderItem.getProduct().getName()` instead of the snapshot column. |
| `check constraint "products_stock_quantity_check" is violated` → 500 | Stock went below 0 — your own check didn't run first. The DB saved you; return 422 before that happens. |
| Order totals differ from the cart totals shown a second earlier | Different pricing code paths. Reuse the cart's pricing. |

---

## Step-by-step guide (short)

1. Branch `feature/SM-018-checkout`.
2. Write V6. Update the ERD in `docs/erd.md` (orders tables are now real).
3. Stock endpoint + tests.
4. `Order`/`OrderItem` entities (Order is the aggregate root, like Cart).
5. Checkout service following the flow in the lesson. Write the happy-path integration test, then one test per failure, each asserting **nothing changed**.
6. **SQL practice (`docs/sql-practice/SM-018.sql`):** after a few test checkouts in your dev DB, write: (a) every order with its owner's email, store name and total; (b) total units sold per product; (c) the 3 most recent orders with their number of lines.
7. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — order totals</summary>

Same definitions as the cart in SM-017. If you build the order from the same priced lines the cart uses, the numbers can't disagree.
</details>

<details>
<summary>Hint 2 — clearing the cart</summary>

With `orphanRemoval = true`, clearing the cart's item list inside the transaction deletes the rows. Do you delete the cart row itself or keep an empty cart? Either is fine — decide and document.
</details>

<details>
<summary>Hint 3 — reducing stock</summary>

Give `Product` a behaviour method (e.g. `removeStock(int qty)`) that refuses to go below zero, just like the cart protects its own rules.
</details>

## Definition of done

Migration, stock endpoint, checkout, happy-path + rollback tests, SQL practice — merged via PR. CI green.

## Self-check before opening the PR

- [ ] A failed checkout changes **nothing** (proven by tests).
- [ ] Order lines are snapshots.
- [ ] `@Transactional` is on the public method the controller calls.
- [ ] I didn't swallow exceptions inside the transaction.
