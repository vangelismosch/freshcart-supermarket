# SM-016 · Discounts and the price calculator

| Field | Value |
|---|---|
| **Task ID** | SM-016 |
| **Type** | Feature |
| **Title** | Managers create time-limited discounts; a tested `PriceCalculator` decides the final price |
| **Estimated difficulty** | ●●●○○ (3/5) |
| **Builds on** | SM-011 (discounts table), SM-013, SM-014 |

## User story

As a **store manager**, I want **to put a product or a whole category on sale for a period, optionally for members only**, so that **we can run promotions and reward our members**.

## Acceptance criteria

**Discount management**
- [ ] `POST /api/v1/discounts` → **201**:
  ```json
  { "productId": 3, "categoryId": null, "percentOff": 15.00,
    "startsAt": "2026-03-01T00:00:00Z", "endsAt": "2026-03-08T00:00:00Z", "membersOnly": false }
  ```
  Validation (→ 400 with field errors): exactly one of `productId`/`categoryId`; `0 < percentOff <= 90` with max 2 decimals; `endsAt` after `startsAt`. The last two cross-field rules are implemented as **custom class-level constraint annotations** (see lesson). Unknown product/category id → 400.
- [ ] `GET /api/v1/discounts?activeAt=2026-03-02T12:00:00Z` → paged list of discounts active at that instant (default: now).
- [ ] `DELETE /api/v1/discounts/{id}` → 204 / 404.

**Price calculation** — a class `PriceCalculator` with no database access:
- [ ] Input: base price, the candidate discounts (for the product **and** its category), whether the buyer is a **member**, and the current instant.
- [ ] A discount applies when `startsAt <= now < endsAt`, and `membersOnly` discounts apply only to members.
- [ ] Discounts **don't stack**: the highest `percentOff` wins. On a tie, the product-level discount wins.
- [ ] Final price = `base × (100 − percentOff) / 100`, rounded **HALF_UP** to 2 decimals.
- [ ] Output: a record with `basePrice`, `finalPrice`, `percentOff` (0 if none) and `discountId` (null if none).
- [ ] "Now" comes from an injected `java.time.Clock` bean, never `Instant.now()` directly.
- [ ] `PriceCalculator` has **thorough unit tests** (parameterized), written **before** the implementation (TDD).

**Product responses**
- [ ] Product GET/list/search responses now include `finalPrice` and `discountPercent` as seen by a **guest** (non-member).

- [ ] CI green.

---

## Lesson

### 1. Pure business logic = easy tests

The price rules are the heart of a shop and the place where bugs cost money. Keep that logic in a class that needs **no Spring, no DB, no clock of its own**: pass everything in, get a result out. Then you can test 30 scenarios in 50 ms.

```
  base price ─┐
  discounts ──┤
  isMember ───┼──▶ PriceCalculator.quote(...) ──▶ PriceQuote
  now ────────┘
```

### 2. TDD: red → green → refactor

1. **Red:** write a failing test for the next small behaviour.
2. **Green:** write the simplest code that passes.
3. **Refactor:** clean up with the tests as a safety net.

Start with the simplest case ("no discounts → final = base") and add one rule per cycle.

### 3. Controlling time with `Clock`

`Instant.now()` makes tests depend on when they run. Instead:

```java
@Configuration
class TimeConfig {
    @Bean
    Clock clock() { return Clock.systemUTC(); }
}

// production code
Instant now = clock.instant();

// test code
Clock fixed = Clock.fixed(Instant.parse("2026-03-02T12:00:00Z"), ZoneOffset.UTC);
```

### 4. Custom class-level constraints (cross-field validation)

Field annotations can't compare two fields. A custom constraint can:

