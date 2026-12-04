# SM-013 · Request validation with Bean Validation

| Field | Value |
|---|---|
| **Task ID** | SM-013 |
| **Type** | Feature |
| **Title** | Validate all request bodies and parameters; return field-level errors as Problem Details |
| **Estimated difficulty** | ●●○○○ (2/5) |
| **Builds on** | SM-010 |

## User story

As a **frontend developer**, I want **the API to tell me exactly which fields are wrong and why**, so that **I can highlight the right input boxes for the user instead of showing "Bad Request"**.

## Acceptance criteria

- [ ] `spring-boot-starter-validation` is added.
- [ ] Product create/update requests are validated:

  | field | rule |
  |---|---|
  | `sku` (create only) | required; 3–32 chars; only `A–Z`, `0–9` and single hyphens between groups (e.g. `DAI-MILK-1L`) |
  | `name` | required, not blank, max 120 |
  | `description` | optional, max 2000 |
  | `price` | required, `>= 0.00`, at most 8 digits before and 2 after the decimal point |
  | `unit` | required |
  | `categoryId` | required, positive |

- [ ] Category `name`: required, not blank, max 60.
- [ ] Invalid bodies return **400** with this shape (extra property `errors`):
  ```json
  {
    "type": "about:blank",
    "title": "Validation failed",
    "status": 400,
    "detail": "2 field(s) are invalid",
    "instance": "/api/v1/products",
    "errors": [
      { "field": "name",  "message": "must not be blank" },
      { "field": "price", "message": "must be greater than or equal to 0.00" }
    ]
  }
  ```
  `errors` is sorted by field name so responses are predictable.
- [ ] Path variables `{id}` must be positive: `GET /api/v1/products/0` → 400 in the same format (field = parameter name).
- [ ] Tests use **`@ParameterizedTest`** to check many invalid inputs without copy-pasting test methods.
- [ ] CI green.

---

## Lesson

### 1. Bean Validation (Jakarta Validation)

A standard set of annotations you put on fields/record components. A library (Hibernate Validator) checks them for you.

| Annotation | Meaning | Note |
|---|---|---|
| `@NotNull` | not `null` | `""` is OK |
| `@NotEmpty` | not null and length/size > 0 | `"  "` is OK |
| `@NotBlank` | not null and has a non-whitespace char | **strings only** — usually what you want for names |
| `@Size(min, max)` | length of String / size of collection | |
| `@Pattern(regexp)` | String matches a regex (whole string) | |
| `@Positive`, `@PositiveOrZero`, `@Min`, `@Max` | numbers | |
| `@DecimalMin("0.00")`, `@Digits(integer=8, fraction=2)` | BigDecimal-friendly | |
| `@Email`, `@Past`, `@Future` | … | |

**Important:** annotations do nothing unless something triggers validation. In a controller that's `@Valid` on the `@RequestBody` parameter.

```java
public record CreateLoanRequest(
        @NotNull @Positive Long bookId,
        @NotBlank @Size(max = 40) String borrowerCard,
        @NotNull @Min(1) @Max(28) Integer days) {}

@PostMapping
public ResponseEntity<LoanResponse> create(@Valid @RequestBody CreateLoanRequest request) { ... }
```

Note `Integer days` not `int days`: with a primitive, a missing JSON field silently becomes `0` and `@NotNull` can't catch it.

### 2. What happens on failure

```
@Valid @RequestBody fails  → MethodArgumentNotValidException  (body validation)
@Positive @PathVariable    → HandlerMethodValidationException  (method parameter validation, Spring 6.1+)
```

Both are handled by `ResponseEntityExceptionHandler` — which your advice from SM-010 already extends. You **override** its methods to add the `errors` list:

```java
@Override
protected ResponseEntity<Object> handleMethodArgumentNotValid(
        MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {

    List<Map<String, String>> errors = ex.getBindingResult().getFieldErrors().stream()
            .sorted(Comparator.comparing(FieldError::getField))
            .map(fe -> Map.of("field", fe.getField(), "message", String.valueOf(fe.getDefaultMessage())))
            .toList();

    ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, errors.size() + " field(s) are invalid");
    pd.setTitle("Validation failed");
    pd.setProperty("errors", errors);       // extra properties appear as top-level JSON fields
    return ResponseEntity.badRequest().body(pd);
}
```

