# SM-005 · Create a product

| Field | Value |
|---|---|
| **Task ID** | SM-005 |
| **Type** | Feature |
| **Title** | Managers can create a product (`POST /api/v1/products`) |
| **Estimated difficulty** | ●●○○○ (2/5) |
| **Builds on** | SM-003 (Flyway, JPA), SM-004 (CI) |

## User story

As a **store manager**, I want **to add a new product with its SKU, name, price and unit**, so that **members can later find it and put it in their carts**.

## Acceptance criteria

- [ ] Migration `V2__create_products.sql` creates table `products`:

  | column | type / rule |
  |---|---|
  | `id` | `BIGINT` generated identity, primary key |
  | `sku` | `VARCHAR(32)`, required, **unique** (stock-keeping unit, e.g. `DAI-MILK-1L`) |
  | `name` | `VARCHAR(120)`, required |
  | `description` | `TEXT`, optional |
  | `price` | `NUMERIC(10,2)`, required, must be `>= 0` (CHECK constraint) |
  | `unit` | `VARCHAR(16)`, required, one of `PIECE`, `KG`, `LITRE` (CHECK constraint) |
  | `active` | `BOOLEAN`, required, default `TRUE` |
  | `created_at`, `updated_at` | `TIMESTAMPTZ`, required |

- [ ] `POST /api/v1/products` with body
  ```json
  { "sku": "DAI-MILK-1L", "name": "Fresh Milk 1L", "description": "Full fat", "price": 1.29, "unit": "LITRE" }
  ```
  returns **201 Created**, a `Location` header `/api/v1/products/{id}`, and body:
  ```json
  { "id": 1, "sku": "DAI-MILK-1L", "name": "Fresh Milk 1L", "description": "Full fat",
    "price": 1.29, "unit": "LITRE", "active": true, "createdAt": "2026-…Z" }
  ```
- [ ] Creating a second product with the **same SKU** returns **409 Conflict** (not 500).
- [ ] Code is split into layers in package `com.yourname.freshcart.product`: controller → service → repository, plus entity and request/response records. The controller never returns the JPA entity directly.
- [ ] Prices use `BigDecimal` (never `double`).
- [ ] Integration test covers: successful create (status, Location, body fields) and duplicate SKU → 409.
- [ ] CI is green.

