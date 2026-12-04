# SM-040 · API documentation with OpenAPI and Swagger UI

| Field | Value |
|---|---|
| **Task ID** | SM-040 |
| **Type** | Docs |
| **Title** | Generate an OpenAPI spec with springdoc, document endpoints/errors/security, serve Swagger UI outside production |
| **Estimated difficulty** | ●●○○○ (2/5) |
| **Builds on** | SM-025, SM-038 |

## User story

As a **frontend or partner developer**, I want **always-up-to-date, interactive API documentation**, so that **I can integrate with FreshCart without reading its source code**.

## Acceptance criteria

- [ ] `org.springdoc:springdoc-openapi-starter-webmvc-ui` (a **3.x** version — the line that supports Spring Boot 4) is added.
- [ ] `/v3/api-docs` (JSON spec) and `/swagger-ui.html` work in `dev`. In `prod` both are **disabled**.
- [ ] Spec metadata: title, version (from the build), description, contact.
- [ ] Every controller has a `@Tag`; every endpoint an `@Operation(summary = …)`; request/response DTOs have `@Schema` descriptions and **examples** for the main fields.
- [ ] Error responses are documented (`@ApiResponse` for 400/401/403/404/409/422 where relevant) with the Problem Details schema.
- [ ] A **bearer JWT security scheme** is defined; protected endpoints show the lock icon; you can click "Authorize" in Swagger UI, paste a token from `/auth/login`, and call protected endpoints.
- [ ] Security config permits the docs paths **only** when docs are enabled.
- [ ] A test fetches `/v3/api-docs` and asserts: key paths exist, the bearer scheme exists, and the spec is valid JSON.
- [ ] The current spec is exported to `docs/openapi.json` and committed.
- [ ] CI green.

---

## Lesson

### 1. OpenAPI and springdoc

**OpenAPI** is a standard JSON/YAML format describing an HTTP API (paths, parameters, schemas, auth). Tools generate docs, client SDKs and mock servers from it. **springdoc** reads your Spring controllers and DTOs at runtime and produces the spec — so documentation can't drift far from the code. Annotations add what code alone can't express (descriptions, examples, error cases).

### 2. Annotations you'll use

```java
// library example
@Tag(name = "Loans", description = "Borrowing and returning books")
@RestController
class LoanController {

    @Operation(summary = "Borrow a book", description = "Creates a loan for the logged-in reader.")
    @ApiResponse(responseCode = "201", description = "Loan created")
    @ApiResponse(responseCode = "422", description = "No copies available",
                 content = @Content(mediaType = "application/problem+json",
                                    schema = @Schema(implementation = ProblemDetail.class)))
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/api/v1/me/loans")
    ResponseEntity<LoanResponse> borrow(@Valid @RequestBody BorrowRequest request) { ... }
}

public record BorrowRequest(
        @Schema(description = "Id of the book to borrow", example = "42") @NotNull Long bookId) {}

@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
@Configuration
class OpenApiConfig { }
```

### 3. Docs in production?

Public API docs can help attackers map your API. Common choices: disable in prod (this ticket), or serve them behind auth, or publish the static `openapi.json` separately.

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| `NoSuchMethodError` / startup failures from springdoc | A 2.x springdoc version with Spring Boot 4. Use 3.x. |
| Swagger UI → 401 | Docs paths (`/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html`) not permitted in the security config. |
| "Authorize" works but calls still 401 | `@SecurityRequirement` name doesn't match the scheme name. |
| Enum or BigDecimal examples look odd | Add `@Schema(example = "1.29")` / `allowableValues`. |

---

## Step-by-step guide (short)

1. Branch `docs/SM-040-openapi`.
2. Add dependency, open Swagger UI, look at what you get **for free**.
3. Add metadata, tags, operations, schemas, error responses, security scheme.
4. Try the full flow in Swagger UI: login → Authorize → create product.
5. Disable in prod; security rules; test; export spec.
6. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — exporting the spec</summary>

`curl -s localhost:8080/v3/api-docs > docs/openapi.json` with the dev profile. (Stretch: a test that writes it, and a CI step that fails if the committed file differs.)
</details>

## Definition of done

Docs, security scheme, test, exported spec merged via PR. CI green.

## Self-check before opening the PR

- [ ] A colleague could use Swagger UI alone to log in and place an order.
- [ ] Docs are off in prod.
