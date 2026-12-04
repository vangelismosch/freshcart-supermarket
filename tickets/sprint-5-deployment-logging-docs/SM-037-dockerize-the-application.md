# SM-037 · Dockerize the application

| Field | Value |
|---|---|
| **Task ID** | SM-037 |
| **Type** | DevOps |
| **Title** | Multi-stage Dockerfile with a small, non-root runtime image; run app + DB together with Compose |
| **Estimated difficulty** | ●●●○○ (3/5) |
| **Builds on** | SM-002, SM-024 |

## User story

As an **operations engineer**, I want **FreshCart packaged as a container image**, so that **it runs the same way on any server or cloud platform**.

## Acceptance criteria

- [ ] A `Dockerfile` with **two stages**: build (JDK 25 + Maven wrapper) and run (**JRE** 25 only).
- [ ] The runtime image: runs as a **non-root** user, uses Spring Boot's **layered** jar extraction (dependencies in their own layer), exposes 8080.
- [ ] A `.dockerignore` keeps `target/`, `.git/`, IDE folders and local files out of the build context.
- [ ] `compose.yaml` gets an `app` service under a Compose **profile** `app`, so `docker compose up -d` still starts only the DB, while `docker compose --profile app up -d --build` starts both. The app waits for the DB to be **healthy**.
- [ ] The app container gets its config only from **environment variables** (DB URL/user/password, `JWT_SECRET`, active profile).
- [ ] `.gitattributes` forces LF line endings for `mvnw` (so Windows checkouts build too).
- [ ] README: build & run instructions; note the final image size (`docker images`).
- [ ] Changing only Java code and rebuilding should **reuse** the dependency layer (prove it: rebuild output shows `CACHED` for dependency steps).
- [ ] CI builds the image on PRs (no push yet — that's SM-041).

---

## Lesson

### 1. Multi-stage builds

```
Stage 1 "build"  (big: JDK, Maven, sources)        Stage 2 "run"  (small: JRE + app only)
┌──────────────────────────────┐                  ┌──────────────────────────────┐
│ COPY pom.xml, mvnw           │                  │ FROM …jre                    │
│ RUN download dependencies    │  ── COPY --from ─▶│ COPY layers from build stage │
│ COPY src                     │                  │ USER non-root                │
│ RUN package                  │                  │ ENTRYPOINT java …            │
└──────────────────────────────┘                  └──────────────────────────────┘
       discarded after build                              shipped
```

### 2. Layer caching

Each Dockerfile instruction creates a **layer**; Docker reuses a layer if its inputs didn't change. So copy the **slow-changing** things first (pom.xml → dependencies) and the **fast-changing** ones last (src). Spring Boot can split the jar itself into layers (`dependencies`, `spring-boot-loader`, `snapshot-dependencies`, `application`) so even the runtime image reuses the big dependency layer.

### Worked example (library)

```dockerfile
# ---------- build ----------
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN ./mvnw -B -q dependency:go-offline          # cached unless pom.xml changes
COPY src src
RUN ./mvnw -B -q package -DskipTests            # tests already ran in CI
RUN java -Djarmode=tools -jar target/library-*.jar extract --layers --launcher --destination target/extracted

# ---------- run ----------
FROM eclipse-temurin:25-jre
RUN useradd --system --uid 1001 library
WORKDIR /app
COPY --from=build /workspace/target/extracted/dependencies/ ./
COPY --from=build /workspace/target/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/target/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/target/extracted/application/ ./
USER library
EXPOSE 8080
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
```

Alternative without a Dockerfile: `./mvnw spring-boot:build-image` uses Cloud Native **Buildpacks** to build an optimised image. Try it and compare — but this ticket wants the Dockerfile so you understand the layers.

### 3. Networking inside Compose

Inside the Compose network, containers reach each other by **service name**: the app connects to `jdbc:postgresql://postgres:5432/freshcart`, **not** `localhost` (inside a container, `localhost` is the container itself).

```yaml
# shape only
  app:
    build: .
    profiles: ["app"]
    depends_on:
      postgres:
        condition: service_healthy
    environment:
      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/freshcart
```

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| `/bin/sh: ./mvnw: not found` or `bad interpreter: /bin/sh^M` | `mvnw` has Windows CRLF line endings. `.gitattributes`: `mvnw text eol=lf`, then re-checkout. |
| `Permission denied: ./mvnw` in the build | Executable bit missing (`git update-index --chmod=+x mvnw`) or add `RUN chmod +x mvnw`. |
| App container: `Connection to localhost:5432 refused` | Using `localhost` instead of the service name. |
| App starts before DB is ready and crashes | `depends_on` without `condition: service_healthy`. |
| Every rebuild re-downloads all dependencies | `COPY . .` before the dependency step, or `.dockerignore` missing so the context changes every time. |
| `Error: Unable to access jarfile target/*.jar` | Glob matches nothing or more than one file; check the actual jar name. |

---

## Step-by-step guide (short)

1. Branch `chore/SM-037-docker-image`.
2. `.gitattributes`, `.dockerignore`, Dockerfile. `docker build -t freshcart:dev .` ✅ builds.
3. `docker run` it alone with env vars pointing at your Compose DB (hint: `host.docker.internal` on Docker Desktop). ✅ `/actuator/health` UP.
4. Compose `app` service with profile. ✅ `docker compose --profile app up -d --build`.
5. Touch a Java file, rebuild, and confirm the cached layers.
6. CI: add a job/step `docker build .` (no push).
7. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — checking the user</summary>

`docker run --rm --entrypoint whoami freshcart:dev` should **not** print `root`.
</details>

## Definition of done

Dockerfile, Compose profile, CI build merged via PR. CI green.

## Self-check before opening the PR

- [ ] Runtime image is JRE-based and non-root.
- [ ] No secrets baked into the image (`docker history` shows no `JWT_SECRET`).
