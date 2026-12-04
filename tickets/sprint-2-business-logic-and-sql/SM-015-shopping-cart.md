# SM-015 · Shopping cart

| Field | Value |
|---|---|
| **Task ID** | SM-015 |
| **Type** | Feature |
| **Title** | Members can view their cart, add items, change quantities and remove items |
| **Estimated difficulty** | ●●●○○ (3/5) |
| **Builds on** | SM-011 (tables), SM-013 |

> ⚠️ We don't have login yet, so the user id is in the URL for now: `/api/v1/users/{userId}/cart`. In SM-026 this becomes `/api/v1/me/cart`.

## User story

As a **member**, I want **a shopping cart that remembers what I picked and how many**, so that **I can build my order over time and check out when I'm ready**.

## Acceptance criteria

- [ ] `GET /api/v1/users/{userId}/cart` → **200**:
  ```json
  {
    "userId": 7,
    "items": [
      { "productId": 3, "sku": "DAI-MILK-1L", "name": "Fresh Milk 1L",
        "unitPrice": 1.29, "quantity": 2, "lineTotal": 2.58 }
    ],
    "itemCount": 2,
    "subtotal": 2.58
  }
  ```
  A user without a cart gets an empty cart (`items: []`, totals `0.00`) — **and no cart row is created by a GET**.
- [ ] `POST /api/v1/users/{userId}/cart/items` `{ "productId": 3, "quantity": 2 }` → **200** with the updated cart. Creates the cart if needed. If the product is already in the cart, **quantities are added**.
- [ ] `PUT /api/v1/users/{userId}/cart/items/{productId}` `{ "quantity": 5 }` → **200**; sets the quantity. Product not in cart → 404.
- [ ] `DELETE /api/v1/users/{userId}/cart/items/{productId}` → **204**. `DELETE /api/v1/users/{userId}/cart` empties the cart → **204**.
- [ ] Rules (→ status):
  - quantity in a request outside 1–99 → **400** (validation);
  - a line's total quantity would exceed 99 → **422** "Maximum 99 units per product";
  - unknown user → **404**; user is a `MANAGER` → **422** "Only members can have a cart";
  - unknown `productId` in body → **400**; inactive product → **422** "Product … is not available".
- [ ] A new `BusinessRuleException` → **422 Unprocessable Content** is handled by your advice.
- [ ] The cart logic (add / merge / change / remove / limits) lives in the **`Cart` entity**, and is covered by **plain unit tests** (no Spring, no DB) — these run in milliseconds.
- [ ] Integration tests cover the endpoints and the status codes above.
- [ ] Prices are the product's current base price (discounts come in SM-017).
- [ ] CI green.

---

## Lesson

### 1. `@OneToMany` + `@ManyToOne`: a bidirectional relationship

```java
// library: a reading list has entries
@Entity
public class ReadingList {
    @OneToMany(mappedBy = "readingList", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ReadingListEntry> entries = new ArrayList<>();
}

@Entity
public class ReadingListEntry {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reading_list_id")
    private ReadingList readingList;
}
```

- `mappedBy = "readingList"` says: "the FK lives on the **other** side, in the field `readingList`". The child side **owns** the relationship.
- `cascade = ALL`: saving/deleting the list also saves/deletes its entries.
- `orphanRemoval = true`: removing an entry from the Java list **deletes its row**.
- Keep both sides in sync — always add children through a method on the parent that also sets the back-reference.

### 2. Aggregates: one entry point for changes

The **cart and its items are one unit** (an "aggregate"); the `Cart` is the **aggregate root**. Outside code never edits a `CartItem` directly — it asks the cart:

```java
// library
public void addBook(Book book, int priority) {
    findEntry(book.getId()).ifPresentOrElse(
        entry -> entry.raisePriority(priority),
        () -> entries.add(new ReadingListEntry(this, book, priority)));
    if (entries.size() > 50) {
        throw new BusinessRuleException("A reading list can hold at most 50 books");
    }
}
```

