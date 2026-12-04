# SM-021 · Unit tests with Mockito and AssertJ

| Field | Value |
|---|---|
| **Task ID** | SM-021 |
| **Type** | Test |
| **Title** | Unit-test the service layer with Mockito; add a JaCoCo coverage report |
| **Estimated difficulty** | ●●○○○ (2/5) |
| **Builds on** | SM-015, SM-016, SM-018 |

## User story

As a **developer**, I want **fast unit tests for our services that don't need a database**, so that **I can change business logic confidently and get feedback in seconds, not minutes**.

## Acceptance criteria

- [ ] `ProductService`, `CartService` and `CheckoutService` each have a unit test class using `@ExtendWith(MockitoExtension.class)` — **no** Spring context, **no** database.
- [ ] Together they cover at least: product create (success, duplicate SKU, unknown category), cart add (new product, inactive product, manager user), checkout (success, empty cart, insufficient stock).
- [ ] At least one test uses `verify(...)` to prove something **was** called (e.g. the order was saved) and one uses `verify(..., never())` to prove something was **not** called (e.g. no save on failure).
- [ ] At least one test uses an **`ArgumentCaptor`** to inspect what was passed to a mock (e.g. the `Order` that was saved has 2 lines and the right total).
- [ ] Assertions use **AssertJ** (`assertThat`, `assertThatThrownBy`), not JUnit's `assertEquals`.
- [ ] Test names describe behaviour, e.g. `checkoutFailsWhenStockIsInsufficient()`.
- [ ] `jacoco-maven-plugin` generates an HTML coverage report on `./mvnw verify` (`target/site/jacoco/index.html`). No minimum yet (that's SM-028).
- [ ] The **whole unit test suite** (these classes) runs in **under 2 seconds**.
- [ ] CI green.

---

## Lesson

### 1. The test pyramid

```
            ▲  few, slow, realistic
           ╱ ╲        E2E (SM-028)
          ╱───╲
         ╱     ╲      Integration: Spring + real DB (SM-022)
        ╱───────╲
       ╱         ╲    Unit: one class, dependencies mocked  ← this ticket
      ╱───────────╲
            many, fast, focused
```

Unit tests answer "is **my logic** right?". Integration tests answer "do the **parts fit together**?". You need both, in roughly this shape.

### 2. Anatomy: Arrange – Act – Assert (a.k.a. given – when – then)

```java
@ExtendWith(MockitoExtension.class)
class LoanServiceTest {

    @Mock BookRepository books;          // fake
    @Mock LoanRepository loans;          // fake
    @Mock Clock clock;                   // you can mock this too — or pass a Clock.fixed(...)

    @InjectMocks LoanService loanService; // real class, built with the mocks above

    @Test
    void borrowingAnUnavailableBookIsRejected() {
        // given (arrange)
        Book book = TestBooks.withCopies(0);
        when(books.findById(7L)).thenReturn(Optional.of(book));

        // when + then (act + assert)
        assertThatThrownBy(() -> loanService.borrow(1L, 7L))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("No copies left");

        verify(loans, never()).save(any());
    }

    @Test
    void borrowingCreatesALoanForThirtyDays() {
        Book book = TestBooks.withCopies(2);
        when(books.findById(7L)).thenReturn(Optional.of(book));
        when(loans.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0)); // return what was saved

        loanService.borrow(1L, 7L);

        ArgumentCaptor<Loan> saved = ArgumentCaptor.forClass(Loan.class);
        verify(loans).save(saved.capture());
        assertThat(saved.getValue().getDays()).isEqualTo(30);
        assertThat(book.getCopiesAvailable()).isEqualTo(1);
    }
}
```

### 3. Mockito cheat-sheet

| Code | Meaning |
|---|---|
| `when(mock.method(args)).thenReturn(value)` | program a return value |
| `.thenThrow(new X())` | program an exception |
| `.thenAnswer(inv -> …)` | compute the return value (e.g. echo the argument) |
| `verify(mock).method(args)` | assert it was called exactly once with those args |
| `verify(mock, never()).method(any())` | assert it was **not** called |
| `any()`, `eq(5L)`, `anyLong()` | argument matchers (if you use one matcher, **all** args need matchers) |
| `ArgumentCaptor` | grab the actual argument to assert on it |

### 4. What (not) to mock

- **Mock:** things at the boundary — repositories, clocks, other services, HTTP clients.
- **Don't mock:** entities, records, value objects, `BigDecimal`, the class under test. Build real ones (a small "test data builder" helper keeps tests short).
- Don't stub things the test doesn't need — Mockito's strict mode fails with `UnnecessaryStubbingException` to keep tests honest.

### 5. AssertJ — readable assertions

```java
assertThat(cart.getItems()).hasSize(2)
                           .extracting(CartItem::getQuantity)
                           .containsExactly(3, 1);
assertThat(total).isEqualByComparingTo("26.41");
assertThat(response.email()).isEqualTo("ana@example.com");
```

### 6. JaCoCo

JaCoCo measures **which lines/branches your tests executed**. The HTML report colours code green (covered), yellow (some branches), red (never run). Red lines in business logic = untested behaviour. Coverage tells you what's **not** tested; it can't tell you whether your assertions are any good.

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| `NullPointerException` inside the service during a test | A dependency isn't a `@Mock`, or `@InjectMocks` couldn't use your constructor. |
| `UnnecessaryStubbingException` | You stubbed a call that the code path never makes. Remove it — or your code doesn't do what you think. |
| `InvalidUseOfMatchersException` | Mixed raw values and matchers: `method(5L, any())` → use `method(eq(5L), any())`. |
| `Wanted but not invoked` | The verified call didn't happen — read the "However, there were other interactions" section below it. |
| Saved entity has `id == null` in a unit test | No DB = no generated ids. Return an entity with an id from `thenAnswer`, or don't depend on ids. |
| JaCoCo report missing | `prepare-agent` execution missing, or you looked before running `verify`. Also make sure the plugin version supports Java 25 (check the JaCoCo changelog). |

---

## Step-by-step guide (short)

1. Branch `test/SM-021-unit-tests`.
2. Add JaCoCo (`prepare-agent` + `report` executions). Run `./mvnw verify`, open the report, find the reddest service. Start there.
3. Write tests per AC. Use a tiny test-data helper (e.g. `TestData.product(...)`).
4. If a service is **hard** to unit test (needs too many mocks, uses `Instant.now()`, does too much), note it in the PR — that's design feedback. Small refactors are welcome.
5. PR → CI ✔ → merge. Paste a screenshot of the coverage summary in the PR.

## Hints

<details>
<summary>Hint 1 — @InjectMocks vs constructing manually</summary>

`new CartService(cartRepo, productRepo, userRepo, priceCalculator)` in a `@BeforeEach` is explicit and also fine. With a real `PriceCalculator` (not a mock!) your tests check real prices.
</details>

<details>
<summary>Hint 2 — testing "unknown category" without a DB</summary>

`when(categories.findById(99L)).thenReturn(Optional.empty())`.
</details>

## Definition of done

Unit tests + JaCoCo report merged via PR. CI green.

## Self-check before opening the PR

- [ ] No `@SpringBootTest` in these test classes.
- [ ] I don't mock entities or the class under test.
- [ ] Each test checks **one** behaviour and its name says which.
