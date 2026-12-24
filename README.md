# Spring Check

> **Contributor giveaway:** get a pull request merged and get a free week of Claude Pro. 9 passes. [How it works →](https://github.com/Siddardha-CH/spring-check/issues/31)

Finds common beginner mistakes in Spring Boot projects and shows them on your pull request.

It is plain Java with no libraries, and it needs no API key. Your code is never sent anywhere.

## What it finds

| Rule | The mistake |
|---|---|
| `hardcoded-secret` | A password, secret, token or API key written in `application.properties` or `application.yml` |
| `field-injection` | `@Autowired` on a field instead of a constructor |
| `private-transactional` | `@Transactional` on a `private` method, which Spring ignores |
| `transactional-self-call` | Calling a `@Transactional` method in the same class, which skips Spring's proxy (line-by-line check; can miss overloaded methods and treats multiple classes in one file together) |
| `missing-valid` | `@RequestBody` without `@Valid` or `@Validated`, so validation annotations are skipped |
| `system-out` | `System.out.println` instead of a logger |
| `open-requests` | `.anyRequest().permitAll()` leaving unmatched endpoints open to everyone |
| `empty-catch` | An empty catch block that silently ignores an exception |

A default value counts too: `${API_KEY:my-real-key}` still puts the key in your repo.

## Use it on GitHub

Create `.github/workflows/spring-check.yml` in your project:

```yaml
name: Spring Check
on: [push, pull_request]
permissions:
  contents: read
jobs:
  check:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v7
      - uses: Siddardha-CH/spring-check@main
```

If your Spring project is in a subfolder, add its path:

```yaml
      - uses: Siddardha-CH/spring-check@main
        with:
          path: backend
```

The check fails if it finds a problem.

## Use it on your computer

You need Java 17 or later.

```bash
git clone https://github.com/Siddardha-CH/spring-check.git
cd spring-check
javac -d out src/springcheck/*.java
java -cp out springcheck.Main ../my-project
```

Example output:

```
src/main/resources/application.properties:6 [hardcoded-secret] spring.datasource.password has its value in the file. Read it from an environment variable, like ${MY_SECRET}.
1 problem(s) found
```

## Ignoring a line

Add `spring-check:ignore` in a comment on the same line to skip a known exception:

```java
System.out.println("Starting"); // spring-check:ignore
```

```properties
app.demo.password=demo # spring-check:ignore
```

## Limits

Spring Check reads your code line by line, so it can miss problems or flag something that is fine. It is a helper, not a security scanner. If you find a wrong result, please open an issue.

## Contributing

Beginners are welcome. Each rule is one small Java class, so adding one makes a good first pull request. Start with [CONTRIBUTING.md](CONTRIBUTING.md).

Built with help from Claude. Licensed under [MIT](LICENSE).
