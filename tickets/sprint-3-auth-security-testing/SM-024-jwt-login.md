# SM-024 · Login with JWT access tokens

| Field | Value |
|---|---|
| **Task ID** | SM-024 |
| **Type** | Feature |
| **Title** | `POST /api/v1/auth/login` issues a signed JWT; the API accepts `Authorization: Bearer …` instead of HTTP Basic |
| **Estimated difficulty** | ●●●●○ (4/5) |
| **Builds on** | SM-023 |

## User story

As a **member using the FreshCart app**, I want **to log in once and get a token**, so that **the app doesn't have to send my password with every request**.

## Acceptance criteria

- [ ] `spring-boot-starter-oauth2-resource-server` added (it brings JWT support).
- [ ] Settings bound to a **`@ConfigurationProperties` record** `JwtProperties` with prefix `freshcart.jwt`: `secret` (at least 32 bytes, validated), `issuer` (`freshcart`), `ttl` (`Duration`, default 1h).
  - `secret` comes from the env var `JWT_SECRET`. Only `application-dev.yaml` and the **test** config contain a fake default. Without a secret (and without dev/test profile) the app **fails at startup** with a clear message.
- [ ] `POST /api/v1/auth/login` `{ "email", "password" }` → **200**:
  ```json
  { "accessToken": "eyJhbGciOiJIUzI1NiJ9…", "tokenType": "Bearer", "expiresIn": 3600 }
  ```
  Wrong email **or** wrong password → **401** Problem Detail with the **same** message for both ("Invalid email or password").
- [ ] The token is signed with **HS256** and contains: `iss`, `sub` (user id as string), `email`, `roles` (e.g. `["MEMBER"]`), `iat`, `exp`. No password, no hash, nothing secret.
- [ ] The API validates Bearer tokens (signature, expiry, issuer) and maps the `roles` claim to authorities `ROLE_MEMBER` / `ROLE_MANAGER`.
- [ ] HTTP Basic is **removed**. `/me` works with a Bearer token.
- [ ] Tests: login success; token works on `/me`; wrong password → 401; unknown email → 401 (same body); tampered token (change one character) → 401; expired token → 401; token from another issuer → 401.
- [ ] Postman: the login request's script stores the token in an environment variable; the collection uses **Bearer `{{token}}`** auth.
- [ ] CI green.

---

## Lesson

### 1. What's a JWT?

A **JSON Web Token** is a string in three Base64URL parts: `header.payload.signature`.

```
eyJhbGciOiJIUzI1NiJ9 . eyJzdWIiOiI3Iiwicm9sZXMiOlsiTUVNQkVSIl0sImV4cCI6MTc…} . 5mX0…
      header                         payload (claims)                         signature
{"alg":"HS256"}        {"sub":"7","roles":["MEMBER"],"exp":17…}         HMAC(header.payload, secret)
```

- The payload is **readable by anyone** (paste a token into jwt.io). It's **signed**, not encrypted: nobody can **change** it without the secret, but everyone can **read** it. Never put secrets in it.
- The server doesn't store tokens. It checks the signature and `exp` on every request → **stateless**.
- Trade-off: you can't easily "log out" a token before it expires → keep lifetimes short.

### 2. The flow

```
1) POST /auth/login {email, password}
       server: check password hash → build claims → sign → return token
2) GET /me   Authorization: Bearer <token>
       BearerTokenAuthenticationFilter → JwtDecoder (verify signature, exp, iss)
       → JwtAuthenticationConverter (claims → authorities) → SecurityContext → your controller
```

### 3. Encoder and decoder beans (HMAC secret)

```java
// library example
@Bean
JwtEncoder jwtEncoder(LibraryJwtProperties props) {
    SecretKey key = new SecretKeySpec(props.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    return new NimbusJwtEncoder(new ImmutableSecret<>(key));
}

@Bean
JwtDecoder jwtDecoder(LibraryJwtProperties props) {
    SecretKey key = new SecretKeySpec(props.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(props.issuer()));   // checks exp + iss
    return decoder;
}
```

