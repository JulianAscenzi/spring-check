package springcheck;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public class Tests {
    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) throws IOException {
        hardcodedSecret();
        fieldInjection();
        privateTransactional();
        transactionalSelfCall();
        missingValid();
        systemOut();
        skipsBuildFolders();
        inlineIgnore();
        output();
        countByRule();
        emptyCatch();
        openRequests();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void hardcodedSecret() {
        Rule rule = new HardcodedSecretRule();
        String file = "src/main/resources/application.properties";
        finds("plain password", rule, file, "spring.datasource.password=abc123", 1);
        finds("secret as default value", rule, file, "app.api-key=${API_KEY:abc123}", 1);
        finds("quoted yaml secret", rule, "application.yml", "jwt:\n  secret: \"abc123\"", 2);
        findsNothing("environment variable", rule, file, "spring.datasource.password=${DB_PASSWORD}");
        findsNothing("empty default value", rule, file, "app.api-key=${API_KEY:}");
        findsNothing("empty value", rule, file, "spring.datasource.password=");
        findsNothing("commented line", rule, file, "#app.secret=abc123");
        findsNothing("other setting", rule, file, "app.jwt.expiration-ms=86400000");
        same("skips test settings", false, rule.checks("src/test/resources/application.properties"));
    }

    private static void fieldInjection() {
        Rule rule = new FieldInjectionRule();
        String file = "src/main/java/UserController.java";
        finds("field on next line", rule, file, "class A {\n    @Autowired\n    private UserService service;\n}", 2);
        finds("field on same line", rule, file, "@Autowired private UserService service;", 1);
        finds("field with qualifier", rule, file, "@Autowired\n@Qualifier(\"main\")\nprivate Map<String, User> users;", 1);
        findsNothing("constructor", rule, file, "@Autowired\npublic UserController(UserService service) {");
        findsNothing("setter", rule, file, "@Autowired\npublic void setService(UserService service) {");
        findsNothing("no annotation", rule, file, "private final UserService service;");
    }

    private static void privateTransactional() {
        Rule rule = new PrivateTransactionalRule();
        String file = "src/main/java/OrderService.java";
        finds("private method on next line", rule, file, "class A {\n    @Transactional\n    private void save() {\n    }\n}", 2);
        finds("private method on same line", rule, file, "@Transactional private void save() {", 1);
        finds("private method with options", rule, file, "@Transactional(readOnly = true)\nprivate List<String> findAll() {", 1);
        findsNothing("public method", rule, file, "@Transactional\npublic void save() {");
        findsNothing("protected method", rule, file, "@Transactional\nprotected void save() {");
        findsNothing("different annotation", rule, file, "@TransactionalEventListener\nprivate void onOrder() {");
    }

    private static void missingValid() {
        Rule rule = new MissingValidRule();
        String file = "src/main/java/UserController.java";
        finds("request body without valid", rule, file, "public User save(@RequestBody User user) {", 1);
        finds("valid only on another parameter", rule, file, "public User update(@Valid @PathVariable Long id, @RequestBody User user) {", 1);
        finds("request body with options and no valid", rule, file, "public User save(@RequestBody(required = false) User user) {", 1);
        findsNothing("valid before request body", rule, file, "public User save(@Valid @RequestBody User user) {");
        findsNothing("valid after request body", rule, file, "public User save(@RequestBody @Valid User user) {");
        findsNothing("valid after request body with options", rule, file, "public User save(@RequestBody(required = false) @Valid User user) {");
        findsNothing("validated before request body", rule, file, "public User save(@Validated @RequestBody User user) {");
        findsNothing("valid on previous line", rule, file, "public User save(\n    @Valid\n    @RequestBody User user) {");
        findsNothing("commented line", rule, file, "// public User save(@RequestBody User user) {");
    }

    private static void systemOut() {
        Rule rule = new SystemOutRule();
        String file = "src/main/java/UserService.java";
        finds("println", rule, file, "int a = 1;\nSystem.out.println(a);", 2);
        finds("err", rule, file, "System.err.println(\"bad\");", 1);
        findsNothing("comment", rule, file, "// System.out.println(a);");
        findsNothing("logger", rule, file, "log.info(\"saved\");");
    }

    private static void skipsBuildFolders() throws IOException {
        Path root = Files.createTempDirectory("spring-check-");
        try {
            Path source = root.resolve("src/main/java/Example.java");
            Files.createDirectories(source.getParent());
            Files.writeString(source, "System.out.println(1);");
            for (String folder : List.of("target", "build", "node_modules")) {
                Path directory = Files.createDirectory(root.resolve(folder));
                Files.copy(source, directory.resolve(source.getFileName()));
            }

            List<Path> reported = Main.check(root).stream().map(problem -> Path.of(problem.file())).toList();
            same("skips build folders", List.of(source), reported);
        } finally {
            try (var paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
    }

    private static void inlineIgnore() throws IOException {
        Path root = Files.createTempDirectory("spring-check-ignore-");
        try {
            Path javaFile = root.resolve("src/main/java/Example.java");
            Files.createDirectories(javaFile.getParent());
            Files.writeString(javaFile,
                    "System.out.println(\"Starting\"); // spring-check:ignore\n"
                            + "System.out.println(\"Flagged\");\n");

            Path propsFile = root.resolve("src/main/resources/application.properties");
            Files.createDirectories(propsFile.getParent());
            Files.writeString(propsFile,
                    "app.demo.password=demo # spring-check:ignore\n"
                            + "app.real.password=secret\n");

            List<String> reported = Main.check(root).stream()
                    .map(p -> Path.of(p.file()).getFileName() + ":" + p.line())
                    .toList();
            same("inline ignore skips marked lines",
                    List.of("Example.java:2", "application.properties:2"), reported);
        } finally {
            try (var paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
    }

    private static void countByRule() {
        Map<String, Integer> counts = Main.countByRule(List.of(
                new Problem("A.java", 1, "system-out", "Print"),
                new Problem("A.java", 2, "field-injection", "Injection"),
                new Problem("B.java", 3, "system-out", "Print")));
        same("counts problems across files", Map.of("field-injection", 1, "system-out", 2), counts);
        same("rules in alphabetical order", List.of("field-injection", "system-out"), List.copyOf(counts.keySet()));
        same("no counts without problems", Map.of(), Main.countByRule(List.of()));
    }

    private static void output() {
        Problem problem = new Problem("a,b.java", 3, "system-out", "50% done");
        same("text output", "a,b.java:3 [system-out] 50% done", Main.text(problem));
        same("GitHub output", "::error file=a%2Cb.java,line=3,title=system-out::50%25 done", Main.annotation(problem));
    }

    private static void finds(String name, Rule rule, String file, String code, int line) {
        same(name, List.of(line), linesFound(rule, file, code));
    }

    private static void findsNothing(String name, Rule rule, String file, String code) {
        same(name, List.of(), linesFound(rule, file, code));
    }

    private static List<Integer> linesFound(Rule rule, String file, String code) {
        return rule.run(file, Arrays.asList(code.split("\n"))).stream().map(Problem::line).toList();
    }

    private static void same(String name, Object expected, Object actual) {
        if (expected.equals(actual)) {
            passed++;
        } else {
            failed++;
            System.out.println("FAILED " + name + ": expected " + expected + " but got " + actual);
        }
    }

    private static void emptyCatch() {
        Rule rule = new EmptyCatchRule();
        String file = "src/main/java/UserService.java";

        finds("empty single-line catch", rule, file,
                "} catch (Exception e) {}", 1);

        finds("empty multiline catch", rule, file,
                "} catch (Exception e) {\n}", 1);

        findsNothing("non-empty catch", rule, file,
                "} catch (Exception e) {\n"
                        + "log.error(\"Could not save user\", e);\n}");
        findsNothing("incomplete catch at end of file", rule, file,
                "} catch (Exception e) {");
        findsNothing("commented catch", rule, file,
                "// catch (Exception e) {}");

    }

    private static void openRequests() {
        Rule rule = new OpenRequestsRule();
        String file = "src/main/java/SecurityConfig.java";

        finds("same-line anyRequest permitAll", rule, file, ".anyRequest().permitAll()", 1);
        finds("lambda style anyRequest permitAll", rule, file,
                "http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll());", 1);
        finds("multiline anyRequest permitAll", rule, file,
                "auth.anyRequest()\n    .permitAll();", 1);
        findsNothing("authenticated", rule, file, ".anyRequest().authenticated()");
        findsNothing("specific route permitAll", rule, file, ".requestMatchers(\"/login\").permitAll()");
        findsNothing("specific route multiline permitAll", rule, file,
                ".requestMatchers(\"/public/**\")\n    .permitAll()");
        findsNothing("commented line", rule, file, "// .anyRequest().permitAll()");
        same("skips test files", false, rule.checks("src/test/java/SecurityConfigTest.java"));
    }

    private static void transactionalSelfCall() {
        Rule rule = new TransactionalSelfCallRule();
        String file = "src/main/java/OrderService.java";

        finds("direct self-call to @Transactional method", rule, file,
                "public void importAll(List<Row> rows) {\n"
                        + "    for (Row row : rows) {\n"
                        + "        saveOne(row);\n"
                        + "    }\n"
                        + "}\n"
                        + "@Transactional\n"
                        + "public void saveOne(Row row) {}",
                3);

        finds("this.method() self-call to @Transactional method", rule, file,
                "public void importAll(List<Row> rows) {\n"
                        + "    this.saveOne(rows.get(0));\n"
                        + "}\n"
                        + "@Transactional(readOnly = false)\n"
                        + "public void saveOne(Row row) {}",
                2);

        findsNothing("call on another bean goes through proxy", rule, file,
                "public void importAll(List<Row> rows) {\n"
                        + "    orderService.saveOne(rows.get(0));\n"
                        + "}\n"
                        + "@Transactional\n"
                        + "public void saveOne(Row row) {}");

        findsNothing("this.helper() when helper is not @Transactional", rule, file,
                "public void importAll(List<Row> rows) {\n"
                        + "    this.helper();\n"
                        + "}\n"
                        + "private void helper() {}");

        same("skips test files", false, rule.checks("src/test/java/OrderServiceTest.java"));
    }
}