*(Validation such as "name must not be blank" comes in SM-013. Don't worry about it yet.)*

---

## Lesson

### 1. Layered architecture

```
HTTP request
    │
    ▼
┌──────────────┐  knows HTTP: URLs, status codes, JSON
│  Controller  │  @RestController
└──────┬───────┘
       │ request record (DTO)
       ▼
┌──────────────┐  knows business rules: "SKU must be unique"
│   Service    │  @Service, @Transactional
└──────┬───────┘
       │ entity
       ▼
┌──────────────┐  knows how to load/save
│  Repository  │  Spring Data JPA interface
└──────┬───────┘
       ▼
   PostgreSQL
```

Why bother? Each layer has **one reason to change**. If the URL changes, only the controller changes. If a business rule changes, only the service changes. It also makes testing easier (Sprint 3).

### 2. Beans and constructor injection

`@Service`, `@Repository`, `@RestController` are all "please make a bean of this class". When a bean needs another bean, **ask for it in the constructor**:

```java
@Service
public class LoanService {
    private final BookRepository books;           // final = can't be forgotten or swapped
    public LoanService(BookRepository books) {    // Spring passes the BookRepository bean in
        this.books = books;
    }
}
```

With a single constructor you don't even need `@Autowired`. Prefer this over field injection (`@Autowired private X x;`) — constructor injection makes dependencies obvious and lets you create the class with `new` in unit tests.

### 3. JPA entities

An **entity** is a Java class mapped to a table. Hibernate reads/writes rows for you.

| Annotation | Meaning |
|---|---|
| `@Entity` | This class is mapped to a table |
| `@Table(name = "books")` | Table name (otherwise derived from the class name) |
| `@Id` | Primary key field |
| `@GeneratedValue(strategy = GenerationType.IDENTITY)` | The DB generates the id (matches `GENERATED ALWAYS AS IDENTITY`) |
| `@Column(nullable = false, length = 200)` | Column details (documentation + used by schema validation) |
| `@Enumerated(EnumType.STRING)` | Store the enum's **name** (`"PAPERBACK"`), not its position number |
| `@CreationTimestamp` / `@UpdateTimestamp` | Hibernate fills these timestamps automatically |

Entity rules: it needs a **no-argument constructor** (can be `protected`), it must **not** be a `record` or `final`, and its fields must not be `final`.

### 4. Spring Data JPA repositories

You write an **interface**; Spring generates the implementation at startup:

```java
public interface BookRepository extends JpaRepository<Book, Long> {
    boolean existsByIsbn(String isbn);   // "derived query": Spring reads the method name!
}
```

`JpaRepository<Book, Long>` gives you `save`, `findById`, `findAll`, `deleteById`, `count`… for free. `existsByIsbn` becomes `select count(*) > 0 from books where isbn = ?`.

### 5. DTOs: why not return the entity?

A **DTO** (Data Transfer Object) is a simple object shaped for the API. Records are perfect for this.

- The entity's shape follows the **database**; the API's shape follows the **client**. They change for different reasons.
- Returning entities can leak fields you didn't mean to expose (later: password hashes!) and causes lazy-loading surprises.

Pattern: `CreateXRequest` (in), `XResponse` (out), with a small mapping method like `static XResponse from(X entity)`.

### 6. `@Transactional`

A **transaction** groups DB operations so they all succeed or all fail. Put `@Transactional` on service methods that **write**. If an exception is thrown, everything in that method is rolled back.

### 7. Money: `BigDecimal` + `NUMERIC(10,2)`

`double` can't represent most decimal fractions exactly: `0.1 + 0.2 == 0.30000000000000004`. For money always use `BigDecimal` in Java and `NUMERIC(p,s)` in SQL. `NUMERIC(10,2)` = up to 10 digits in total, 2 after the decimal point.

### 8. Returning 201 + Location

REST convention for "I created something": status **201 Created** and a `Location` header pointing to the new resource. `ResponseEntity.created(uri).body(dto)` does both.

### Worked example (different domain: library — create a book)

Migration (library):
```sql
CREATE TABLE books (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    isbn             VARCHAR(17)  NOT NULL UNIQUE,
    title            VARCHAR(200) NOT NULL,
    format           VARCHAR(16)  NOT NULL CHECK (format IN ('HARDCOVER', 'PAPERBACK', 'EBOOK')),
    replacement_cost NUMERIC(8,2) NOT NULL CHECK (replacement_cost >= 0),
    created_at       TIMESTAMPTZ  NOT NULL
);
```

Entity (shortened):
```java
@Entity
@Table(name = "books")
public class Book {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 17)
    private String isbn;

    @Column(nullable = false, length = 200)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private BookFormat format;

    @Column(name = "replacement_cost", nullable = false, precision = 8, scale = 2)
    private BigDecimal replacementCost;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Book() { }  // for JPA

    public Book(String isbn, String title, BookFormat format, BigDecimal replacementCost) {
        this.isbn = isbn;
        this.title = title;
        this.format = format;
        this.replacementCost = replacementCost;
    }

    // getters only — no setters needed yet
}
```

DTOs + service + controller (the interesting parts):
```java
public record CreateBookRequest(String isbn, String title, BookFormat format, BigDecimal replacementCost) {}

public record BookResponse(Long id, String isbn, String title, BookFormat format,
                           BigDecimal replacementCost, Instant createdAt) {
    static BookResponse from(Book b) {
        return new BookResponse(b.getId(), b.getIsbn(), b.getTitle(), b.getFormat(),
                                b.getReplacementCost(), b.getCreatedAt());
    }
}

@Service
public class BookService {
    private final BookRepository books;

    public BookService(BookRepository books) { this.books = books; }

    @Transactional
    public BookResponse create(CreateBookRequest req) {
        if (books.existsByIsbn(req.isbn())) {
            // Temporary: in SM-010 we replace this with our own exception type
            throw new ResponseStatusException(HttpStatus.CONFLICT, "ISBN already exists: " + req.isbn());
        }
        Book saved = books.save(new Book(req.isbn(), req.title(), req.format(), req.replacementCost()));
        return BookResponse.from(saved);
    }
}

@RestController
@RequestMapping("/api/v1/books")
public class BookController {
    private final BookService bookService;

    public BookController(BookService bookService) { this.bookService = bookService; }

    @PostMapping
    public ResponseEntity<BookResponse> create(@RequestBody CreateBookRequest request) {
        BookResponse created = bookService.create(request);
        return ResponseEntity.created(URI.create("/api/v1/books/" + created.id())).body(created);
    }
}
```

Integration test (talks to the real database, rolls back after each test):
```java
@SpringBootTest
@AutoConfigureMockMvc          // Boot 4: org.springframework.boot.webmvc.test.autoconfigure
@Transactional                 // each test is rolled back → tests don't see each other's data
class BookApiTest {

    @Autowired MockMvc mockMvc;

    @Test
    void createBookReturns201WithLocation() throws Exception {
        String json = """
            {"isbn":"978-0134685991","title":"Effective Java","format":"PAPERBACK","replacementCost":45.00}
            """;

        mockMvc.perform(post("/api/v1/books").contentType(MediaType.APPLICATION_JSON).content(json))
               .andExpect(status().isCreated())
               .andExpect(header().string("Location", matchesPattern("/api/v1/books/\\d+")))
               .andExpect(jsonPath("$.id").isNumber())
               .andExpect(jsonPath("$.title").value("Effective Java"));
    }
}
```
(`matchesPattern` comes from `org.hamcrest.Matchers`.)

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| App won't start: `Schema-validation: missing table [products]` | V2 didn't run: wrong folder, wrong name (`V2_` with one underscore), or Hibernate's table name ≠ SQL table name (`@Table` missing). |
| `Schema-validation: wrong column type encountered in column [unit] … expecting [smallint]` | Missing `@Enumerated(EnumType.STRING)` — default is ORDINAL (numbers). |
| `wrong column type … [price] … found [numeric], but expecting [float(53)]` | You used `double` instead of `BigDecimal`. |
| `No default (no-argument) constructor for class` | Entity is missing `protected Product() {}`. |
| `null value in column "created_at" … violates not-null constraint` | Nothing set the timestamp. A DB `DEFAULT now()` doesn't help because Hibernate inserts an explicit `NULL`. Use `@CreationTimestamp` (or set it in Java). |
| `415 Unsupported Media Type` | Request without `Content-Type: application/json`. |
| `400 Bad Request`, log says `Cannot deserialize value of type …Unit from String "litre"` | Enum names are case-sensitive: send `"LITRE"`. |
| `500` with `duplicate key value violates unique constraint "products_sku_key"` | Your "SKU exists?" check didn't run or used the wrong field. The DB constraint saved you — but the client should get 409. |
| `No qualifying bean of type '...ProductRepository'` | The interface doesn't extend `JpaRepository`, or it's outside the base package. |

---

## Step-by-step guide

1. Branch `feature/SM-005-create-product`. DB running.
2. **Write `V2__create_products.sql`.** Start the app (no Java changes yet).
   ✅ *Check:* Flyway logs "version 2"; `\d products` in psql shows all columns and two `CHECK` constraints. Try inserting a row with `price = -1` in psql → it must fail.
3. **Create the `Unit` enum and the `Product` entity.** Restart.
   ✅ *Check:* the app starts. If you get a "Schema-validation" error, read it carefully — it names the column and both types.
4. **Create `ProductRepository`** with a derived method to check SKU existence.
5. **Create the DTO records** `CreateProductRequest` and `ProductResponse` (+ mapping method).
6. **Create `ProductService.create(...)`**: check duplicate SKU (→ 409), build entity, save, map to response. Mark it `@Transactional`.
7. **Create `ProductController`** with `@PostMapping` returning 201 + Location.
8. **Try it manually** (Postman or curl):
   ```bash
   curl -i -X POST http://localhost:8080/api/v1/products \
     -H "Content-Type: application/json" \
     -d '{"sku":"DAI-MILK-1L","name":"Fresh Milk 1L","description":"Full fat","price":1.29,"unit":"LITRE"}'
   ```
   (On Windows PowerShell, put the JSON in a file `milk.json` and use `curl.exe ... -d "@milk.json"` — quoting JSON in PowerShell is painful.)
   ✅ *Check:* `201`, Location header, JSON body. Send it again → `409`. Look at the row in psql.
9. **Write `ProductApiTest`** (two tests: success + duplicate). For the duplicate test, create the product once in the test, then post it again.
   ✅ *Check:* `./mvnw verify` green. Run the tests twice in a row — they still pass (thanks to rollback).
10. **Git corner — small commits.** Instead of one giant commit, try one commit per layer: `SM-005: add products migration`, `SM-005: add Product entity and repository`, `SM-005: add create product endpoint`, `SM-005: add API tests`. Push, open PR, wait for CI ✔, merge.

## Hints

<details>
<summary>Hint 1 — mapping column names</summary>

Spring Boot's default naming strategy turns `createdAt` into `created_at` automatically, so `@Column(name = ...)` is optional for camelCase → snake_case. Being explicit doesn't hurt while learning.
</details>

<details>
<summary>Hint 2 — CHECK constraint for the unit</summary>

`CHECK (column IN ('A', 'B', 'C'))`. The values must match the Java enum names exactly, since you store them with `EnumType.STRING`.
</details>

<details>
<summary>Hint 3 — "my duplicate test returns 201 twice"</summary>

Is your existence check looking at the same SKU you're inserting? Is the method name spelled exactly like the entity field (`existsBySku` for a field called `sku`)? A misspelled derived query fails at startup with "No property … found".
</details>

<details>
<summary>Hint 4 — `updatedAt`</summary>

`@UpdateTimestamp` sets the value on insert *and* every update — exactly what you need for SM-007.
</details>

## Definition of done

- Code + migration + tests merged via PR.
- PR description: what endpoint was added, example request/response, how you tested.
- CI green.

## Self-check before opening the PR

- [ ] The controller returns `ProductResponse`, never `Product`.
- [ ] No `double` or `float` anywhere near prices.
- [ ] Duplicate SKU gives 409, not 500.
- [ ] My tests would fail if I removed the duplicate check (try it!).
- [ ] I can draw the controller → service → repository diagram from memory.
