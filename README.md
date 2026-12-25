# Spring Check

> **Contributor giveaway:** get a pull request merged and get a free week of Claude Pro. 9 passes. [How it works →](https://github.com/Siddardha-CH/spring-check/issues/31)

Finds common beginner mistakes in Spring Boot projects and shows them on your pull request.

It is plain Java with no libraries, and it needs no API key. Your code is never sent anywhere.

## What it finds

| Rule | The mistake |
|---|---|
| [`hardcoded-secret`](docs/rules.md#hardcoded-secret) | A password, secret, token or API key written in `application.properties` or `application.yml` |
| [`field-injection`](docs/rules.md#field-injection) | `@Autowired` on a field instead of a constructor |
| [`private-transactional`](docs/rules.md#private-transactional) | `@Transactional` on a `private` method, which Spring ignores |
| [`private-async`](docs/rules.md#private-async) | `@Async` on a `private` method, which Spring ignores |
| [`missing-valid`](docs/rules.md#missing-valid) | `@RequestBody` without `@Valid` or `@Validated`, so validation annotations are skipped |
| [`request-mapping-any-method`](docs/rules.md#request-mapping-any-method) | `@RequestMapping` on a method without `method`, which accepts GET, POST, DELETE and the rest |
| [`system-out`](docs/rules.md#system-out) | `System.out.println` instead of a logger |
| [`open-requests`](docs/rules.md#open-requests) | `.anyRequest().permitAll()` leaving unmatched endpoints open to everyone |
| [`empty-catch`](docs/rules.md#empty-catch) | An empty catch block that silently ignores an exception |
| `plain-text-passwords` | `NoOpPasswordEncoder`, which stores passwords in plain text instead of hashing them 
| [`error-stacktrace`](docs/rules.md#error-stacktrace) | `server.error.include-stacktrace=always`, which sends stack traces to anyone who triggers an error |
| [`print-stack-trace`](docs/rules.md#print-stack-trace) | `e.printStackTrace()`, which skips the logger so errors are easy to miss in production |
| [`sql-concatenation`](docs/rules.md#sql-concatenation) | SQL built by adding a value to a string in the first argument of a call such as `queryForList` or `createQuery`, which lets user input change the query. A constant such as `TABLE_NAME` is flagged too. Not checked: calls that span several lines (including text blocks), and SQL built in a variable before the call |
| [`transactional-self-call`](docs/rules.md#transactional-self-call) | A `@Transactional` method called from inside its own class (`save(x)` or `this.save(x)`), which skips the proxy so no transaction starts. Misses calls when the name is overloaded or declared in two classes in one file, since it skips those names |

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
      - uses: Siddardha-CH/spring-check@v0.2.0
```

If your Spring project is in a subfolder, add its path:

```yaml
      - uses: Siddardha-CH/spring-check@v0.2.0
        with:
          path: backend
```

The check fails if it finds a problem.

Pinning a release tag like `@v0.2.0` keeps new rules from failing your build until you choose to update. See the [changelog](CHANGELOG.md) for what each release adds.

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

To list all available rules in alphabetical order without scanning any files:

```bash
java -cp out springcheck.Main --list-rules
```

## JSON output

Add `--format json` to print the problems as one JSON array, for editors and scripts:

```bash
java -cp out springcheck.Main --format json ../my-project
```

```json
[
  {"file": "src/main/resources/application.properties", "line": 6, "rule": "hardcoded-secret", "message": "..."}
]
```

Stdout holds only the array. The per-rule counts and the summary line go to stderr. The exit code is the same as the text format: 1 when problems are found, 0 when none are. GitHub annotations are printed only in the text format. `--format text` is the same as no flag, and `--list-rules --format json` prints the rule names as a JSON array. An unknown format prints an error and exits with code 2.

## SARIF for GitHub code scanning

`--format sarif` prints a [SARIF 2.1.0](https://docs.github.com/en/code-security/code-scanning/integrating-with-code-scanning/sarif-support-for-code-scanning) file. GitHub code scanning shows its problems under **Security → Code scanning** and on pull requests. The Action above does not write SARIF, so this workflow runs the tool directly. Run it from the repository root, so that each path in the file is relative to the repository. For a Spring project in a subfolder, replace `.` with that folder, such as `backend`.

```yaml
name: Spring Check SARIF
on: [push, pull_request]
permissions:
  contents: read
  security-events: write
jobs:
  check:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v7
      - uses: actions/setup-java@v6
        with:
          distribution: temurin
          java-version: 17
      - name: Get Spring Check
        run: git clone --depth 1 https://github.com/Siddardha-CH/spring-check.git "$RUNNER_TEMP/spring-check"
      - name: Compile Spring Check
        run: javac -d "$RUNNER_TEMP/classes" "$RUNNER_TEMP"/spring-check/src/springcheck/*.java
      - name: Run Spring Check
        run: java -cp "$RUNNER_TEMP/classes" springcheck.Main --format sarif . > spring-check.sarif
      - name: Upload to code scanning
        if: always()
        uses: github/codeql-action/upload-sarif@v4
        with:
          sarif_file: spring-check.sarif
```

The run step fails when problems are found, as the Action does. The upload step still runs, so the alerts appear anyway. As with JSON, stdout holds only the file and the counts go to stderr. `--list-rules` does not take `--format sarif`; that combination prints an error and exits with code 2. Code scanning must be enabled for the repository. The latest release, v0.2.0, has no SARIF output, so the workflow clones the default branch; once a release includes `--format sarif`, clone that tag instead. Pull requests from forks get a read-only token, so the upload cannot write their alerts.

## Ignoring a line

Add `spring-check:ignore` in a comment on the same line to skip a known exception:

```java
System.out.println("Starting"); // spring-check:ignore
```

```properties
app.demo.password=demo # spring-check:ignore
```

Add `spring-check:ignore-file` in a comment anywhere in the first 10 lines to skip a whole file:

```java
// spring-check:ignore-file
```

```properties
# spring-check:ignore-file
```

## Turning rules off for a project

To turn rules off for a whole project, add a file named `.spring-check` in the folder you check:

```
# rules this project does not use
disable=system-out,field-injection
```

The listed rules do not run. Several `disable=` lines add up. Spaces around `=` and commas are fine, and blank lines and lines starting with `#` are ignored. A comment must be on its own line. An unknown rule name, or any line that is not `disable=...`, stops the run with a message and exit code 2, so a typo cannot quietly leave a rule on. Rule names are listed by `--list-rules`. If you give a single file instead of a folder, no `.spring-check` is read.

## Limits

Spring Check reads your code line by line, so it can miss problems or flag something that is fine. It is a helper, not a security scanner. If you find a wrong result, please open an issue.

## Contributing

Beginners are welcome. Each rule is one small Java class, so adding one makes a good first pull request. Start with [CONTRIBUTING.md](CONTRIBUTING.md).

Built with help from Claude. Licensed under [MIT](LICENSE).
