# Fixing Spring Check findings

Each example shows a small change that addresses the named finding, not a complete application. Java snippets assume the usual Spring, Jakarta Validation, and SLF4J imports. Configuration snippets belong in `application.properties` unless otherwise noted.

## hardcoded-secret

Putting a credential in configuration can expose it to anyone who can read the repository or its history.

**Before**

```properties
spring.datasource.password=example-password
```

**After**

```properties
spring.datasource.password=${DB_PASSWORD}
```

Supply `DB_PASSWORD` from the deployment environment or a secret manager. Do not put the real value in a placeholder default, either. If a real credential was committed, rotate it.

## field-injection

Field injection hides a required dependency, so constructing the class outside Spring can leave the field unset.

**Before**

```java
@Service
class UserService {
    @Autowired
    private UserRepository repository;
}
```

**After**

```java
@Service
class UserService {
    private final UserRepository repository;

    UserService(UserRepository repository) {
        this.repository = repository;
    }
}
```

Spring injects a bean's single constructor automatically, and a unit test can pass a test repository directly.

## private-transactional

With Spring's default proxy-based transactions, a private annotated method is not intercepted and may run without the intended transaction.

**Before**

```java
@Service
class OrderService {
    @Transactional
    private void save(Order order) {
        repository.save(order);
    }
}
```

**After**

```java
@Service
class OrderService {
    @Transactional
    public void save(Order order) {
        repository.save(order);
    }
}
```

Call the public method through the injected Spring bean, rather than through a same-class call. If the caller is in the same class, move the transactional operation to a separate injected bean.

## private-async

A private method annotated with `@Async` cannot be intercepted by the usual Spring proxy, so its work may block the caller.

**Before**

```java
@Service
class MailService {
    @Async
    private void sendEmail(String to) {
        mailer.send(to);
    }
}
```

**After**

```java
@Service
class MailService {
    @Async
    public void sendEmail(String to) {
        mailer.send(to);
    }
}
```

Enable async processing with `@EnableAsync` and invoke the public method through an injected Spring bean. Self-invocation still bypasses the proxy.

## missing-valid

Without validation on the request body, constraints such as `@NotBlank` on the DTO are not automatically enforced by the controller.

**Before**

```java
@PostMapping("/users")
public User create(@RequestBody CreateUserRequest request) {
    return userService.create(request);
}
```

**After**

```java
@PostMapping("/users")
public User create(@Valid @RequestBody CreateUserRequest request) {
    return userService.create(request);
}
```

Use a validation provider (for example, Spring Boot's validation starter) and define constraints on the request DTO.

## request-mapping-any-method

A method-level mapping without an HTTP method restriction can route unexpected request methods to the same handler.

**Before**

```java
@RequestMapping("/users")
public List<User> users() {
    return userService.findAll();
}
```

**After**

```java
@GetMapping("/users")
public List<User> users() {
    return userService.findAll();
}
```

Choose the method matching the operation, or give `@RequestMapping` an explicit `method` value. A class-level path prefix does not by itself need a method restriction.

## system-out

Writing directly to standard output or error bypasses application logging configuration, including levels and structured formatting.

**Before**

```java
System.out.println("Saved user " + userId);
```

**After**

```java
log.info("Saved user {}", userId);
```

Use a logger such as SLF4J's `Logger`, initialized for the containing class.

## open-requests

A permissive default authorization rule lets unauthenticated clients reach every endpoint not matched by an earlier rule.

**Before**

```java
http.authorizeHttpRequests(auth -> auth
    .requestMatchers("/login", "/public/**").permitAll()
    .anyRequest().permitAll());
```

**After**

```java
http.authorizeHttpRequests(auth -> auth
    .requestMatchers("/login", "/public/**").permitAll()
    .anyRequest().authenticated());
```

Explicitly authorize only the intended public routes, and apply role or permission requirements to protected routes where needed.

## empty-catch

An empty catch block silently discards an error, which can leave the caller believing an operation succeeded.

**Before**

```java
try {
    repository.save(user);
} catch (RuntimeException e) {
}
```

**After**

```java
try {
    repository.save(user);
} catch (RuntimeException e) {
    log.error("Could not save user", e);
    throw e;
}
```

Choose an appropriate recovery action or propagate the exception; logging alone may not be sufficient. Avoid logging sensitive information.

## error-stacktrace

Always including stack traces in HTTP error responses can expose internal class names, code paths, and other implementation details to clients.

**Before**

```properties
server.error.include-stacktrace=always
```

**After**

```properties
server.error.include-stacktrace=never
```

Keep detailed diagnostics in restricted server logs rather than public error responses.

## print-stack-trace

Printing an exception directly to standard error bypasses normal application logging, making failures harder to trace and filter.

**Before**

```java
try {
    repository.save(user);
} catch (RuntimeException e) {
    e.printStackTrace();
}
```

**After**

```java
try {
    repository.save(user);
} catch (RuntimeException e) {
    log.error("Could not save user", e);
    throw e;
}
```

Use the exception as the final logger argument so the stack trace is retained in server logs, and propagate the failure if the caller must know about it.

## sql-concatenation

Adding a value to a SQL string lets the value change the query, so a user can read or change rows they should not reach.

**Before**

```java
jdbcTemplate.queryForList("select * from users where name = '" + name + "'");
```

**After**

```java
jdbcTemplate.queryForList("select * from users where name = ?", name);
```

Pass values as parameters (`?` or `:name`), and the driver keeps them apart from the SQL. Parameters cannot name a table or column, so pick those from a fixed list in your code rather than from user input.

## transactional-self-call

Spring adds transactions through a proxy around the bean. A call from inside the same class goes straight to the method, so the proxy never sees it and no transaction starts.

**Before**

```java
@Service
public class OrderService {
    public void importAll(List<Row> rows) {
        for (Row row : rows) {
            saveOne(row); // no transaction
        }
    }

    @Transactional
    public void saveOne(Row row) {
        // ...
    }
}
```

**After**

```java
@Service
public class OrderService {
    private final RowWriter rowWriter;

    public OrderService(RowWriter rowWriter) {
        this.rowWriter = rowWriter;
    }

    public void importAll(List<Row> rows) {
        for (Row row : rows) {
            rowWriter.saveOne(row);
        }
    }
}

@Service
public class RowWriter {
    @Transactional
    public void saveOne(Row row) {
        // ...
    }
}
```

Move the `@Transactional` method to another bean and call it through an injected reference, so the call goes through the proxy.

What it misses: the rule matches calls by name, so it skips a name that is declared more than once in the file (overloads, or the same name in two classes). It flags `name(` and `this.name(` only, not calls on other objects, and it does not mark every method when the class itself has `@Transactional`. A call from inside another `@Transactional` method is still flagged. That call often joins the caller's transaction, but a setting such as `propagation = REQUIRES_NEW` on the called method does not apply, so it is worth checking.

## open-in-view

`spring.jpa.open-in-view=true` keeps the JPA EntityManager and database connection bound to the whole HTTP request, including while the response or JSON is rendered. Under load this can exhaust the connection pool, and lazy loading outside services hides extra queries (`N+1`).

**Before**

```properties
spring.jpa.open-in-view=true
```

**After**

```properties
spring.jpa.open-in-view=false
```

Turn Open Session in View off (`false`) and fetch the associations your endpoints need inside transactional service methods before returning DTOs.
