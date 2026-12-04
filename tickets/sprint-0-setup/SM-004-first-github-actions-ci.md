# SM-004 · First GitHub Actions CI pipeline

| Field | Value |
|---|---|
| **Task ID** | SM-004 |
| **Type** | DevOps |
| **Title** | Build and test every push and pull request with GitHub Actions |
| **Estimated difficulty** | ●●○○○ (2/5) |
| **Builds on** | SM-001, SM-003 |

## User story

As a **team member**, I want **every pull request to be built and tested automatically**, so that **broken code is caught before it reaches `main`, and reviewers can trust that the tests pass**.

## Acceptance criteria

- [ ] A workflow file `.github/workflows/ci.yml` exists.
- [ ] It runs on **every pull request** and on **every push to `main`**.
- [ ] It uses an `ubuntu-latest` runner, sets up **Java 25 (Temurin)** with Maven dependency caching, and runs `./mvnw -B verify`.
- [ ] It starts a **PostgreSQL 18 service container** with the same DB name/user/password as your `compose.yaml`, and waits until it is healthy before tests run.
- [ ] A PR shows a green ✔ check named after your job (e.g. `CI / build`).
- [ ] Branch protection on `main` requires that check to pass before merging (Settings → Branches / Rulesets).
- [ ] `README.md` shows a CI status badge.
- [ ] You **proved** CI catches failures: you pushed a commit with a failing test to your PR branch, saw ❌, then fixed it.

---

## Lesson

### 1. What is CI?

**Continuous Integration** = every change is automatically built and tested on a clean machine. It answers "does it work on a computer that isn't mine?" — no "works on my machine".

```
git push ──▶ GitHub ──▶ starts a fresh Linux VM ("runner")
                          1. checkout code
                          2. install Java 25
                          3. start PostgreSQL service
                          4. ./mvnw verify
                          ──▶ ✔ or ❌ shown on the PR
```

### 2. Anatomy of a workflow file

| Key | Meaning |
|---|---|
| `name:` | Display name of the workflow |
| `on:` | **Triggers** — which events start it (`push`, `pull_request`, `workflow_dispatch` for a manual button…) |
| `jobs:` | One or more jobs; each runs on its own runner |
| `runs-on:` | The machine type, e.g. `ubuntu-latest` |
| `services:` | Extra containers (like a DB) started next to the job |
| `steps:` | Ordered list. A step either `uses:` a reusable **action** or `run:`s a shell command |

Reusable actions you'll use: `actions/checkout` (get the code) and `actions/setup-java` (install a JDK, optionally cache `~/.m2`). Pin them to a major version tag such as `@v5`; check their README for the latest major.

### 3. Service containers

A `services:` block is "Docker Compose inside CI". With `ports: ["5432:5432"]`, the database is reachable from your steps at `localhost:5432` — so your `application.yaml` defaults keep working unchanged. `options:` passes Docker flags such as `--health-cmd`, so GitHub waits until the DB is healthy.

### 4. `./mvnw -B verify`

- `-B` = **batch mode**: no colours/progress bars, cleaner CI logs.
- `verify` runs compile → test → package → integration checks. It's the standard "is everything OK?" goal.

### 5. Branch protection

A rule on `main` saying "PRs can only be merged if the CI check is green". This turns CI from "nice information" into a real safety net.

### Worked example (different domain: a library project **without** a database, Java 21)

```yaml
# .github/workflows/ci.yml in a *library* project — not FreshCart
name: CI

on:
  pull_request:
  push:
    branches: [ main ]

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - name: Check out code
        uses: actions/checkout@v5

      - name: Set up JDK 21
        uses: actions/setup-java@v5
        with:
          distribution: temurin
          java-version: '21'
          cache: maven

      - name: Build and test
        run: ./mvnw -B verify
```

And a **service container** example for a Redis cache (shape only — FreshCart needs PostgreSQL):

```yaml
    services:
      redis:
        image: redis:8
        ports:
          - 6379:6379
        options: >-
          --health-cmd "redis-cli ping"
          --health-interval 5s
          --health-timeout 3s
          --health-retries 10
```

For PostgreSQL you also need `env:` with `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` (same names as in Compose).

Badge markdown: `![CI](https://github.com/<owner>/<repo>/actions/workflows/ci.yml/badge.svg)`

### Common mistakes (error → cause)

| You see in the Actions log… | Usually because… |
|---|---|
| `./mvnw: Permission denied` (exit code 126) | The wrapper lost its executable bit (common when committed from Windows). Fix once: `git update-index --chmod=+x mvnw`, commit, push. |
| `error: release version 25 not supported` | `java-version` in setup-java doesn't match `<java.version>` in `pom.xml`. |
| `Connection to localhost:5432 refused` during tests | `ports:` missing in the service, or DB not ready (no health options). |
| `password authentication failed` | Service `env` values differ from what the app uses. |
| Workflow never starts | File not under `.github/workflows/`, wrong extension, or YAML error (GitHub shows it in the Actions tab). |
| `Invalid workflow file … mapping values are not allowed` | Indentation / missing space after `:`. |

---

## Step-by-step guide

1. Branch: `chore/SM-004-github-actions-ci`.
2. **Create `.github/workflows/ci.yml`** using the worked example as a base. Change the Java version to 25 and add a `postgres` service (image `postgres:18`, env, ports, health options).
3. **Make sure `mvnw` is executable in Git:** `git ls-files -s mvnw` → mode should start with `100755`. If it's `100644`, run `git update-index --chmod=+x mvnw`.
4. **Push and open a PR.** Go to the **Actions** tab or the PR's **Checks** section.
   ✅ *Check:* the job runs; expand each step and read the logs. "Initialize containers" should show postgres becoming healthy, and "Build and test" ends with `BUILD SUCCESS`.
5. **Prove it catches failures.** On the same branch, change your ping test to expect a wrong value, push.
   ✅ *Check:* ❌ on the PR; open the log and find the exact assertion message. Revert the change, push → ✔.
6. **Add the badge** to `README.md`.
7. **Protect `main`.** In GitHub: Settings → Rules/Branches → add a rule for `main`: require a pull request and require status check `build` (it appears in the list after it has run once).
   ✅ *Check:* the PR page now says "Required" next to the check.
8. Merge your PR (squash). From now on, **every ticket's Definition of Done includes green CI**.

## Hints

<details>
<summary>Hint 1 — where does the service "live"?</summary>

When the job runs directly on the runner (no `container:` key on the job) and you map `ports`, the service is reachable at `localhost:<host-port>`.
</details>

<details>
<summary>Hint 2 — the "options" line</summary>

`options:` is a single string of `docker create` flags. The `>-` YAML syntax lets you write it on several lines but joins them into one line.
</details>

<details>
<summary>Hint 3 — caching</summary>

`cache: maven` in setup-java caches `~/.m2/repository`. The first run downloads everything (slow); the second run should be noticeably faster. Compare the durations.
</details>

## Definition of done

- Workflow merged; CI green on the PR; branch protection active.
- README badge visible and green.
- PR description links to the failed run you caused on purpose (proof that CI works).

## Self-check before opening the PR

- [ ] Java version in CI == `<java.version>` in `pom.xml`.
- [ ] DB values in CI == values in `compose.yaml` == defaults in `application.yaml`.
- [ ] I saw CI fail once on purpose and read the log.
- [ ] I know where to find logs of a failed step.
