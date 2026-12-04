# SM-001 · Finish the skeleton: first endpoint, first test, first PR

| Field | Value |
|---|---|
| **Task ID** | SM-001 |
| **Type** | Feature |
| **Title** | Finish the skeleton: add a `/api/v1/ping` endpoint, a test for it, and open your first PR |
| **Estimated difficulty** | ●○○○○ (1/5) |
| **Builds on** | — (first ticket) |

## User story

As a **developer on the FreshCart team**, I want **a tiny "ping" endpoint that proves the app is running**, so that **I (and later our CI and monitoring) can check the API is alive with one HTTP call**.

## Acceptance criteria

- [ ] The app starts with `./mvnw spring-boot:run` (macOS) / `.\mvnw.cmd spring-boot:run` (Windows) without errors.
- [ ] `GET http://localhost:8080/api/v1/ping` returns **HTTP 200** with JSON body:
  ```json
  { "status": "ok", "app": "freshcart" }
  ```
- [ ] The value of `"app"` is read from the `spring.application.name` property (not hard-coded in the controller).
- [ ] The controller lives in package `com.yourname.freshcart.ping` (replace `yourname` with your package name).
- [ ] There is an automated test that calls `/api/v1/ping` and checks the status code and both JSON fields.
- [ ] `./mvnw verify` passes locally.
- [ ] The work is done on a branch `feature/SM-001-ping-endpoint` and merged into `main` through a Pull Request (PR) on GitHub.

---

## Lesson

### 1. What are Spring and Spring Boot, really?

**Spring** is a framework that *creates and connects your objects for you*. Normally you write `new ProductService(new ProductRepository(...))` yourself. In Spring you write the classes, put an annotation on them, and Spring builds them and plugs them into each other.

- The objects Spring manages are called **beans**.
- The thing that holds all beans is the **application context** (think: a big `Map<Type, Object>` that Spring fills at startup).
- Giving a bean the other beans it needs is called **dependency injection (DI)**.

**Spring Boot** sits on top of Spring and removes setup work:

| Without Boot | With Boot |
|---|---|
| Install and configure a Tomcat server | Tomcat is **embedded**; your app is just a `main` method |
| Write lots of configuration classes | **Auto-configuration**: Boot looks at your dependencies and configures sensible defaults |
| Pick 15 compatible library versions | **Starters**: one dependency (e.g. `spring-boot-starter-webmvc`) brings a tested set of libraries |

Analogy: Spring is a fully equipped kitchen; Spring Boot is the kitchen *with a chef who already set out the pans* based on what ingredients (dependencies) you bought.

> **Spring Boot 4 note:** In Boot 4 the starters are split into smaller modules, and **every starter has a matching test starter**. The web starter is now called `spring-boot-starter-webmvc` (the old `spring-boot-starter-web` name is deprecated), and its test companion is `spring-boot-starter-webmvc-test`. You will see this "starter + test-starter" pair again and again.

### 2. `@SpringBootApplication` — the front door

Open the class with `main` (something like `FreshcartApplication`). You'll see:

```java
@SpringBootApplication
public class FreshcartApplication {
    public static void main(String[] args) {
        SpringApplication.run(FreshcartApplication.class, args);
    }
}
```

`@SpringBootApplication` = three annotations in one:

1. `@Configuration` – this class may define beans.
2. `@EnableAutoConfiguration` – turn on Boot's "configure things for me".
3. `@ComponentScan` – **scan this package and all sub-packages** for classes annotated with `@Component`, `@Service`, `@Repository`, `@RestController`, … and make beans from them.

⚠️ Point 3 is the #1 beginner trap: if your controller is in a package that is **not below** `com.yourname.freshcart`, Spring never finds it and you get a 404.

```
com.yourname.freshcart            <- FreshcartApplication lives here
├── ping                          <- ✅ scanned
│   └── PingController
└── product                       <- ✅ scanned
com.yourname.other                <- ❌ NOT scanned
```

### 3. `@RestController` and `@GetMapping`

- `@RestController` marks a class whose methods handle HTTP requests and whose return values are written **directly into the response body** (as JSON by default).
- `@RequestMapping("/api/v1/...")` on the class sets a common URL prefix.
- `@GetMapping("/path")` on a method says: "call me for `GET` requests to this path".
- Returning a Java **record** is the easiest way to produce JSON: Spring uses the **Jackson** library to turn `record Greeting(String message)` into `{"message": "..."}`.

