# SM-023 · Spring Security basics: registration and hashed passwords

| Field | Value |
|---|---|
| **Task ID** | SM-023 |
| **Type** | Feature |
| **Title** | Add Spring Security, member registration with BCrypt-hashed passwords, and `GET /api/v1/me` (temporarily via HTTP Basic) |
| **Estimated difficulty** | ●●●○○ (3/5) |
| **Builds on** | SM-011 (users), SM-022 |

## User story

As a **new customer**, I want **to register as a FreshCart member with my email and a password**, so that **I can have my own cart and member prices**.

## Acceptance criteria

- [ ] `spring-boot-starter-security` (+ `spring-boot-starter-security-test` for tests) added.
- [ ] Migration `V7__add_password_hash.sql` adds `users.password_hash` (`VARCHAR(100)`, nullable — existing users without a password simply can't log in). Dev seed users get hashes of a documented dev password (dev only!).
- [ ] `POST /api/v1/auth/register` `{ "email", "fullName", "password" }` → **201** with `{ id, email, fullName, role: "MEMBER" }`.
  - email: valid format, stored **lower-cased**; already registered → **409**.
  - password: 12–64 characters → else **400**.
  - The password is stored only as a **hash** (`{bcrypt}…`), never in plain text, never returned, never logged.
- [ ] `GET /api/v1/me` returns `{ id, email, fullName, role }` of the logged-in user; without credentials → **401**.
- [ ] A `SecurityFilterChain` bean configures (for now):
  - stateless sessions, CSRF disabled (with a code comment explaining why it's safe for this API),
  - **HTTP Basic** authentication (temporary — replaced by JWT in SM-024),
  - public (`permitAll`): `GET /api/v1/ping`, `GET /actuator/health`, `POST /api/v1/auth/register`, `GET` on products and categories,
  - everything else: authenticated.
- [ ] A `UserDetailsService` loads users **by email** from the database.
- [ ] Tests: register success / duplicate / weak password; stored hash ≠ password and `matches()` it; `/me` 401 anonymous, 200 with valid Basic credentials, 401 with wrong password; a public endpoint works anonymously; a protected one (e.g. product create) returns 401 anonymously.
- [ ] CI green.

---

## Lesson

### 1. Authentication vs authorization

| | Question | Failure |
|---|---|---|
| **Authentication** | *Who are you?* (prove it: password, token) | **401 Unauthorized** (really means "unauthenticated") |
| **Authorization** | *Are you allowed to do this?* | **403 Forbidden** |

### 2. The security filter chain

Spring Security is a chain of **servlet filters** that run **before** your controllers:

```
HTTP request
   │
   ▼
[ … ] → [ authentication filter (Basic / Bearer) ] → [ … ] → [ authorization filter ] → DispatcherServlet → Controller
              │ reads credentials                                │ checks your rules
              │ → SecurityContext holds the user                 │ → 401 / 403 if not allowed
```

As soon as you add the starter, **everything is locked** and Boot generates a random password in the log. You take control by declaring your own `SecurityFilterChain` bean.

### 3. Configuring it (Spring Security 7 lambda style)

```java
// library example
@Configuration
@EnableWebSecurity
class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())   // see section 5
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/api/v1/books/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/members/signup").permitAll()
                .anyRequest().authenticated())
            .httpBasic(Customizer.withDefaults());
        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();   // bcrypt, stored as "{bcrypt}$2a$10$…"
    }
}
```

Rules are checked **top to bottom; the first match wins**. Put specific rules first and `anyRequest()` last. Old tutorials chain with `.and()` and use `antMatchers` — both are gone.

### 4. Password hashing (not encryption!)

- **Encryption** is reversible with a key. **Hashing** is one-way. Passwords must be **hashed** so even a database leak doesn't reveal them.
- BCrypt adds a random **salt** (so two users with the same password get different hashes) and is deliberately **slow** (so guessing is expensive).
- Never compare hashes yourself: `passwordEncoder.matches(raw, stored)`.
- The `{bcrypt}` prefix lets you change algorithms later without breaking old hashes.

### 5. CSRF — why disabling is OK here

CSRF attacks trick a **browser** into sending a request with **cookies** it holds automatically. Our API is stateless and (from SM-024) uses tokens in an `Authorization` header, which browsers never attach automatically. So CSRF protection doesn't apply. If you ever use cookie-based sessions, turn it back on.

### 6. `UserDetailsService`

Spring Security asks this bean "give me the user with this username". You load from your `users` table and return a `UserDetails` (Spring's `User.withUsername(...).password(hash).roles("MEMBER").build()` builder works). `roles("MEMBER")` creates the authority `ROLE_MEMBER`.

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| Everything returns 401, even public endpoints | Your `SecurityFilterChain` bean isn't picked up (not in a scanned package / missing `@Configuration`) — Boot's default "lock everything" is active. Check the log for "Using generated security password". |
| `There is no PasswordEncoder mapped for the id "null"` | A stored password has no `{bcrypt}` prefix (e.g. seed data written by hand). |
| Public `POST` gets **403** | CSRF still enabled. |
| `/me` returns 401 with correct credentials | `UserDetailsService` looks up by the wrong column, or email case differs (store and look up lower-cased). |
| `IllegalArgumentException: … pattern` in matchers | Spring Security 6+/7 path patterns: `/**` only at the end; check the pattern. |
| Test with `@WithMockUser` hits a 401 | The test isn't using the real filter chain, or you used `@WebMvcTest` without importing your `SecurityConfig`. |

---

## Step-by-step guide (short)

1. Branch `feature/SM-023-security-registration`.
2. Add the starter **only**. Run the app and call any endpoint → 401. Find the generated password in the log; call again with Basic `user:<password>`. This is Boot's default. Now replace it.
3. V7 + update dev seed with real BCrypt hashes (generate one in a tiny test or with `PasswordEncoder` in jshell — never commit real passwords).
4. `SecurityConfig`, `PasswordEncoder`, `UserDetailsService`.
5. Registration endpoint + `/me`.
6. Tests (`httpBasic("ana@example.com", "…")` post-processor from `spring-security-test` for MockMvc).
7. Update Postman: "Auth" folder with register; Basic auth on `/me`.
8. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — "/me" needs the current user</summary>

In a controller, `Authentication authentication` (or `Principal principal`) as a method parameter gives you the logged-in user's name (= email). Load the user by email in the service.
</details>

<details>
<summary>Hint 2 — tests for public vs protected</summary>

With `@SpringBootTest` + `@AutoConfigureMockMvc`, MockMvc goes through your real security filter chain — exactly what you want here.
</details>

## Definition of done

Security config, registration, `/me`, migration, tests — merged via PR. CI green.

## Self-check before opening the PR

- [ ] `grep -ri password src/main` shows no plain-text passwords, and no logging of request bodies with passwords.
- [ ] The register response contains no hash.
- [ ] I can explain 401 vs 403 and why CSRF is disabled.
