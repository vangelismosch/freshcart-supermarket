# SM-027 · Security tests: the full access matrix

| Field | Value |
|---|---|
| **Task ID** | SM-027 |
| **Type** | Test |
| **Title** | One data-driven test that checks every endpoint × role combination, plus token edge cases |
| **Estimated difficulty** | ●●●○○ (3/5) |
| **Builds on** | SM-025, SM-026 |

## User story

As the **team**, we want **an automated check of who can access what**, so that **a future refactor can't silently open an endpoint to the wrong people**.

## Acceptance criteria

- [ ] A CSV file `src/test/resources/security/access-matrix.csv` lists rows of `method, path, role, expectedStatus` where role ∈ `ANONYMOUS`, `MEMBER`, `MANAGER`. It covers **every endpoint** in the API (one row per endpoint × role → about 3× your endpoint count).
- [ ] One `@ParameterizedTest` with `@CsvFileSource` runs all rows through MockMvc with the real security config.
- [ ] The test only checks **access** (is it 401/403 or "got through"?). For "allowed" rows, accept any status that isn't 401/403 (e.g. 200, 201, 204, 400, 404 — business errors are fine, they prove the request reached the controller). Document this rule in the test.
- [ ] A separate test class covers token edge cases: missing `Authorization` header, `Bearer` with garbage, valid signature but expired, valid but wrong issuer, valid but **no `roles` claim** (→ authenticated but 403 on role-protected endpoints).
- [ ] A test fails if a **new endpoint** is added but not listed in the CSV (see hint 3 — this is the "stretch" part; if you can't make it work, explain your attempt in the PR).
- [ ] CI green.

---

## Lesson

### 1. Test data from files

```java
@ParameterizedTest(name = "{0} {1} as {2} → {3}")
@CsvFileSource(resources = "/security/library-matrix.csv", numLinesToSkip = 1)
void accessMatrix(String method, String path, String role, String expected) throws Exception { ... }
```

```csv
method,path,role,expected
GET,/api/v1/books,ANONYMOUS,ALLOWED
POST,/api/v1/books,ANONYMOUS,401
POST,/api/v1/books,READER,403
POST,/api/v1/books,LIBRARIAN,ALLOWED
```

Easy to read, easy to review, easy to extend.

### 2. Faking authentication in MockMvc

`spring-security-test` offers request post-processors:

```java
// a JWT-authenticated request without creating a real token
mockMvc.perform(get("/api/v1/me/loans")
        .with(jwt()
            .jwt(j -> j.subject("7").claim("roles", List.of("READER")))
            .authorities(new SimpleGrantedAuthority("ROLE_READER"))))
       .andExpect(status().isOk());
```

- `jwt()` **skips** the decoder and signature check — perfect for authorization tests, useless for testing tokens themselves (use real tokens from your `TokenService` for that).
- Pass `.authorities(...)` explicitly — otherwise the post-processor derives default `SCOPE_` authorities.
- `@WithMockUser(roles = "READER")` creates a username/password-style authentication, which won't work with `@AuthenticationPrincipal Jwt`. Prefer `jwt()` in a JWT API.

### 3. Building requests dynamically

`MockMvcRequestBuilders.request(HttpMethod.valueOf(method), path)` creates a request for any method. For `POST`/`PUT`, send a minimal JSON body (`{}`) and `Content-Type: application/json`: validation may fail with 400 — that still proves access was granted.

Path variables in the CSV: use a placeholder like `/api/v1/products/1` with an id that may not exist — 404 is "allowed" for access purposes.

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| Allowed rows return 403 | Missing `.authorities(...)` in `jwt()`, or CSRF still on for POST. |
| Every row returns 401 | You used `@WebMvcTest` without your security config, so Boot's default lock-down is used. Use `@SpringBootTest` + `@AutoConfigureMockMvc`, or `@Import` the config. |
| CSV first line treated as data | `numLinesToSkip = 1` missing. |

---

## Step-by-step guide (short)

1. Branch `test/SM-027-security-matrix`.
2. List all endpoints (look at your controllers — or temporarily enable `logging.level.org.springframework.web: trace` and read the mappings at startup).
3. Write the CSV, then the parameterized test.
4. Token edge-case tests with real tokens.
5. Stretch: completeness check.
6. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — mapping role strings to post-processors</summary>

A small `switch` that returns `RequestPostProcessor`: `ANONYMOUS` → `anonymous()`, `MEMBER`/`MANAGER` → `jwt()…`.
</details>

<details>
<summary>Hint 2 — "allowed" assertion</summary>

`assertThat(result.getResponse().getStatus()).isNotIn(401, 403)`.
</details>

<details>
<summary>Hint 3 — detecting unlisted endpoints</summary>

Spring registers all endpoints in the `RequestMappingHandlerMapping` bean; `getHandlerMethods()` gives you a map of mapping info → method. Compare its patterns + methods with the CSV.
</details>

## Definition of done

Matrix CSV + parameterized test + token tests merged via PR. CI green.

## Self-check before opening the PR

- [ ] Every endpoint × every role is in the CSV.
- [ ] I deliberately broke one rule in `SecurityConfig` and the matrix test caught it.
