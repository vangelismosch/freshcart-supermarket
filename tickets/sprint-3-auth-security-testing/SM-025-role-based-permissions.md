# SM-025 · Role-based permissions for managers and members

| Field | Value |
|---|---|
| **Task ID** | SM-025 |
| **Type** | Feature |
| **Title** | Enforce who can call what (URL rules + method security), with Problem Details for 401 and 403 |
| **Estimated difficulty** | ●●●○○ (3/5) |
| **Builds on** | SM-024 |

## User story

As the **shop owner**, I want **only managers to change products, prices, discounts and see reports, and only members to have carts**, so that **customers can't change prices and managers can't accidentally shop on the wrong account**.

## Acceptance criteria

- [ ] Access matches this matrix (✅ = allowed):

  | Endpoint(s) | Anonymous | MEMBER | MANAGER |
  |---|---|---|---|
  | `GET /api/v1/ping`, `GET /actuator/health` | ✅ | ✅ | ✅ |
  | `POST /api/v1/auth/register`, `POST /api/v1/auth/login` | ✅ | ✅ | ✅ |
  | `GET` products (list/search/one), `GET` categories | ✅ | ✅ | ✅ |
  | `GET /api/v1/products?includeInactive=true` | 403\* | 403 | ✅ |
  | `POST`/`PUT`/`DELETE` products, categories, stock | 401 | 403 | ✅ |
  | everything under `/api/v1/discounts` | 401 | 403 | ✅ |
  | everything under `/api/v1/reports` | 401 | 403 | ✅ |
  | cart & checkout (`/api/v1/users/{id}/…` for now) | 401 | ✅ | 403 |
  | `GET /api/v1/me` | 401 | ✅ | ✅ |

  \* anonymous asking for inactive products gets 403 (not 401) — you decide how, and explain it in the PR. *(Alternatively 401 — but be consistent and document.)*
- [ ] URL-level rules live in the `SecurityFilterChain`. In addition, **report and discount service methods** are protected with `@PreAuthorize("hasRole('MANAGER')")` (defence in depth), with `@EnableMethodSecurity` enabled.
- [ ] 401 and 403 responses are **Problem Details** (`application/problem+json`), and 401 keeps the `WWW-Authenticate: Bearer` header.
- [ ] Tests: at least one test for each **row** of the matrix (full matrix test comes in SM-027).
- [ ] CI green.

---

## Lesson

### 1. Two layers of authorization

```
Request ─▶ [ URL rules in SecurityFilterChain ] ─▶ Controller ─▶ [ @PreAuthorize on service ] ─▶ ...
              coarse, central, easy to review            fine-grained, travels with the code
```

- **URL rules:** one place to see the whole access policy.
- **Method security:** protects the business method no matter which endpoint (or future scheduled job) calls it.

### 2. URL rules with roles

```java
// library example
.authorizeHttpRequests(auth -> auth
    .requestMatchers(HttpMethod.GET, "/api/v1/books/**").permitAll()
    .requestMatchers("/api/v1/admin/**").hasRole("LIBRARIAN")              // checks authority ROLE_LIBRARIAN
    .requestMatchers(HttpMethod.POST, "/api/v1/books/**").hasRole("LIBRARIAN")
    .requestMatchers("/api/v1/loans/**").hasRole("READER")
    .anyRequest().authenticated())
```
`hasRole("X")` checks for the authority `ROLE_X` — that's why SM-024 added the prefix.

### 3. Method security

```java
@Configuration
@EnableMethodSecurity
class MethodSecurityConfig {}

@Service
public class FineReportService {
    @PreAuthorize("hasRole('LIBRARIAN')")
    public List<FineRow> finesPerMonth(YearMonth month) { ... }
}
```
Like `@Transactional`, it works via a proxy: only calls from **another bean** are checked.

### 4. Custom 401/403 bodies

- 401 is produced by an **AuthenticationEntryPoint**; for the resource server the default (`BearerTokenAuthenticationEntryPoint`) sets the `WWW-Authenticate` header.
- 403 is produced by an **AccessDeniedHandler** (and by `@PreAuthorize` failures, which you can also catch in your `@RestControllerAdvice` via `AccessDeniedException` / `AuthorizationDeniedException`).

You can wrap the default entry point: let it set the header, then write a `ProblemDetail` as JSON to the response.

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| Manager gets 403 everywhere | Authorities are `SCOPE_…` or missing `ROLE_` prefix; or you wrote `hasRole("ROLE_MANAGER")` (double prefix). |
| A rule never applies | An earlier, broader matcher matched first. Order matters. |
| `@PreAuthorize` ignored | `@EnableMethodSecurity` missing, or self-invocation. |
| `@PreAuthorize` failure → 500 | Your catch-all `@ExceptionHandler(Exception.class)` caught the access exception. Handle it explicitly (→ 403) before the catch-all. |
| 401 body is empty | Default entry point used; customise it. |

---

## Step-by-step guide (short)

1. Branch `feature/SM-025-permissions`.
2. Write the matrix as a comment block at the top of `SecurityConfig`. Then implement the rules.
3. Method security on reports + discounts services.
4. Entry point / access denied handler with Problem Details.
5. Tests per row (MockMvc + real tokens from your `TokenService`, or `jwt()` post-processor — see SM-027).
6. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — the includeInactive rule</summary>

That's a rule about a **query parameter**, which URL matchers don't see easily. It's cleaner in the service/controller: check the current authentication's authorities and throw `AccessDeniedException` (→ 403).
</details>

<details>
<summary>Hint 2 — keep the WWW-Authenticate header</summary>

Create a `BearerTokenAuthenticationEntryPoint`, call its `commence(...)` first (it sets status + header), then write your JSON body.
</details>

## Definition of done

Rules, method security, error bodies, tests — merged via PR. CI green. The access matrix is in the PR description.

## Self-check before opening the PR

- [ ] Every row of the matrix has at least one test.
- [ ] Manager-only service methods have `@PreAuthorize`.
- [ ] 401 vs 403 are correct for anonymous vs wrong-role.
