# SM-006 · Get one product and list products (with pagination)

| Field | Value |
|---|---|
| **Task ID** | SM-006 |
| **Type** | Feature |
| **Title** | `GET /api/v1/products/{id}` and paginated `GET /api/v1/products` |
| **Estimated difficulty** | ●●○○○ (2/5) |
| **Builds on** | SM-005 |

## User story

As a **member**, I want **to see a single product and to browse the product list page by page**, so that **I can find what I want without downloading the whole catalogue at once**.

## Acceptance criteria

- [ ] `GET /api/v1/products/{id}` returns **200** with the same `ProductResponse` shape as SM-005.
- [ ] `GET /api/v1/products/{id}` for an unknown id returns **404** with a helpful message (e.g. "Product 999 not found").
- [ ] `GET /api/v1/products?page=0&size=20&sort=name,asc` returns **200** and this shape:
  ```json
  {
    "content": [ { "id": 1, "sku": "...", "name": "...", "...": "..." } ],
    "page": 0,
    "size": 20,
    "totalElements": 57,
    "totalPages": 3
  }
  ```
- [ ] Defaults when no parameters are given: page `0`, size `20`, sorted by `name` ascending.
- [ ] `size` larger than 100 is capped at 100.
- [ ] Read-only service methods use `@Transactional(readOnly = true)`.
- [ ] Tests: a **`@WebMvcTest` slice test** for the controller (service mocked) covering 200 and 404 for get-by-id, plus at least one **integration test** for the list (real DB) checking `totalElements` and ordering.
- [ ] CI green.

---

## Lesson

### 1. `@PathVariable` and `@RequestParam`

```java
@GetMapping("/{id}")                         // /api/v1/books/42
public BookResponse get(@PathVariable Long id) { ... }

@GetMapping("/search")                       // /api/v1/books/search?title=java
public List<BookResponse> search(@RequestParam String title) { ... }
```

- **Path variable** identifies *which* resource.
- **Request (query) parameter** filters/modifies *how* you see resources.

### 2. `Optional` → 404

`repository.findById(id)` returns `Optional<Book>`. Turn "not found" into an HTTP 404:

```java
Book book = books.findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Book " + id + " not found"));
```

(Again temporary — SM-010 introduces proper exception handling.)

### 3. Pagination with `Pageable` and `Page`

Never return "all rows" from a table that can grow. Spring Data has built-in paging:

```
GET /books?page=1&size=2&sort=title,asc

Rows sorted by title:  [A] [B] | [C] [D] | [E]
                       page 0    page 1    page 2
                                 ▲ returned
```

- Add a `Pageable pageable` parameter to a controller method → Spring fills it from `page`, `size`, `sort`.
- `@PageableDefault(size = 20, sort = "title")` sets defaults.
- `repository.findAll(pageable)` returns a `Page<Book>` (content + total count — Spring runs an extra `count(*)` query for you).
- Global cap: `spring.data.web.pageable.max-page-size: 100` in `application.yaml`.

**Don't return `Page<…>` directly as JSON.** Its JSON structure isn't guaranteed to stay stable (Spring even logs a warning about it). Map it into your **own** record so the API contract is under your control.

### 4. Read-only transactions

`@Transactional(readOnly = true)` tells Spring/Hibernate "I won't modify anything", which allows some optimisations and documents intent.

### 5. Slice tests with a mocked service: `@WebMvcTest` + `@MockitoBean`

In SM-005 you tested the full stack. That's realistic but slower. A **slice test** starts only the web layer and replaces the service with a **mock** — a fake object you program:

```
@WebMvcTest(BookController.class)
 ┌────────────────────────────┐
 │ BookController (real)      │
 │      │                     │
 │      ▼                     │
 │ BookService  ← MOCK        │   no DB, no repository
 └────────────────────────────┘
```

```java
@WebMvcTest(BookController.class)
class BookControllerTest {

    @Autowired MockMvc mockMvc;

    @MockitoBean            // Boot 4: org.springframework.test.context.bean.override.mockito.MockitoBean
    BookService bookService;

    @Test
    void returns404WhenBookMissing() throws Exception {
        when(bookService.get(99L))
            .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Book 99 not found"));

        mockMvc.perform(get("/api/v1/books/99"))
               .andExpect(status().isNotFound());
    }

    @Test
    void returnsBook() throws Exception {
        when(bookService.get(1L)).thenReturn(
            new BookResponse(1L, "978-0134685991", "Effective Java", BookFormat.PAPERBACK,
                             new BigDecimal("45.00"), Instant.parse("2026-01-01T10:00:00Z")));

        mockMvc.perform(get("/api/v1/books/1"))
               .andExpect(status().isOk())
               .andExpect(jsonPath("$.title").value("Effective Java"));
    }
}
```