(A small record `FieldErrorDto(String field, String message)` is nicer than a `Map` — your choice.)

For `HandlerMethodValidationException`, override `handleHandlerMethodValidationException(...)`. Its results are grouped per parameter: `ex.getParameterValidationResults()`; each has `getMethodParameter().getParameterName()` and `getResolvableErrors()`.

### 3. Parameterized tests

One test method, many inputs:

```java
@ParameterizedTest(name = "[{index}] {0} → error on {1}")
@MethodSource("invalidLoans")
void rejectsInvalidLoan(String json, String expectedField) throws Exception {
    mockMvc.perform(post("/api/v1/loans").contentType(MediaType.APPLICATION_JSON).content(json))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors[*].field", hasItem(expectedField)));
}

static Stream<Arguments> invalidLoans() {
    return Stream.of(
        Arguments.of("""
            {"bookId": -1, "borrowerCard": "C-1", "days": 14}""", "bookId"),
        Arguments.of("""
            {"bookId": 1, "borrowerCard": "   ", "days": 14}""", "borrowerCard"),
        Arguments.of("""
            {"bookId": 1, "borrowerCard": "C-1"}""", "days"),
        Arguments.of("""
            {"bookId": 1, "borrowerCard": "C-1", "days": 29}""", "days"));
}
```

For simple values `@CsvSource({"0", "-5"})` or `@ValueSource(ints = {0, -5})` is even shorter.

### 4. Where should validation live?

- **Request DTO annotations:** shape/format rules ("required", "max 120 chars"). Fast feedback, no DB needed.
- **Service:** rules that need data ("category must exist", "SKU unique").
- **Database constraints:** the final safety net.

Overlap is fine and intentional.

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| Invalid data is accepted | `@Valid` missing on the parameter, or `spring-boot-starter-validation` not on the classpath. |
| `HV000030: No validator could be found for constraint 'NotBlank' validating type 'Long'` | `@NotBlank` is for Strings. Use `@NotNull` for numbers. |
| Missing number field passes validation | Primitive type (`int`) instead of wrapper (`Integer`). |
| `@Pattern` regex works in a tester but not here | `@Pattern` must match the **entire** string; also escape backslashes in Java strings (`\\d`). |
| `errors` missing from the response | Your override isn't called — check the method signature matches exactly (use your IDE's "Override method"). |
| `@Positive` on `@PathVariable` ignored | The validation starter is missing. (Old tutorials say you need `@Validated` on the controller class — since Spring 6.1, controllers validate constrained parameters without it.) |

---

## Step-by-step guide (short)

1. Branch `feature/SM-013-validation`.
2. Write the parameterized test **first** for product create (it will fail: 201 instead of 400). That's test-driven development (TDD) in its simplest form: red → green.
3. Add the dependency, annotations and `@Valid`. Test goes from red to "400 but no errors list".
4. Override the handler(s). Test goes green.
5. Repeat for update, categories, path variables.
6. ✅ Try a few bad requests in Postman and add them to the collection (folder "Validation examples").
7. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — the SKU regex</summary>

Think "one group of letters/digits, then zero or more groups of (hyphen + letters/digits)". Combine `@Pattern` (format) with `@Size(min = 3, max = 32)` (length) — a single regex doing both is harder to read.
</details>

<details>
<summary>Hint 2 — the default message for @DecimalMin</summary>

The AC example message comes straight from Hibernate Validator's defaults. Your messages may differ slightly depending on the locale — assert on the `field`, not the exact message text, in most tests.
</details>

## Definition of done

Validation + error format + parameterized tests merged via PR, CI green.

## Self-check before opening the PR

- [ ] Every request record has validation annotations and every controller uses `@Valid`.
- [ ] No primitive types in request records.
- [ ] Error responses list **all** invalid fields, not only the first one.
