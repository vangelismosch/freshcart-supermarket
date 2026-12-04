# SM-017 · Cart totals with discounts and member prices

| Field | Value |
|---|---|
| **Task ID** | SM-017 |
| **Type** | Feature |
| **Title** | Apply discounts (incl. members-only) to cart lines and show subtotal, savings and total |
| **Estimated difficulty** | ●●●○○ (3/5) |
| **Builds on** | SM-015, SM-016 |

## User story

As a **member**, I want **my cart to show my member prices and how much I'm saving**, so that **I trust the total before I check out — and feel good about being a member**.

## Acceptance criteria

- [ ] Each cart line contains:
  ```json
  { "productId": 3, "name": "Greek Yogurt 500g", "quantity": 3,
    "unitPrice": 2.35, "discountPercent": 10.00, "finalUnitPrice": 2.12, "lineTotal": 6.36 }
  ```
- [ ] The cart contains `subtotal` (Σ `unitPrice × quantity`), `discountTotal` (`subtotal − total`), `total` (Σ `lineTotal`), and `itemCount`.
- [ ] Because cart owners are members, **members-only** discounts apply.
- [ ] **Rounding rule (exact):** `finalUnitPrice` is rounded HALF_UP to 2 decimals **first**; then `lineTotal = finalUnitPrice × quantity` (no further rounding needed). This must match the shelf label price the member sees.
- [ ] The pricing uses your `PriceCalculator` from SM-016 — no second implementation of the rules.
- [ ] These examples are covered by tests and give exactly these numbers:

  | base | discount | qty | finalUnitPrice | lineTotal |
  |---|---|---|---|---|
  | 2.35 | 10% | 3 | 2.12 | 6.36 |
  | 1.99 | 15% | 2 | 1.69 | 3.38 |
  | 0.99 | none | 4 | 0.99 | 3.96 |
  | 10.00 | 33.33% | 1 | 6.67 | 6.67 |
  | 3.45 | 12.5% | 2 | 3.02 | 6.04 |

  A cart with all five lines: `subtotal` 31.89, `total` 26.41, `discountTotal` 5.48.
- [ ] All money values in JSON have exactly 2 decimals (`6.30`, not `6.3`).
- [ ] CI green.

---

## Lesson

### 1. BigDecimal deep dive: scale and precision

- **Scale** = digits after the decimal point. `new BigDecimal("6.3").scale()` is 1; `"6.30"` is 2.
- `multiply` adds scales: `2.12 (scale 2) × 3 (scale 0) = 6.36 (scale 2)`. `1.29 × 2.0` → `2.580` (scale 3).
- `setScale(2, RoundingMode.HALF_UP)` forces 2 decimals — do it at the **boundaries** (when a price is final, before returning it).
- Jackson writes a `BigDecimal` using its scale, so `6.3` appears as `6.3`. Normalise scale in your mapping code if the contract says 2 decimals.

### 2. Rounding modes you should know

| Value | HALF_UP | HALF_EVEN ("banker's") | DOWN |
|---|---|---|---|
| 2.115 | 2.12 | 2.12 | 2.11 |
| 2.125 | 2.13 | 2.12 | 2.12 |
| 2.135 | 2.14 | 2.14 | 2.13 |

Different rules give different cents. That's why the **business** must define the rule and you must write it down and test it.

### 3. Where to round: per unit vs per line

```
Per unit (our rule):   2.35 × 0.90 = 2.115 → 2.12   × 3 = 6.36
Per line:              2.35 × 3 = 7.05 × 0.90 = 6.345 → 6.35
```

Both are "correct maths" — they're different **rules**. Ours matches the price label on the shelf.

### Worked example (library late fees)

Late fee per day is 0.35, members get 12.5% off fees, rounded per day:
```java
BigDecimal perDay = new BigDecimal("0.35")
        .multiply(new BigDecimal("87.5"))
        .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);   // 0.30625 → 0.31
BigDecimal fee = perDay.multiply(BigDecimal.valueOf(days));         // 0.31 × 6 = 1.86
```
Test it with a table of `(days, expectedFee)` using `@CsvSource`.

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| Totals off by 0.01 compared to the AC table | Rounding at the wrong step, a different `RoundingMode`, or a `double` sneaking in somewhere (`BigDecimal.valueOf(price.doubleValue() * 0.9)`). |
| JSON shows `2.580` or `6.3` | Scale not normalised before returning. |
| Members-only discount missing in cart | You passed `isMember = false` (copy-paste from the guest product view?). |
| Pricing logic duplicated in `CartService` | Reuse `PriceCalculator`; one rule, one place. |

---

## Step-by-step guide (short)

1. Branch `feature/SM-017-cart-pricing`.
2. Turn the AC table into a parameterized **unit** test first (calculator + line total).
3. Extend the cart response mapping.
4. Integration test: seed the five products + discounts, add to cart, assert all line values and the three totals.
5. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — where does the "line total" calculation live?</summary>

It's a pure function of `(finalUnitPrice, quantity)`. A tiny method on a record (e.g. `PricedLine`) or on `PriceQuote` keeps it testable.
</details>

<details>
<summary>Hint 2 — loading discounts for the whole cart</summary>

For now it's fine to fetch discounts per line. (We'll revisit performance in Sprint 4 — make it work first.)
</details>

## Definition of done

Pricing in cart + table-driven tests merged via PR. CI green.

## Self-check before opening the PR

- [ ] My tests contain the exact numbers from the AC table.
- [ ] No `double`/`float` in any pricing path.
- [ ] One pricing implementation shared by products and carts.