> `@MockBean` from older tutorials was **removed** in Spring Boot 4. Use `@MockitoBean`.

**Which test when?** Slice tests: fast, check HTTP mapping/status codes. Integration tests: slower, check that everything (SQL, mapping, transactions) works together. You want both.

### Worked example: a custom page response (library)

```java
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
    public static <T> PageResponse<T> from(Page<T> p) {
        return new PageResponse<>(p.getContent(), p.getNumber(), p.getSize(),
                                  p.getTotalElements(), p.getTotalPages());
    }
}

// service
@Transactional(readOnly = true)
public PageResponse<BookResponse> list(Pageable pageable) {
    return PageResponse.from(books.findAll(pageable).map(BookResponse::from));
}
```

`Page.map(...)` converts each entity to a DTO while keeping the paging info. Put `PageResponse` in a shared package (e.g. `...freshcart.common`) — you'll reuse it for every list.

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| `500` + `PropertyReferenceException: No property 'nme' found for type 'Product'` | Client sorted by a property that doesn't exist. (We'll turn this into a 400 in SM-014.) |
| Warning in log: *"Serializing PageImpl instances as-is is not supported"* | You returned `Page<…>` directly. Use your `PageResponse`. |
| `@WebMvcTest` fails with `No qualifying bean of type 'ProductService'` | You forgot `@MockitoBean ProductService`. The slice doesn't create services. |
| `@WebMvcTest` tries to connect to the database | You used `@SpringBootTest` by accident, or your controller depends on a repository directly (it should depend on the service). |
| `cannot find symbol MockBean` | Removed in Boot 4 → `@MockitoBean`. |
| Integration test sees products from other tests or from manual testing | Missing `@Transactional` on the test class, or manual data in your dev DB (assert relative to what *you* inserted, or count before/after). |

---

## Step-by-step guide

1. Branch `feature/SM-006-get-list-products`.
2. Add `get(Long id)` to the service (404 if missing) and a `GET /{id}` endpoint.
   ✅ *Check:* `curl -i localhost:8080/api/v1/products/1` → 200; `/999999` → 404.
3. Create `PageResponse<T>` in a `common` package.
4. Add `list(Pageable)` to the service and a `GET` endpoint with `@PageableDefault`. Add `max-page-size` to `application.yaml`.
   ✅ *Check:* create 3 products via Postman/curl, then call `?size=2` → `totalElements` 3, `totalPages` 2. Try `?size=500` → `size` in the response is 100.
5. Write `ProductControllerTest` (`@WebMvcTest`): 200 and 404 for get-by-id.
6. Write a list integration test: insert 3 products (e.g. names "Cherry", "Apple", "Banana"), call the list with a size of 2, assert the first item's name is "Apple" and `totalElements` ≥ 3.
   ✅ *Check:* `./mvnw verify` green. Notice how much faster the `@WebMvcTest` runs.
7. **Git corner — read before you push:** run `git diff --staged` before committing. Pretend you're the reviewer. Is there leftover debug code? Commented-out code? Remove it.
8. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — inserting test data in the integration test</summary>

The simplest way is to call your own POST endpoint via MockMvc in a small helper method, or to `@Autowired` the repository and `save` entities directly. Both are fine; using the repository is faster and doesn't depend on the POST endpoint.
</details>

<details>
<summary>Hint 2 — asserting on the first element of a list in JSON</summary>

`jsonPath("$.content[0].name").value("Apple")`.
</details>

<details>
<summary>Hint 3 — `@PageableDefault` with sort direction</summary>

`@PageableDefault(size = 20, sort = "name", direction = Sort.Direction.ASC)`.
</details>

## Definition of done

- Endpoints, `PageResponse`, slice test and integration test merged via PR.
- PR description includes example URLs a reviewer can paste.
- CI green.

## Self-check before opening the PR

- [ ] Unknown id → 404, not 500.
- [ ] The list response is my own `PageResponse`, not Spring's `Page`.
- [ ] I have at least one `@WebMvcTest` with `@MockitoBean`.
- [ ] I can explain the difference between a slice test and an integration test.
