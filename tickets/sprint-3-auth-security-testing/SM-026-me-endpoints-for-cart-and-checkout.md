# SM-026 · Use the logged-in user: `/me/cart` and `/me/checkout`

| Field | Value |
|---|---|
| **Task ID** | SM-026 |
| **Type** | Refactor |
| **Title** | Replace `/users/{userId}/…` cart and checkout endpoints with `/me/…` based on the token; show member prices to logged-in members |
| **Estimated difficulty** | ●●●○○ (3/5) |
| **Builds on** | SM-015, SM-018, SM-025 |

## User story

As a **member**, I want **"my cart" to always be *my* cart**, so that **nobody else can see or change it — and I see my member prices while browsing**.

## Acceptance criteria

- [ ] **First**, write a test that proves the current security hole: member A (with A's token) can read member B's cart via `/api/v1/users/{B}/cart` → 200. Commit it (it documents the problem). After the refactor, rewrite it so it asserts the hole is closed.
- [ ] New endpoints (MEMBER only), behaviour identical to before:
  - `GET /api/v1/me/cart`, `POST /api/v1/me/cart/items`, `PUT /api/v1/me/cart/items/{productId}`, `DELETE /api/v1/me/cart/items/{productId}`, `DELETE /api/v1/me/cart`
  - `POST /api/v1/me/checkout`
- [ ] The old `/api/v1/users/{userId}/cart…` and `/checkout` endpoints are **removed** (→ 404).
- [ ] The current user id comes from the **token** (`sub` claim), via **one** reusable component (e.g. `CurrentUser`), not by parsing the JWT in every controller method.
- [ ] Product `GET` endpoints: anonymous and managers see guest prices; a request with a **MEMBER** token sees **member prices** (members-only discounts applied).
- [ ] Existing cart/checkout tests are migrated to the new URLs with tokens; all pass.
- [ ] Postman updated.
- [ ] CI green.

---

## Lesson

### 1. IDOR — Insecure Direct Object Reference

If an endpoint takes an id from the URL (`/users/42/cart`) and only checks "is someone logged in?", any logged-in user can change the number and access someone else's data. It's one of the most common real-world API vulnerabilities (OWASP API Security Top 10: "Broken Object Level Authorization").

Two fixes:
1. Don't take the id from the client at all: **`/me/...`** — the server knows who you are from the token. ✅ (this ticket)
2. If an id must be in the URL (e.g. `/orders/{id}`), always check **ownership** in the query/service ("order 42 **of user 7**").

### 2. Getting the current user

```java
// option A: directly in a controller method
@GetMapping("/api/v1/me/loans")
public List<LoanResponse> myLoans(@AuthenticationPrincipal Jwt jwt) {
    long memberId = Long.parseLong(jwt.getSubject());
    ...
}

// option B: a small reusable bean (nicer for services and tests)
@Component
public class CurrentReader {
    public long id() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwtAuth) {
            return Long.parseLong(jwtAuth.getToken().getSubject());
        }
        throw new IllegalStateException("No authenticated reader");
    }

    public boolean isReader() { /* check authorities contain ROLE_READER */ }
}
```

`SecurityContextHolder` holds the authentication for the **current request thread**.

### 3. Public endpoints with optional login

`permitAll()` endpoints still run the bearer-token filter: if a valid token is present, the user is authenticated; if **no** token, the request is anonymous. ⚠️ If an **invalid/expired** token is sent to a public endpoint, the resource server rejects it with 401 — clients should drop expired tokens.

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| `@AuthenticationPrincipal Jwt jwt` is `null` | The request isn't authenticated with a JWT (anonymous, or a test using `@WithMockUser`, which creates a different authentication type). |
| `NumberFormatException` on `getSubject()` | The `sub` claim isn't the numeric id (did you put the email there in SM-024?). |
| Member prices shown to anonymous users | The "is member" check returns true for anonymous — check authorities, not just "authentication != null" (anonymous users have an `AnonymousAuthenticationToken`!). |

---

## Step-by-step guide (short)

1. Branch `refactor/SM-026-me-endpoints`.
2. Write and commit the "hole" test (it passes — which is bad news, and that's the point).
3. Create `CurrentUser`. Add the `/me` endpoints delegating to the existing services.
4. Delete the old endpoints; migrate tests; flip the hole test.
5. Member pricing on product endpoints.
6. PR → CI ✔ → merge. In the PR, explain IDOR in two sentences.

## Hints

<details>
<summary>Hint 1 — minimal service changes</summary>

Your services already take a `userId`. The refactor can mostly happen in the controller layer: the id now comes from `CurrentUser` instead of the path.
</details>

## Definition of done

`/me` endpoints, removed old ones, member pricing, migrated tests — merged via PR. CI green.

## Self-check before opening the PR

- [ ] No endpoint left that takes a user id from the URL for user-owned data.
- [ ] Anonymous users never see member prices.