Issuing:
```java
Instant now = clock.instant();
JwtClaimsSet claims = JwtClaimsSet.builder()
        .issuer(props.issuer())
        .subject(String.valueOf(librarian.getId()))
        .issuedAt(now)
        .expiresAt(now.plus(props.ttl()))
        .claim("roles", List.of("LIBRARIAN"))
        .build();
String token = jwtEncoder.encode(
        JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
```

Using it in the filter chain: `.oauth2ResourceServer(o -> o.jwt(jwt -> jwt.jwtAuthenticationConverter(converter)))`, where `converter` is a `JwtAuthenticationConverter` whose `JwtGrantedAuthoritiesConverter` reads the `roles` claim (`setAuthoritiesClaimName("roles")`) and adds the prefix `ROLE_` (`setAuthorityPrefix("ROLE_")`).

### 4. `@ConfigurationProperties` records

Type-safe configuration instead of scattered `@Value`s:

```java
@ConfigurationProperties(prefix = "library.jwt")
@Validated
public record LibraryJwtProperties(
        @NotBlank @Size(min = 32) String secret,
        @NotBlank String issuer,
        @DefaultValue("1h") Duration ttl) {}
```
Enable with `@EnableConfigurationProperties(LibraryJwtProperties.class)` (or `@ConfigurationPropertiesScan` on the application class). YAML: `library.jwt.secret: ${LIB_JWT_SECRET}`. `Duration` understands `1h`, `30m`, `PT15M`.

### 5. Login security details

- Same error for unknown email and wrong password → attackers can't discover which emails are registered.
- Look up the user, then `passwordEncoder.matches(raw, hash)`. Users with a `null` hash can't log in.
- Never log the request body of `/auth/login`.

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| `KeyLengthException: The secret length must be at least 256 bits` | Secret shorter than 32 bytes. |
| Valid token → 403 on manager endpoints | Authorities are `SCOPE_…` (the default) instead of `ROLE_…`: your converter isn't configured, or the claim name differs. |
| Every request → 401 with `invalid_token`, `The iss claim is not valid` | Issuer in the token ≠ issuer the decoder expects. |
| Startup: `Binding to target … failed … secret must not be blank` | `JWT_SECRET` not set and no dev/test default. That's the point — set it. |
| Test for expired token is flaky | Creating a token with `exp` = now + 1 s and sleeping. Instead create a token whose `exp` is already in the past (encoder + a `Clock` set back in time). |
| Login returns 401 for correct password | Email not lower-cased on lookup, or user has a `null` hash. |

---

## Step-by-step guide (short)

1. Branch `feature/SM-024-jwt-login`.
2. `JwtProperties` + startup validation. ✅ Start without `JWT_SECRET` and without `dev` → clean failure message.
3. Encoder/decoder beans; `TokenService` that issues tokens (inject `Clock`).
4. Login endpoint. ✅ Paste the token into a JWT debugger and read the claims.
5. Switch the filter chain from Basic to resource server + roles converter.
6. Tests, including tampered/expired/wrong-issuer tokens.
7. Postman token script + collection auth.
8. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — making tokens for tests</summary>

Inject your `TokenService` (or `JwtEncoder`) into the test and create tokens with whatever claims/times you need. For the "other issuer" test, build claims manually with a different `iss`.
</details>

<details>
<summary>Hint 2 — tampering a token in a test</summary>

Change one character in the **payload** part (between the two dots). The signature then no longer matches.
</details>

## Definition of done

Login, JWT config, removed Basic auth, tests, Postman update — merged via PR. CI green. PR description includes a decoded example token (with a fake user).

## Self-check before opening the PR

- [ ] No real secret in Git (only obviously fake dev/test values).
- [ ] Token contains no sensitive data.
- [ ] Unknown email and wrong password give identical responses.
