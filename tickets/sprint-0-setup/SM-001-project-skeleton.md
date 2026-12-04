# SM-001 — Repository and Spring Boot skeleton with a ping endpoint

| Field | Value |
|---|---|
| **Type** | DevOps |
| **Sprint** | 0 — Setup |
| **Difficulty** | ⭐⭐☆☆☆ (2/5) |
| **Branch** | `feature/SM-001-project-skeleton` |
| **Status** | 🟦 In progress |

---

## Part 1 — The ticket

### User story

As a **developer on the FreshCart team**, I want **a version-controlled Spring Boot project that starts and responds to a health ping**, so that **the whole team has a working base to build features on**.

### Acceptance criteria

1. A GitHub repository named `freshcart-supermarket` exists, and `main` is the default branch.
2. The project uses **Java 25** and **Maven**, with the Maven Wrapper included. *(Provided in the skeleton.)*
3. The base package is `com.<yourname>.freshcart`. *(The skeleton uses `com.example.freshcart`, so rename it.)*
4. `./mvnw spring-boot:run` starts the app on port **8080** without errors.
5. `GET /api/v1/ping` returns **HTTP 200** with this body:
   ```json
   { "status": "ok", "service": "freshcart" }
   ```
6. At least **one automated test** calls `/api/v1/ping` and checks both the status code and the `status` field in the body.
7. `./mvnw verify` passes locally.
8. `.gitignore` excludes build output, IDE files **and any `.env` files**.
9. The root `README.md` contains a one-paragraph project description, the prerequisites, how to run the app and how to run the tests.
10. **Git workflow:**
    - The unchanged skeleton is the first commit on `main`.
    - All of your own work happens on the branch `feature/SM-001-project-skeleton`.
    - Commits follow the format `SM-001: <short imperative description>`.
    - A Pull Request into `main` is open, and it is **not merged before approval**.

### Definition of done

- [ ] All acceptance criteria are met
- [ ] Test written and passing
- [ ] PR description filled in using the template (What / Why / How to test / Notes)
- [ ] `./mvnw verify` passes locally (CI arrives in SM-003)

### Hints

🔒 Hidden. Type `HINT` in chat.

---

## Part 2 — The lesson

### 1. What Spring Boot actually does for you

**Spring Framework** is a large toolbox. It handles dependency injection, web handling, data access, security and more. On its own it needs a lot of configuration.

**Spring Boot** sits on top of it and makes three decisions for you:

- **Starters.** You add one dependency, such as `spring-boot-starter-webmvc`, and get a tested set of libraries that work together: Spring MVC, an embedded Tomcat server and Jackson for JSON.
- **Auto-configuration.** Boot sees which libraries are on the classpath and configures sensible defaults. If Tomcat is there, it starts a web server on port 8080.
- **An embedded server.** The app is just a `main` method. There's no separate Tomcat to install, so the app *contains* its server.

#### Tour of the skeleton

| File | What it's for |
|---|---|
| `pom.xml` | The Maven build file: project name, Java version, dependencies and plugins |
| `mvnw` + `.mvn/wrapper/` | The Maven Wrapper, which runs a fixed Maven version without installing Maven |
| `src/main/java/.../FreshcartApplication.java` | The entry point. `@SpringBootApplication` turns on auto-configuration and component scanning |
| `src/main/resources/application.properties` | App configuration (port, app name, and later the database URL) |
| `src/test/java/.../FreshcartApplicationTests.java` | A smoke test that checks the app context starts |
| `.gitignore` | Files Git must never track |
| `.gitattributes` | Line-ending rules, so `mvnw` doesn't break when Windows colleagues check it out |
| `.github/pull_request_template.md` | GitHub pre-fills every new PR description with this |

> **Remember:** `src/main/...` is shipped code and `src/test/...` is test code. Test code never goes into the final JAR.

### 2. Maven and the build lifecycle

Maven runs the build in a fixed order of **phases**. When you run a phase, every phase before it runs too.

| Phase | What happens |
|---|---|
| `validate` | Checks that the project is correct |
| `compile` | Compiles `src/main/java` |
| `test` | Compiles and runs tests in `src/test/java` |
| `package` | Builds the JAR in `target/` |
| `verify` | Runs extra checks on the package. **This is the "is everything green?" command** |

So `./mvnw verify` means compile, then test, then package, then verify. If any test fails, the build stops.

**Why the wrapper?** If you use `mvn` and your teammate uses `mvn`, you might have different Maven versions and get different results. `./mvnw` downloads the exact version pinned in `.mvn/wrapper/maven-wrapper.properties`, so everyone (CI included) builds the same way.

Useful commands:

```bash
./mvnw verify              # full build + tests
./mvnw test                # just run the tests
./mvnw spring-boot:run     # start the app
./mvnw clean verify        # delete target/ first, then build from scratch
```

### 3. How an HTTP request reaches your code

```
Browser / Postman
      │  GET /api/v1/ping
      ▼
Embedded Tomcat (port 8080)
      ▼
DispatcherServlet  ── Spring's front desk: "which method handles this URL?"
      ▼
Your controller method
      ▼
Return value  ──► Jackson converts it to JSON  ──► HTTP response
```

The key pieces:

