# SM-042 · README, architecture decisions and the v1.0.0 release

| Field | Value |
|---|---|
| **Task ID** | SM-042 |
| **Type** | Docs |
| **Title** | Portfolio-ready README, ADRs, contributing guide, changelog, and a tagged GitHub release |
| **Estimated difficulty** | ●●○○○ (2/5) |
| **Builds on** | everything 🎓 |

## User story

As a **new developer joining FreshCart** (or a **hiring manager** looking at your GitHub), I want **to understand what the project does, how it's built, why key decisions were made, and how to run it — in 10 minutes**, so that **I can contribute (or judge your work) quickly**.

## Acceptance criteria

- [ ] `README.md` contains: one-paragraph overview; feature list by user type; **architecture diagram** (Mermaid); tech stack; quick start (Compose + dev profile, < 5 commands); running tests; links to API docs, configuration, deployment, ADRs; CI badge; status of the live deployment.
- [ ] `docs/adr/` contains **at least 3 ADRs** (Architecture Decision Records) in a consistent format, e.g.: *JWT with HMAC instead of server sessions*, *Flyway + `ddl-auto=validate` instead of Hibernate-generated schema*, *Raw SQL with JdbcClient for reports* — plus one of your own choice (e.g. how you fixed SM-034).
- [ ] `CONTRIBUTING.md`: branch naming, commit messages, PR process, Definition of Done, how to run checks locally.
- [ ] `CHANGELOG.md` in "Keep a Changelog" style with a `1.0.0` section summarising features per sprint.
- [ ] An **annotated Git tag** `v1.0.0` on `main` and a **GitHub Release** with notes.
- [ ] (For you, not committed) `interview-notes.md` outside the repo: 3 stories in STAR format from this project (a bug you hunted, a design decision, something you'd do differently).

---

## Lesson

### 1. ADRs — why, not just what

Code shows **what** you did; ADRs capture **why**, including the options you rejected. Six months later, nobody remembers why reports use raw SQL — the ADR does.

```markdown
# ADR-002: Store the book reservation queue in the database   (library example)

Status: Accepted · Date: 2026-…

## Context
What problem, what constraints?

## Options considered
1. …  (pros / cons)
2. …

## Decision
We chose … because …

## Consequences
What gets easier, what gets harder, what we must watch.
```

### 2. Semantic versioning and tags

`MAJOR.MINOR.PATCH`: breaking API change → MAJOR; new backwards-compatible feature → MINOR; bug fix → PATCH.

```bash
git checkout main && git pull
git tag -a v1.0.0 -m "FreshCart 1.0.0"
git push origin v1.0.0
git log --oneline v1.0.0~20..v1.0.0     # see what went into it
```
An **annotated** tag (`-a`) stores author, date and message — use those for releases.

### 3. A README that works

Write for someone **in a hurry**: what is it → how do I run it → where's more. Put the commands in copy-pasteable blocks and **test them on a fresh clone** (on the other OS if you can — macOS *and* Windows).

---

## Step-by-step guide (short)

1. Branch `docs/SM-042-readme-release`.
2. Fresh-clone the repo into a temp folder and follow your own quick start. Fix every step that doesn't work.
3. Write ADRs, CONTRIBUTING, CHANGELOG, README.
4. PR → CI ✔ → merge. Tag, push tag, create the GitHub Release.
5. Write your interview notes. 🎉 You've built and shipped a real backend.

## Hints

<details>
<summary>Hint 1 — the architecture diagram</summary>

Keep it to one level: Client → API (Spring Boot: controllers / services / repositories) → PostgreSQL; side boxes for GitHub Actions → GHCR → hosting platform.
</details>

## Definition of done

Docs merged, `v1.0.0` tagged, GitHub Release published.

## Self-check before opening the PR

- [ ] The quick start works on a fresh clone.
- [ ] Each ADR lists at least two options.
- [ ] I can explain every ADR out loud in 2 minutes — that's interview practice.