### 4. `@Value` — reading configuration

`src/main/resources/application.properties` (or `.yaml`) holds configuration. You can inject a property into a bean:

```java
public SomeController(@Value("${spring.application.name}") String appName) { ... }
```

`${...}` is a **placeholder** that Spring replaces with the property value at startup.

### 5. Testing a controller with `@WebMvcTest` + `MockMvc`

A **test slice** starts only *part* of Spring. `@WebMvcTest(SomeController.class)` starts just the web layer for that one controller: fast, and no database needed.

**MockMvc** lets you fire fake HTTP requests at your controller *without starting a real server*:

```
Your test ──perform(get("/x"))──▶ MockMvc ──▶ DispatcherServlet ──▶ Your controller
          ◀──andExpect(...)────── fake HTTP response ◀────────────────┘
```

### 6. Git: branch → commit → push → Pull Request

```
main      ●───────────────●  (merge)
           \             /
feature     ●──●──●─────     feature/SM-001-ping-endpoint
```

- A **branch** is your own line of work. `main` stays clean and working.
- A **commit** is a saved snapshot with a message.
- **Push** uploads your branch to GitHub.
- A **Pull Request (PR)** asks "please merge my branch into main" and is where review happens.

We'll use this convention for the whole project:

| Thing | Convention | Example |
|---|---|---|
| Branch | `feature/SM-xxx-short-name`, `bugfix/SM-xxx-...`, `chore/SM-xxx-...` | `feature/SM-001-ping-endpoint` |
| Commit message | `SM-xxx: imperative summary` | `SM-001: add ping endpoint` |
| PR title | `SM-xxx: Ticket title` | `SM-001: Add ping endpoint` |

### Worked example (different domain: a library app)

Imagine a library app with base package `com.example.library`. We want `GET /api/v1/greeting` → `{"message":"Welcome to BookNook"}` where the library name comes from a property `library.name=BookNook`.

```java
package com.example.library.greeting;

// imports omitted

@RestController
@RequestMapping("/api/v1")
public class GreetingController {

    private final String libraryName;

    // Constructor injection: Spring calls this constructor and passes the property value
    public GreetingController(@Value("${library.name}") String libraryName) {
        this.libraryName = libraryName;
    }

    @GetMapping("/greeting")
    public GreetingResponse greeting() {
        return new GreetingResponse("Welcome to " + libraryName);
    }

    public record GreetingResponse(String message) {}
}
```

And its test:

```java
package com.example.library.greeting;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(GreetingController.class)
class GreetingControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    void greetingReturnsWelcomeMessage() throws Exception {
        mockMvc.perform(get("/api/v1/greeting"))
               .andExpect(status().isOk())
               .andExpect(jsonPath("$.message").value("Welcome to BookNook"));
    }
}
```

`jsonPath("$.message")` means "the `message` field at the root (`$`) of the JSON".

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| `404 Not Found` / Whitelabel Error Page for your URL | Controller is outside the base package, a typo in the path, or you forgot `@RestController`. |
| `Could not resolve placeholder 'x' in value "${x}"` | The property name in `@Value` doesn't exist in `application.properties` (typo?). |
| `Port 8080 was already in use` | Another app (or a previous run of yours) is still running. Stop it, or temporarily run with `--server.port=8081`. |
| `cannot find symbol ... WebMvcTest` / package does not exist | The test dependency `spring-boot-starter-webmvc-test` is missing from `pom.xml`, **or** you imported the old Boot 3 package. In Boot 4 it's `org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest`. |
| `./mvnw: Permission denied` (macOS) | The wrapper isn't executable: `chmod +x mvnw`. |
| On Windows, `curl` prints weird PowerShell output | In Windows PowerShell `curl` is an alias for `Invoke-WebRequest`. Use `curl.exe` instead. |
| `release version 25 not supported` | Maven is running with an older JDK. Check `java -version` and `JAVA_HOME`. |

---

## Step-by-step guide

1. **Check your tools.**
   - `java -version` → should say `25`.
   - `git --version` → any recent version.
   - In the project folder: `./mvnw -v` (macOS) / `.\mvnw.cmd -v` (Windows).
   ✅ *Check:* Maven prints its version **and** "Java version: 25…". If the Java version is wrong, fix `JAVA_HOME` before continuing.

