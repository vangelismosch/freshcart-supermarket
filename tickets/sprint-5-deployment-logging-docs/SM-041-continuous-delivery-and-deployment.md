# SM-041 · Continuous delivery: publish the image and deploy

| Field | Value |
|---|---|
| **Task ID** | SM-041 |
| **Type** | DevOps |
| **Title** | Push versioned images to GitHub Container Registry on every merge, deploy to a hosting platform with an approval step and a smoke test |
| **Estimated difficulty** | ●●●●○ (4/5) |
| **Builds on** | SM-004, SM-037, SM-038, SM-039 |

## User story

As the **team**, we want **every merge to `main` to produce a deployable image, and a one-click (approved) deployment to production**, so that **releasing is boring, repeatable and reversible**.

## Acceptance criteria

- [ ] A workflow `.github/workflows/release.yml` runs on push to `main` **after tests pass** (either a job that `needs:` the test job, or a separate workflow triggered by CI's success).
- [ ] It builds the Docker image and pushes it to **GHCR** (`ghcr.io/<owner>/freshcart`) with tags `sha-<short-sha>` and `latest`, using a minimal-permission `GITHUB_TOKEN` (`packages: write`).
- [ ] A **deploy job** uses a GitHub **Environment** called `production` with **required reviewers** (you), so deployment waits for a manual approval.
- [ ] The app runs on a hosting platform of your choice that can run a container and provide PostgreSQL (e.g. Render, Fly.io, Railway, Koyeb, or a small VM with Docker Compose). **Check current free tiers and terms — they change often.** Document the choice in `docs/deployment.md`.
- [ ] All secrets (DB credentials, `JWT_SECRET`, platform API token) are stored as **GitHub Environment secrets** or platform secrets — nowhere in the repo or workflow file.
- [ ] After deploying, the job runs a **smoke test**: polls `/actuator/health/readiness` until UP (with a timeout), then calls `GET /api/v1/ping`. The job fails if either fails.
- [ ] `docs/deployment.md` contains: architecture sketch, how to deploy, how to **roll back** to a previous `sha-…` image, and how to run a migration-safe change (expand → contract, from SM-008).
- [ ] The README shows the production base URL (or explains why it's private).

---

## Lesson

### 1. CI vs CD

| | Continuous **Integration** | Continuous **Delivery** | Continuous **Deployment** |
|---|---|---|---|
| Every change… | is built and tested | produces a **releasable artifact** | is released **automatically** |
| Human step | — | approve the release | none |

We're doing **delivery** with a manual approval — common for teams starting out.

### 2. Images, registries and tags

- A **registry** stores images (Docker Hub, GHCR, ECR…). GHCR is free for public repos and integrated with GitHub permissions.
- **Tags** are labels. `latest` moves; `sha-abc1234` is **immutable** and tells you exactly which commit is running. Deploy by immutable tag → rollback = redeploy the previous tag.

### 3. Workflow building blocks (shape only)

```yaml
# library example — publish job
permissions:
  contents: read
  packages: write

jobs:
  publish:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v5
      - uses: docker/login-action@v3
        with:
          registry: ghcr.io
          username: ${{ github.actor }}
          password: ${{ secrets.GITHUB_TOKEN }}
      - uses: docker/metadata-action@v5
        id: meta
        with:
          images: ghcr.io/${{ github.repository_owner }}/library
          tags: |
            type=sha,prefix=sha-
            type=raw,value=latest
      - uses: docker/build-push-action@v6
        with:
          push: true
          tags: ${{ steps.meta.outputs.tags }}

  deploy:
    needs: publish
    environment: production          # waits for approval if reviewers are configured
    runs-on: ubuntu-latest
    steps:
      - run: echo "call your platform's deploy API/CLI here, using secrets.*"
```
Check each action's README for its current major version.

### 4. Database migrations during deploys

Flyway runs at app startup. During a rolling deploy, **old and new app versions run at the same time** against the **same** database. So a migration must be compatible with both: add columns as nullable first, backfill, switch code, and only remove old columns in a **later** release (expand → contract).

### 5. Smoke tests

A **smoke test** is a tiny check right after deploy: "does it start and answer?". It doesn't replace your test suite; it catches broken config, missing secrets and network issues.

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| `denied: permission_denied: write_package` | Missing `packages: write` permission, or the package is linked to another repo. |
| Image name rejected | GHCR names must be **lower-case** (`github.repository_owner` may contain capitals — lower-case it). |
| Deployed app crash-loops | A required env var/secret is missing on the platform (your SM-038 fail-fast message says which), or the DB URL format differs (many platforms give `postgres://…`, Spring needs `jdbc:postgresql://…`). |
| `pg_trgm` migration fails in production | The managed DB doesn't allow creating that extension for your user — check the platform docs. |
| Smoke test passes but users get errors | It checked only `/ping` — add a readiness check that includes the DB. |

---

## Step-by-step guide (short)

1. Branch `chore/SM-041-cd`.
2. Publish job → merge → see the package on GitHub (Packages tab).
3. Create the hosting app + managed Postgres manually first; deploy one image by hand; make it healthy.
4. Automate: environment + approval + deploy step + smoke test.
5. Practise a **rollback** to the previous tag. Write down how long it took.
6. `docs/deployment.md`. PR → CI ✔ → merge → approve → 🚀

## Hints

<details>
<summary>Hint 1 — polling health with a timeout in bash</summary>

A `for` loop with `curl -fsS … && exit 0` and `sleep 5`, ending with `exit 1` after N tries.
</details>

## Definition of done

Release workflow, deployed app, smoke test, deployment doc merged via PR. A production deploy happened through the pipeline.

## Self-check before opening the PR

- [ ] No secret appears in any file or log of the workflow run.
- [ ] I actually performed a rollback once.
