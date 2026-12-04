# SM-039 · Structured logging and request IDs

| Field | Value |
|---|---|
| **Task ID** | SM-039 |
| **Type** | Feature |
| **Title** | Request-ID filter with MDC, one access-log line per request, business event logs, JSON logs in production |
| **Estimated difficulty** | ●●●○○ (3/5) |
| **Builds on** | SM-010, SM-033, SM-038 |

## User story

As a **support engineer**, I want **every error message a customer sees to carry an ID that I can search for in the logs**, so that **I can find exactly what happened in seconds instead of guessing from timestamps**.

## Acceptance criteria

- [ ] A filter (`OncePerRequestFilter`) runs first for every request:
  - takes `X-Request-Id` from the request if it's present **and** looks safe (e.g. ≤ 64 chars of `[A-Za-z0-9-]`), otherwise generates a UUID;
  - puts it into the **MDC** as `requestId` for the duration of the request and **always clears** it afterwards;
  - returns it in the response header `X-Request-Id`.
- [ ] The same filter logs **one access line per request** at INFO: method, path (without query string), status, duration in ms. Health-probe requests are not logged (noise). *(Stretch: add the user id for authenticated requests — see the common mistakes table for the catch.)*
- [ ] Every Problem Details response includes a `requestId` property.
- [ ] Business events are logged at INFO with **parameterized** messages: product created/updated (id, sku), order placed (order id, user id, line count, total), failed login (no email or password in the log!).
- [ ] Dev console log lines show the request id; in `prod`, logs are **structured JSON** on the console (Spring Boot's built-in structured logging, e.g. ECS or Logstash format) and include `requestId`.
- [ ] **No personal or secret data** in logs: no passwords, tokens, full emails or request bodies. Document the rule in `docs/logging.md`.
- [ ] Tests: header generated/echoed/sanitised; Problem Details contain `requestId`; MDC is empty after the request; a test using Spring Boot's `OutputCaptureExtension` proves the access line is written and contains no `Authorization` value.
- [ ] CI green.

---

## Lesson

### 1. Logging with SLF4J

```java
private static final Logger log = LoggerFactory.getLogger(LoanService.class);

log.info("Loan {} created for member {} ({} books)", loan.getId(), memberId, bookCount);   // ✅ placeholders
log.info("Loan " + loan.getId() + " created");                                            // ❌ builds the string even if INFO is off
log.error("Payment failed for loan {}", loanId, ex);                                      // ✅ exception last → stack trace
```

| Level | Use for |
|---|---|
| ERROR | something failed and needs attention (unexpected exceptions) |
| WARN | something odd but handled (retry happened, deprecated call) |
| INFO | important business events, startup/shutdown, one line per request |
| DEBUG | details useful while developing (SQL, decisions) — off in prod |

### 2. MDC — "context that follows the request"

The **Mapped Diagnostic Context** is a per-thread map whose values can appear in every log line without passing them around.

```java
// library example (essentials only)
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class CorrelationFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String id = UUID.randomUUID().toString();
        MDC.put("traceKey", id);
        res.setHeader("X-Trace-Key", id);
        try {
            chain.doFilter(req, res);
        } finally {
            MDC.remove("traceKey");      // threads are reused — never leak context to the next request!
        }
    }
}
```

Show it in the dev console pattern, e.g. `logging.pattern.level: "%5p [%X{traceKey:-}]"`.

### 3. Structured (JSON) logs

Humans read text; log platforms search **fields**. Spring Boot can print JSON logs without extra libraries:

```yaml
logging:
  structured:
    format:
      console: ecs        # or logstash / gelf
```
MDC values are included as fields automatically.

### 4. What never goes into logs

Passwords, tokens, `Authorization` headers, full card numbers, full request bodies, and personal data you don't need (log a user **id**, not their email). Logs are copied to many systems and kept for a long time — treat them as public-ish.

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| Request id from a previous request appears in an unrelated log line | MDC not cleared in `finally`. |
| (Stretch) Filter never sees the authenticated user | Your filter runs **before** Spring Security, and Spring Security clears its context when its own chain finishes. One way out: a second small filter placed **after** the security chain that copies the user id into the MDC. |
| `requestId` missing in Problem Details | Advice reads it before the filter ran (wrong order), or reads a different MDC key. |
| JSON logs in dev | `logging.structured` set in the base file instead of `application-prod.yaml`. |

---

## Step-by-step guide (short)

1. Branch `feature/SM-039-logging`.
2. Filter + tests (header, MDC cleared).
3. Add `requestId` to Problem Details.
4. Business event logs; review all existing log statements for PII.
5. Prod JSON format; run the Docker image with `prod` and look at the output.
6. `docs/logging.md`. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — capturing output in tests</summary>

`@ExtendWith(OutputCaptureExtension.class)` and a `CapturedOutput output` parameter in your test method; then `assertThat(output).contains(...)`.
</details>

## Definition of done

Filter, logs, JSON prod logging, docs, tests merged via PR. CI green.

## Self-check before opening the PR

- [ ] I triggered a 500 locally and found its log lines by the `requestId` in the response.
- [ ] No string concatenation in log statements.
- [ ] No emails, passwords or tokens in any log line.