2. **Get the latest `main` and create your branch.**
   ```bash
   git checkout main
   git pull
   git checkout -b feature/SM-001-ping-endpoint
   ```
   ✅ *Check:* `git status` says `On branch feature/SM-001-ping-endpoint`.

3. **Look at `pom.xml`.** Find the `<parent>` (Spring Boot version), `<java.version>`, and `<dependencies>`. Make sure you have:
   - `spring-boot-starter-webmvc` (or the deprecated `spring-boot-starter-web`; if so, rename it to `-webmvc`),
   - test-scoped `spring-boot-starter-webmvc-test`.
   ✅ *Check:* `./mvnw -q dependency:tree | grep webmvc` (macOS) shows both. On Windows just run `.\mvnw.cmd dependency:tree` and search the output.

4. **Run the empty app.** `./mvnw spring-boot:run`
   ✅ *Check:* the log ends with something like `Started FreshcartApplication in 1.9 seconds`. Open `http://localhost:8080` — a "Whitelabel Error Page" (404) is *expected*: the server works, there's just no endpoint yet. Stop with `Ctrl+C`.

5. **Check `spring.application.name`** in `src/main/resources/application.properties`. It should be `freshcart`.

6. **Create the controller** in a new package `...freshcart.ping`. Use the worked example as a pattern: constructor-inject the app name, return a record with `status` and `app`.

7. **Run and call it.**
   ```bash
   curl -i http://localhost:8080/api/v1/ping        # macOS
   curl.exe -i http://localhost:8080/api/v1/ping    # Windows
   ```
   ✅ *Check:* `HTTP/1.1 200`, `Content-Type: application/json`, and the expected body. (You can also use Postman.)

8. **Write the test** in `src/test/java/.../ping/PingControllerTest.java` (same package as the controller, but under `src/test`). Check status 200, `$.status`, and `$.app`.

9. **Run all tests:** `./mvnw verify`
   ✅ *Check:* `BUILD SUCCESS` and `Tests run: X, Failures: 0, Errors: 0`. Then **break the test on purpose** (expect `"pong"` instead of `"ok"`), run again, read the failure message, and fix it back. Seeing a test fail is how you know it really tests something.

10. **Commit and push.**
    ```bash
    git add .
    git status                       # read it! only your files should be staged
    git commit -m "SM-001: add ping endpoint with MockMvc test"
    git push -u origin feature/SM-001-ping-endpoint
    ```
    ✅ *Check:* GitHub shows a yellow banner "feature/SM-001-ping-endpoint had recent pushes — Compare & pull request".

11. **Open the PR.** Fill in the template (what, why, how to test). Review your own diff in the "Files changed" tab like a reviewer would. Then merge it (squash merge is a good default) and delete the branch.
    ✅ *Check:* `git checkout main && git pull` — your controller is now on `main`.

## Hints

<details>
<summary>Hint 1 — "my endpoint returns 404"</summary>

Check three things in this order: (1) is the package of your controller *below* the package of the `@SpringBootApplication` class? (2) does the class have `@RestController`? (3) does the full path (class `@RequestMapping` + method `@GetMapping`) really add up to `/api/v1/ping`?
</details>

<details>
<summary>Hint 2 — "where does the app name come from in a @WebMvcTest?"</summary>

`@WebMvcTest` still loads `application.properties`, so `@Value("${spring.application.name}")` works in the test too. If the test fails with "Could not resolve placeholder", the property name is misspelled somewhere.
</details>

<details>
<summary>Hint 3 — "my JSON has the wrong field names"</summary>

Jackson uses the record **component names** as JSON field names. A record `Foo(String status, String app)` becomes `{"status":..., "app":...}`.
</details>

## Definition of done

- Code is on `main`, merged through a PR (no direct pushes to `main`).
- Test written and green: `./mvnw verify` → `BUILD SUCCESS`.
- PR description filled in using the template.
- (CI doesn't exist yet — it arrives in SM-004.)

## Self-check before opening the PR

- [ ] I ran `./mvnw verify` right before pushing.
- [ ] I saw my test **fail** once when I broke it on purpose.
- [ ] `git status` showed no unwanted files (e.g. `target/`, `.idea/`, `.vscode/`, `.DS_Store`). If it did, add them to `.gitignore`.
- [ ] My commit message starts with `SM-001:`.
- [ ] I can explain in one sentence what `@SpringBootApplication` does.