```java
// library: a reading challenge must end after it starts
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = EndsAfterStartValidator.class)
public @interface EndsAfterStart {
    String message() default "endsOn must be after startsOn";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}

public class EndsAfterStartValidator implements ConstraintValidator<EndsAfterStart, CreateChallengeRequest> {
    @Override
    public boolean isValid(CreateChallengeRequest r, ConstraintValidatorContext ctx) {
        if (r.startsOn() == null || r.endsOn() == null) return true;   // @NotNull reports nulls
        return r.endsOn().isAfter(r.startsOn());
    }
}

@EndsAfterStart
public record CreateChallengeRequest(@NotNull LocalDate startsOn, @NotNull LocalDate endsOn) {}
```

Class-level errors have no field. To show them under a field name in your `errors` list, either use `ctx.buildConstraintViolationWithTemplate(...).addPropertyNode("endsOn").addConstraintViolation()` (and `ctx.disableDefaultConstraintViolation()`), or handle global errors in your advice. Pick one and be consistent.

Unit-test validators without Spring:
```java
Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
assertThat(validator.validate(request)).isNotEmpty();
```

### 5. BigDecimal rounding basics

```java
new BigDecimal("4.00")
    .multiply(new BigDecimal("100").subtract(new BigDecimal("12.5")))   // 4.00 × 87.5 = 350.000
    .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);            // 3.50
```
- Always pass a **scale and rounding mode** to `divide` — otherwise a result like 1/3 throws `ArithmeticException: Non-terminating decimal expansion`.
- Create BigDecimals from **strings** (`new BigDecimal("0.1")`) or `BigDecimal.valueOf(0.1)`, never `new BigDecimal(0.1)` (that one is `0.1000000000000000055511151231257827…`).
- Compare with `compareTo`, not `equals` (`2.0` and `2.00` are not `equals`!). AssertJ: `isEqualByComparingTo("2.00")`.

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| `ArithmeticException: Non-terminating decimal expansion` | `divide` without scale + rounding mode. |
| Test `expected 2.00 but was 2.0` | Using `isEqualTo` on BigDecimals; use `isEqualByComparingTo`. |
| Discount active one day too long/short | Mixed up `<` and `<=` on the end boundary. The rule is `now < endsAt`. Test the exact boundary instants. |
| Tests pass today, fail tomorrow | `Instant.now()` somewhere instead of the injected `Clock`. |
| Custom constraint never runs | Annotation missing `@Constraint(validatedBy = …)`, or put on the wrong target (`TYPE` for class-level). |

---

## Step-by-step guide (short)

1. Branch `feature/SM-016-discounts`.
2. **Write a test table** before code. In `PriceCalculatorTest`, list scenarios: none; one active; expired; not yet started; exactly at start; exactly at end; members-only for guest/member; two discounts → highest; tie product vs category; rounding cases (e.g. 2.35 at 10% → 2.12; 1.99 at 15% → 1.69).
3. TDD `PriceCalculator` until all green.
4. `Discount` entity, repository (query for candidate discounts of a product+category at an instant), service, controller, custom constraints.
5. Add `finalPrice`/`discountPercent` to product responses.
6. Postman folder "Discounts".
7. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — candidate discount query</summary>

You need discounts where (`product_id = ?` OR `category_id = ?`) AND `starts_at <= now` AND `ends_at > now`. The members-only filter can stay in the calculator (keeps the query simple and the rule testable).
</details>

<details>
<summary>Hint 2 — choosing the best discount</summary>

`stream().filter(applies).max(comparator)` where the comparator compares `percentOff` first and then prefers product-level ones. `Comparator.comparing(...).thenComparing(...)`.
</details>

## Definition of done

Discount API, `PriceCalculator` with TDD tests, validators with tests, product price fields — merged via PR. CI green.

## Self-check before opening the PR

- [ ] I wrote the calculator tests before the calculator.
- [ ] Boundary instants (exactly start, exactly end) are tested.
- [ ] No `Instant.now()` / `LocalDateTime.now()` in business code.
- [ ] No `new BigDecimal(double)`.
