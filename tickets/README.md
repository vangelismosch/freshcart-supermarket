# FreshCart Tickets

This folder is the team's backlog. Every ticket is a Markdown file with two parts:

- **The ticket.** This is what the product owner wants, written the way you'd see it in Jira.
- **The lesson.** Your tech lead explains the concepts you need to understand before you start.

Tickets are released **one at a time**. A new ticket file appears here after the previous one is reviewed and merged.

---

## How to work a ticket

1. Read the **whole** ticket file before writing any code: the user story, the acceptance criteria and then the lesson.
2. If anything is unclear, **ask in chat before you start**. Asking good questions is part of the job, and some tickets are vague on purpose.
3. Create the branch named in the ticket and work there, never on `main`.
4. Go through the **Self-check** list at the bottom of the ticket.
5. Open a Pull Request using the template, then send the PR link (or your files plus `git log --oneline`) in chat.
6. I review the PR. You fix what's marked **Must change**, and once it's approved you merge it.
7. I ask you 1–2 interview questions about what you built, and then the next ticket is released.

### Chat commands

| Type | What happens |
|---|---|
| `HINT` | You get a nudge in the right direction, not the answer |
| `SOLUTION` | You get the full solution (only use this if you're truly stuck) |
| `SUBMIT` + link or code | I review your work like a real PR |

---

## Progress board

Status: ⬜ Not released · 🟦 In progress · 🟨 In review · ✅ Done

| Sprint | Ticket | Title | Type | Difficulty | Status |
|---|---|---|---|---|---|
| 0 | [SM-001](sprint-0-setup/SM-001-project-skeleton.md) | Repository and Spring Boot skeleton with a ping endpoint | DevOps | ⭐⭐ | 🟦 |
| 0 | SM-002 | *Released after SM-001* | | | ⬜ |
| 0 | SM-003 | *Released after SM-002* | | | ⬜ |

---

## Sprint roadmap

| Folder | Sprint | Focus |
|---|---|---|
| [`sprint-0-setup`](sprint-0-setup/) | 0 | Git workflow, project skeleton, Docker + PostgreSQL, first CI pipeline |
| [`sprint-1-crud-and-schema`](sprint-1-crud-and-schema/) | 1 | REST CRUD, entities, migrations, schema design |
| [`sprint-2-business-logic`](sprint-2-business-logic/) | 2 | Validation, carts and discounts, raw SQL (JOINs, aggregates) |
| [`sprint-3-auth-and-testing`](sprint-3-auth-and-testing/) | 3 | Spring Security, roles, unit and integration tests |
| [`sprint-4-performance-and-bugs`](sprint-4-performance-and-bugs/) | 4 | Indexes, EXPLAIN, N+1 queries, planted bugs |
| [`sprint-5-production-readiness`](sprint-5-production-readiness/) | 5 | Deployment, logging, documentation |
