# SM-028 · End-to-end checkout test and a coverage gate in CI

| Field | Value |
|---|---|
| **Task ID** | SM-028 |
| **Type** | Test |
| **Title** | A real-HTTP end-to-end test of the main shopping journey; CI fails below a coverage threshold |
| **Estimated difficulty** | ●●●○○ (3/5) |
| **Builds on** | SM-021, SM-022, SM-026, SM-027 |

## User story

As the **team**, we want **one test that walks through the most important customer journey over real HTTP**, so that **we know the whole system works together before every merge**.

## Acceptance criteria

- [ ] `CheckoutJourneyE2ETest` uses `@SpringBootTest(webEnvironment = RANDOM_PORT)`, Testcontainers, and a real HTTP client (`RestClient` pointed at `http://localhost:{port}`). **No MockMvc, no mocks.**
- [ ] The journey (each step asserts its response):
  1. a manager (inserted by test SQL) logs in;
  2. creates a category and two products, sets stock (5 and 10), and creates a members-only 10% discount on one product;
  3. a new member registers and logs in;
  4. sees the member price on the discounted product;
  5. adds both products to the cart; GET cart shows the expected totals;
  6. checks out at a store; response totals equal the cart totals;
  7. stock is reduced; the cart is empty;
  8. the manager's sales-by-category report for today includes the sale.
- [ ] The test **cleans up** after itself (it can't rely on transaction rollback — see lesson), or uses unique data so it can run repeatedly.
- [ ] JaCoCo `check` runs in `verify` with a **minimum line coverage** for the whole project (start at what you have minus a little, e.g. 70%; config/main classes may be excluded). CI fails below it.
- [ ] README: a "Testing strategy" section (unit / slice / integration / E2E — what each covers and how to run them).
- [ ] CI green.

---

## Lesson

### 1. Why E2E tests are different

| | MockMvc tests | E2E (RANDOM_PORT) |
|---|---|---|
| Real HTTP server | no (simulated) | **yes** (embedded Tomcat on a random port) |
| Same thread as the test | yes | **no** — requests run on server threads |
| `@Transactional` test rollback | works | **doesn't** — the server commits its own transactions |
| Speed | fast | slower |
| Catches | controller logic | JSON (de)serialisation, filters, real security, config |

Because there's no rollback, E2E tests must create **unique** data (e.g. emails with a UUID) and/or clean up.

### 2. Calling your API with `RestClient`

```java
// library example
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfig.class)
class BorrowJourneyE2ETest {

    @LocalServerPort int port;
    RestClient http;

    @BeforeEach
    void setUp() {
        http = RestClient.builder().baseUrl("http://localhost:" + port).build();
    }

    @Test
    void readerCanBorrowABook() {
        String token = http.post().uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email", "reader@test.local", "password", "correct-horse-battery"))
                .retrieve()
                .body(LoginResponse.class)
                .accessToken();

        ResponseEntity<LoanResponse> loan = http.post().uri("/api/v1/me/loans")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("bookId", 1))
                .retrieve()
                .toEntity(LoanResponse.class);

        assertThat(loan.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }
}
```
`retrieve()` throws on 4xx/5xx by default. To assert an error status, use `.onStatus(...)` or `exchange(...)`. (Spring Framework 7 also offers `RestTestClient` for tests — optional.)

### 3. Flaky tests

A **flaky** test sometimes passes, sometimes fails, with no code change. Usual causes: depending on time (`now()`), on test order, on shared data, on `Thread.sleep`. Flaky tests destroy trust in CI — fix or delete them quickly.

### 4. Coverage gates

A coverage **minimum** stops coverage from slowly sinking. But 100% isn't the goal: a test that executes a line without asserting anything still "covers" it. Use the number as a smoke alarm, and the red lines in the report as a to-do list.

```xml
<!-- jacoco-maven-plugin: add an execution with goal "check" -->
<rules>
  <rule>
    <element>BUNDLE</element>
    <limits>
      <limit>
        <counter>LINE</counter>
        <value>COVEREDRATIO</value>
        <minimum>0.70</minimum>
      </limit>
    </limits>
  </rule>
</rules>
```

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| Second run fails with 409 "email already registered" | E2E data isn't unique / not cleaned up. |
| `HttpClientErrorException$Unauthorized` thrown before your assertion | `retrieve()` throws for 4xx. Use `exchange` / `onStatus` to assert error codes. |
| Report step finds no sales | Print the report response and the order's `placedAt` side by side, then compare them with the range you requested. |
| `Rule violated for bundle …: lines covered ratio is 0.63, but expected minimum is 0.70` | The gate works. Add meaningful tests or (with a reason in the PR) adjust exclusions. |

---

## Step-by-step guide (short)

1. Branch `test/SM-028-e2e-and-coverage`.
2. Test SQL for the manager user (with a known BCrypt hash).
3. Build the journey step by step; run after each step.
4. Add the JaCoCo `check` execution; find your current number; set the gate slightly below.
5. README testing strategy.
6. PR → CI ✔ → merge. 🎉 This closes Sprint 3.

## Hints

<details>
<summary>Hint 1 — reading JSON fields without DTO classes</summary>

`.body(JsonNode.class)` (Jackson 3: `tools.jackson.databind.JsonNode`) or `Map.class` is fine in tests if you don't want to share DTOs.
</details>

## Definition of done

E2E test, coverage gate, README section merged via PR. CI green.

## Self-check before opening the PR

- [ ] The E2E test passes when run twice in a row against the same container.
- [ ] No `Thread.sleep` in tests.
- [ ] I can explain why `@Transactional` rollback doesn't work with RANDOM_PORT.