- **`@RestController`** marks a class as a web controller whose return values are written straight into the response body (as JSON). Compare `@Controller`, which is used for server-rendered HTML pages.
- **`@RequestMapping`** on a class sets a URL prefix shared by every method in it.
- **`@GetMapping`** on a method says "this method handles GET requests for this path". There are matching annotations for POST, PUT, DELETE and PATCH.
- **Component scanning:** `@SpringBootApplication` scans **its own package and every subpackage** for annotated classes. A controller *outside* that package tree is silently ignored, and you get a 404 with no error message. This is one of the most common beginner bugs.

#### Returning JSON with records

Jackson turns a Java object's fields into JSON keys. A Java **record** is ideal for this, because it's an immutable data carrier written in one line.

```java
// An example that is NOT part of this ticket:
public record WeatherReport(String city, int temperature) {}

// Returning new WeatherReport("Athens", 18) from a controller produces:
// { "city": "Athens", "temperature": 18 }
```

Think about where a record like this should live. In its own file? In which package? There's no single right answer, but be ready to explain your choice in the PR.

### 4. Your first test

**Why write tests at all?** A test is a promise that's checked automatically. Without tests, every change means someone has to click through the app by hand. With tests, `./mvnw verify` tells you in seconds whether you broke something.

**Two kinds of Spring tests you'll meet:**

| | `@SpringBootTest` | `@WebMvcTest` (a "slice" test) |
|---|---|---|
| What it loads | The **whole** application | Only the web layer (controllers, JSON) |
| Speed | Slower | Faster |
| Use it for | "Does everything work together?" | "Does this controller behave correctly?" |

**MockMvc** lets a test send a *fake* HTTP request to your controllers **without starting a real server**, and then check the response: the status code, headers and JSON fields.

Every good test has the same three-part shape, called **Arrange, Act, Assert**:

1. **Arrange:** set up what the test needs.
2. **Act:** do the one thing being tested (send the request).
3. **Assert:** check the result (the status is 200 and `status` equals `"ok"`).

Good test names describe behaviour, not methods. For example, `pingReturnsOkStatus` tells you more than `testPing`.

> **Try this:** once your test passes, break your controller on purpose (change `"ok"` to `"OK"`) and run the tests. If the test doesn't go red, it isn't testing anything. Put it back afterwards.

### 5. The Git workflow we use

```
main      ●───────────────────────────────●  (merge after approval)
           \                             /
feature/    ●──────●──────●─────────────●
SM-001     commit commit commit   Pull Request + review
```

**Rules on this team:**

- `main` always works. Nobody commits to it directly after the initial commit.
- One ticket means one branch: `feature/SM-xxx-short-description`.
- Commit messages follow `SM-001: Add ping endpoint`. Use the imperative mood ("Add", not "Added"), the way you'd finish the sentence *"If applied, this commit will…"*.
- **Small commits** that each do one thing. A reviewer should be able to read your history like a story.

#### Git cheat sheet (the order is up to you)

```bash
git init                         # start tracking a folder
git status                       # what changed? (run this constantly)
git add <file>                   # stage a change
git commit -m "message"          # save staged changes as a commit
git branch -M main               # rename the current branch to main
git switch -c <branch-name>      # create a branch and switch to it
git remote add origin <url>      # connect to a GitHub repo
git push -u origin <branch>      # upload a branch (-u remembers where to push)
git log --oneline                # compact history
git diff                         # see unstaged changes line by line
```

#### What makes a good Pull Request

A PR description is written for a reviewer who has 5 minutes and no context. It answers:

- **What** changed? (a short summary)
- **Why?** (link the ticket)
- **How do I test it?** (exact steps or commands)
- **Notes:** anything you're unsure about, or anything you'd like the reviewer to look at closely.

Writing *"I wasn't sure whether X or Y"* is a strength, not a weakness. Reviewers trust juniors who flag their doubts.

### 6. Common pitfalls

| Symptom | Likely cause |
|---|---|
| `release version 25 not supported` | Your `JAVA_HOME` points to an older JDK. Check `java -version` |
| `Port 8080 was already in use` | Another app (or an old run) is still running |
| 404 on `/api/v1/ping` while the app runs fine | The controller is outside the main class's package, or the path has a typo |
| `permission denied: ./mvnw` | Run `chmod +x mvnw` |
| Accidentally committed `target/` or `.idea/` | `.gitignore` was added too late. Ask in chat how to untrack files |

---

## Part 3 — Your steps

- [ ] Unzip the skeleton, then run `./mvnw verify` once *before* changing anything, to prove the starting point works
- [ ] Rename the base package to `com.<yourname>.freshcart` (use your IDE's refactor tool, not find-and-replace)
- [ ] Create the GitHub repo and make the initial commit on `main`
- [ ] Create your feature branch
- [ ] Add `.env` to `.gitignore`
- [ ] Build the ping endpoint
- [ ] Write the test for it, and watch it fail once on purpose
- [ ] Write the README
- [ ] Check the endpoint manually in Postman (or with `curl localhost:8080/api/v1/ping`)
- [ ] Push and open the PR

## Self-check before submitting

- [ ] `./mvnw clean verify` is green
- [ ] `git log --oneline` shows only `SM-001: ...` commits on top of the initial commit
- [ ] Nothing from `target/`, `.idea/` or `.DS_Store` is tracked (`git ls-files` to check)
- [ ] I can explain every line I wrote, and every file in the project, without notes
- [ ] The PR description has all four sections filled in

## Submission

Send `SUBMIT` in chat with your PR link, or with your changed files plus the output of `git log --oneline`.

---

## Review log

*Filled in after review: what was good, what had to change, and the interview questions.*
