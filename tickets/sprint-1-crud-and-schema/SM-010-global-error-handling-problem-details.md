# SM-010 · Consistent error responses with Problem Details

| Field | Value |
|---|---|
| **Task ID** | SM-010 |
| **Type** | Refactor |
| **Title** | Replace ad-hoc `ResponseStatusException`s with domain exceptions and a global `@RestControllerAdvice` returning RFC 9457 Problem Details |
| **Estimated difficulty** | ●●○○○ (2/5) |
| **Builds on** | SM-005 – SM-009 |

## User story

As a **frontend developer using the FreshCart API**, I want **every error to have the same JSON shape with a clear message**, so that **I can show useful messages to users without special-casing every endpoint**.

## Acceptance criteria

- [ ] All error responses use content type `application/problem+json` and this shape (fields from RFC 9457):
  ```json
  {
    "type": "about:blank",
    "title": "Not Found",
    "status": 404,
    "detail": "Product 999 not found",
    "instance": "/api/v1/products/999"
  }
  ```
- [ ] Three domain exceptions exist in `com.yourname.freshcart.common.error` (names are up to you, behaviour is not):
  - "not found" → **404**
  - "conflict" (duplicate, protected category, category in use) → **409**
  - "invalid request" (e.g. unknown `categoryId` in body) → **400**
- [ ] Services throw **only** these domain exceptions. No `ResponseStatusException` and no `HttpStatus` imports remain in service classes.
- [ ] Spring's own errors also return Problem Details: malformed JSON → 400, wrong HTTP method → 405, unknown URL → 404, missing `Content-Type` → 415.
- [ ] Any unexpected exception → **500** with a **generic** `detail` ("An unexpected error occurred") — no stack trace, class names or SQL in the response — and the full exception is **logged at ERROR** level.
- [ ] Tests: at least one test per status code above (404, 409, 400 domain, 400 malformed JSON, 405, 500).
- [ ] CI green.

---

## Lesson

### 1. Why services shouldn't know HTTP

`ResponseStatusException(HttpStatus.NOT_FOUND)` inside a service ties business code to the web. What if the same service is later called from a scheduled job or a message listener? There's no HTTP there. Better:

```
Service:     throw new NotFoundException("Book 7 not found")     ← business language
Advice:      NotFoundException → 404 Problem Detail               ← web translation, in ONE place
```

### 2. `@RestControllerAdvice` and `@ExceptionHandler`

A `@RestControllerAdvice` class is a bean that **catches exceptions thrown by any controller** (including from services they call). Each `@ExceptionHandler(SomeException.class)` method decides the response for that exception type. The most specific matching handler wins.

```
Controller → Service throws NotFoundException
                     │
                     ▼
        @RestControllerAdvice
          @ExceptionHandler(NotFoundException.class) → 404 ProblemDetail
          @ExceptionHandler(Exception.class)         → 500 ProblemDetail (catch-all)
```

### 3. `ProblemDetail` (RFC 9457)

Spring has a built-in `ProblemDetail` class for the standard error format. If a handler **returns** a `ProblemDetail`, Spring writes it as `application/problem+json` and fills `instance` with the request path if you didn't set it.

### 4. Spring's own exceptions

Malformed JSON, 405, 415, missing parameters… are thrown by Spring MVC itself. Two ways to get Problem Details for them:
- Extend `ResponseEntityExceptionHandler` in your advice class — it already handles them all and returns `ProblemDetail`s; or
- set `spring.mvc.problemdetails.enabled: true`.

Extending the base class is recommended because in SM-013 you'll **override** one of its methods to add validation details.

### 5. The catch-all handler and logging

The catch-all for `Exception` must:
1. **log** the exception with its stack trace (`log.error("Unexpected error", ex)` — pass `ex` as the last argument so the stack trace is printed), and
2. return a **generic** message. Leaking internals (SQL, class names) helps attackers and confuses users.

### Worked example (library)

```java
// generic and reusable — not one exception class per entity
public class NotFoundException extends RuntimeException {
    public NotFoundException(String message) { super(message); }
}

@RestControllerAdvice
public class LibraryExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(LibraryExceptionHandler.class);

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail handleNotFound(NotFoundException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unexpected error", ex);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                                                "An unexpected error occurred");
    }
}
```

Testing the 500 path in a `@WebMvcTest`: make the mocked service throw a `RuntimeException("boom: SELECT * FROM secret")` and assert the response detail is the generic message and **does not contain** "SELECT".

```java
.andExpect(jsonPath("$.detail").value("An unexpected error occurred"))
.andExpect(content().string(not(containsString("SELECT"))))
```

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| Your handler is never called | Advice class not in a scanned package, or missing `@RestControllerAdvice`. In `@WebMvcTest`, advice beans *are* loaded — if it's still not called, check the exception type really matches. |
| Startup error: `Ambiguous @ExceptionHandler method mapped for …` | You extended `ResponseEntityExceptionHandler` **and** declared your own handler for an exception it already handles (e.g. `HttpMessageNotReadableException`). Override the base method instead. |
| Response is `application/json` instead of `application/problem+json` | You returned a custom error record instead of `ProblemDetail`. |
| 404 for unknown URL still returns a Whitelabel HTML page | The request accepted `text/html` (a browser). Test with curl/Postman or check with `Accept: application/json`. |
| No stack trace in the log for 500s | You logged `ex.getMessage()` instead of passing `ex` itself. |

---

## Step-by-step guide (short)

1. Branch `refactor/SM-010-problem-details`.
2. Create the three exceptions and the advice class. **Before changing services**, write tests for the current behaviour of a few endpoints (status codes) — they protect you during the refactor.
3. Replace every `ResponseStatusException` in services. `grep -rn "ResponseStatusException" src/main` should return nothing at the end (Windows: use VS Code's search).
4. Add the catch-all and logging.
5. Test Spring's own errors with MockMvc: send `{bad json`, send `PATCH` where none exists, send without `Content-Type`.
6. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — one base class for the domain exceptions?</summary>

Optional but neat: an abstract `ApiException extends RuntimeException` with an `HttpStatus status()` method, and one handler for all of them. Then the *exception classes* know their status — a trade-off; discuss it in your PR.
</details>

<details>
<summary>Hint 2 — triggering a 500 in an integration test</summary>

It's much easier in a `@WebMvcTest` with a mocked service that throws. Don't add fake "boom" endpoints to production code.
</details>

## Definition of done

Refactor + tests merged via PR, CI green, PR description shows one example error response.

## Self-check before opening the PR

- [ ] No `ResponseStatusException` / `HttpStatus` in services.
- [ ] 500 responses reveal nothing internal, but the log has the full stack trace.
- [ ] All previously passing tests still pass (refactor = same behaviour, better structure).