The rules ("merge duplicates", "max 99") live in **one place**, and that place is easy to unit test:

```java
class ReadingListTest {
    @Test
    void addingSameBookTwiceKeepsOneEntry() {
        var list = new ReadingList(/* owner */ null);
        var book = new Book("978-1", "Clean Code", BookFormat.PAPERBACK, new BigDecimal("30.00"));

        list.addBook(book, 1);
        list.addBook(book, 2);

        assertThat(list.getEntries()).hasSize(1);
    }
}
```

(Unsaved entities have `id == null`. If your "find existing line" logic compares ids, give test objects ids via a test-only constructor, or compare by object/SKU instead. Think about which is right for you.)

### 3. 400 vs 404 vs 409 vs 422

| Status | Meaning | FreshCart example |
|---|---|---|
| 400 Bad Request | request is malformed / invalid input | quantity = 0; unknown productId in body |
| 404 Not Found | resource **in the URL** doesn't exist | `/users/999/cart` |
| 409 Conflict | conflicts with current state of a resource (often uniqueness) | duplicate SKU |
| 422 Unprocessable Content | well-formed, but breaks a **business rule** | 100th unit of milk, inactive product |

(In Spring Framework 7 the constant is `HttpStatus.UNPROCESSABLE_CONTENT`; older code uses `UNPROCESSABLE_ENTITY`.)

### 4. Entity `equals`/`hashCode` (careful!)

Don't generate `equals`/`hashCode` from all fields, and don't use mutable fields. Simplest safe choice for now: **don't override them** in entities, and look items up by product id in your methods.

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| Removing an item from the list doesn't delete the row | Missing `orphanRemoval = true`. |
| `object references an unsaved transient instance` | New child added without `cascade` on the parent, or the parent itself isn't saved. |
| `cart_items.cart_id` is NULL on insert | You added the item to the list but didn't set `item.cart = this` (back-reference). |
| `duplicate key … uk_cart_items_cart_product` | Your "merge with existing line" didn't find the existing line (compare product **ids**, not entity instances loaded in different ways). |
| GET creates empty carts in the DB | `getOrCreateCart` used in the read path. Reads must not write. |
| `LazyInitializationException` on `item.getProduct().getName()` | Mapping to DTO outside the transaction (again!). |

---

## Step-by-step guide (short)

1. Branch `feature/SM-015-shopping-cart`.
2. Create `User` (read-only for now: id, email, fullName, role enum), `Cart`, `CartItem` entities matching your V4 tables. ✅ App starts (schema validation).
3. **TDD the domain:** write `CartTest` with cases: add new, add same → merged, exceed 99 → exception, change quantity, remove, remove unknown. Implement `Cart` methods until green.
4. Service + controller + DTOs. Introduce `BusinessRuleException` → 422.
5. Integration tests for each endpoint and rule.
6. Postman: add a "Cart" folder using seed users from SM-012.
7. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — computing totals</summary>

Totals are derived data: compute them when building the response (sum of `unitPrice × quantity`) rather than storing them in the DB. `BigDecimal` has no `+` operator: use `reduce(BigDecimal.ZERO, BigDecimal::add)`.
</details>

<details>
<summary>Hint 2 — finding a user's cart</summary>

A derived query on the cart repository: `Optional<Cart> findByUserId(Long userId)`. Spring follows `user.id` for you.
</details>

<details>
<summary>Hint 3 — "only members" check</summary>

Put it where the cart is created, so it can never be bypassed. And remember GET doesn't create carts — what should a manager's GET return? Decide, write it in the PR, test it.
</details>

## Definition of done

Entities, endpoints, unit + integration tests merged via PR. CI green.

## Self-check before opening the PR

- [ ] Cart rules live in `Cart`, not scattered across the service.
- [ ] I have fast unit tests that don't start Spring.
- [ ] GET never writes to the DB.
- [ ] Money totals use `BigDecimal` and have 2 decimals in the JSON.
