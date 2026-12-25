package springcheck;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class Tests {
    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) throws IOException {
        hardcodedSecret();
        fieldInjection();
        privateTransactional();
        privateAsync();
        missingValid();
        requestMappingAnyMethod();
        systemOut();
        skipsBuildFolders();
        inlineIgnore();
        ignoreFile();
        projectConfig();
        output();
        jsonOutput();
        sarifOutput();
        arguments();
        countByRule();
        emptyCatch();
        openRequests();
        plainTextPasswords();
        listRules();
        readmeListsEveryRule();
        errorStacktrace();
        printStackTrace();
        sqlConcatenation();
        transactionalSelfCall();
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

    private static void errorStacktrace() {
        Rule rule = new ErrorStacktraceRule();
        String file = "src/main/resources/application.properties";
        finds("always in properties", rule, file, "server.port=8080\nserver.error.include-stacktrace=always", 2);
        finds("always in nested yaml", rule, "application.yml", "server:\n  error:\n    include-stacktrace: always", 3);
        finds("always on one yaml line", rule, "application-prod.yaml", "server.error.include-stacktrace: \"always\" # todo", 1);
        findsNothing("never", rule, file, "server.error.include-stacktrace=never");
        findsNothing("on param", rule, file, "server.error.include-stacktrace=on_param");
        findsNothing("never in yaml", rule, "application.yml", "    include-stacktrace: never");
        findsNothing("commented stacktrace", rule, file, "#server.error.include-stacktrace=always");
        findsNothing("other error setting", rule, file, "server.error.include-message=always");
        same("checks yaml", true, rule.checks("src/main/resources/application.yaml"));
        same("skips test stacktrace settings", false, rule.checks("src/test/resources/application.yml"));
        same("skips java", false, rule.checks("src/main/java/Application.java"));
    }

    private static void plainTextPasswords() {
        Rule rule = new PlainTextPasswordsRule();
        String file = "src/main/java/com/example/SecurityConfig.java";
        finds("getInstance", rule, file, "return NoOpPasswordEncoder.getInstance();", 1);
        finds("new instance", rule, file, "PasswordEncoder encoder = new NoOpPasswordEncoder();", 1);
        findsNothing("bcrypt", rule, file, "return new BCryptPasswordEncoder();");
        findsNothing("comment", rule, file, "// NoOpPasswordEncoder is only for tests");
        findsNothing("import", rule, file, "import org.springframework.security.crypto.password.NoOpPasswordEncoder;");
        findsNothing("string", rule, file, "String example = \"NoOpPasswordEncoder\";");
        same("skips test code", false, rule.checks("src/test/java/com/example/SecurityConfigTest.java"));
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

    private static void privateAsync() {
        Rule rule = new PrivateAsyncRule();
        String file = "src/main/java/EmailService.java";
        finds("private method on next line", rule, file, "class A {\n    @Async\n    private void sendEmail(String to) {\n    }\n}", 2);
        finds("private method on same line", rule, file, "@Async private CompletableFuture<Void> refresh() {", 1);
        finds("private method with executor", rule, file, "@Async(\"mailExecutor\")\nprivate void sendEmail(String to) {", 1);
        findsNothing("public method", rule, file, "@Async\npublic void sendEmail(String to) {");
        findsNothing("no annotation", rule, file, "private void helper() {");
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

    private static void requestMappingAnyMethod() {
        Rule rule = new RequestMappingAnyMethodRule();
        String file = "src/main/java/UserController.java";
        finds("path only", rule, file, "@RequestMapping(\"/users\")\npublic List<User> users() {", 1);
        finds("named path", rule, file, "@RequestMapping(value = \"/users\")", 1);
        finds("no options", rule, file, "@RequestMapping\npublic List<User> users() {", 1);
        finds("method on same line", rule, file, "@RequestMapping(\"/users\") public List<User> users() {", 1);
        finds("another annotation follows", rule, file,
                "@RequestMapping(\"/users\")\n@PreAuthorize(\"hasRole('ADMIN')\")\npublic List<User> users() {", 1);
        finds("options on several lines", rule, file,
                "@RequestMapping(\n    value = \"/users\",\n    produces = \"text/plain\")\npublic String users() {", 1);
        finds("method only in the path", rule, file, "@RequestMapping(\"/users?method=x\")\npublic String users() {", 1);
        finds("method in a class with a prefix", rule, file,
                "@RequestMapping(\"/api\")\nclass A {\n    @RequestMapping(\"/users\")\n    String users() {", 3);
        findsNothing("with a method", rule, file,
                "@RequestMapping(value = \"/users\", method = RequestMethod.GET)\npublic List<User> users() {");
        findsNothing("method on a later line", rule, file,
                "@RequestMapping(\n    value = \"/users\",\n    method = RequestMethod.GET)\npublic List<User> users() {");
        findsNothing("method after a list of paths", rule, file,
                "@RequestMapping(value = {\n    \"/a\", \"/b\" },\n    method = RequestMethod.GET)\npublic String users() {");
        findsNothing("class after a list in another annotation", rule, file,
                "@RequestMapping(\"/api\")\n@Import({\n    A.class })\npublic class UserController {");
        findsNothing("specific mapping", rule, file, "@GetMapping(\"/users\")\npublic List<User> users() {");
        findsNothing("class", rule, file, "@RequestMapping(\"/api\")\npublic class UserController {");
        findsNothing("class after another annotation", rule, file,
                "@RequestMapping(\"/api\")\n@CrossOrigin(origins = \"https://example.com\")\npublic final class UserController {");
        findsNothing("interface", rule, file, "@RequestMapping(\"/api\")\ninterface UserApi {");
        findsNothing("commented line", rule, file, "// @RequestMapping(\"/users\")\npublic List<User> users() {");
    }

    private static void printStackTrace() {
        Rule rule = new PrintStackTraceRule();
        String file = "src/main/java/UserService.java";
        finds("printStackTrace call", rule, file, "try {\n    save();\n} catch (Exception e) {\n    e.printStackTrace();\n}", 4);
        finds("printStackTrace with stream", rule, file, "ex.printStackTrace(System.err);", 1);
        finds("printStackTrace with space before paren", rule, file, "e.printStackTrace ();", 1);
        finds("printStackTrace after string", rule, file, "String a = \"x // y\"; e.printStackTrace();", 1);
        finds("printStackTrace after quote char", rule, file, "if (c == '\"') e.printStackTrace();", 1);
        findsNothing("logger call", rule, file, "log.error(\"Could not save user\", e);");
        findsNothing("single-line comment", rule, file, "// e.printStackTrace();");
        findsNothing("comment after code", rule, file, "log.error(\"err\", e); // e.printStackTrace();");
        findsNothing("block comment", rule, file, "/*\n * e.printStackTrace();\n */");
        findsNothing("text in string", rule, file, "String msg = \"e.printStackTrace();\";");
        findsNothing("method name without dot", rule, file, "private void printStackTrace() {}");
        same("skips test java files", false, rule.checks("src/test/java/UserServiceTest.java"));
        same("skips properties files", false, rule.checks("src/main/resources/application.properties"));
    }

    private static void sqlConcatenation() {
        Rule rule = new SqlConcatenationRule();
        String file = "src/main/java/UserRepository.java";
        finds("query with a name added", rule, file,
                "jdbcTemplate.queryForList(\"select * from users where name = '\" + name + \"'\");", 1);
        finds("createQuery with an email added", rule, file,
                "entityManager.createQuery(\"select u from User u where u.email = '\" + email + \"'\");", 1);
        finds("createNativeQuery with an id added", rule, file,
                "entityManager.createNativeQuery(\"delete from orders where id = \" + id);", 1);
        finds("update with an id added", rule, file, "jdbcTemplate.update(\"delete from users where id = \" + id);", 1);
        finds("execute with a role added", rule, file, "statement.execute(\"update users set role = '\" + role + \"'\");", 1);
        finds("queryForObject with a value added", rule, file,
                "int count = jdbc.queryForObject(\"select count(*) from users where name = '\" + name + \"'\", Integer.class);", 1);
        finds("literal before the value", rule, file, "jdbc.query(\"select * from users \" + \"where name = '\" + name + \"'\");", 1);
        finds("constant added", rule, file, "jdbc.query(\"select * from \" + TABLE_NAME);", 1);
        finds("number and value added", rule, file, "jdbc.query(\"select * from users limit \" + 10 + offset);", 1);
        finds("plus sign inside the sql", rule, file, "jdbc.query(\"select '+' from users where id = \" + id);", 1);
        finds("escaped quote before the value", rule, file,
                "jdbc.query(\"select \\\"name\\\" from users where id = \" + id);", 1);
        finds("backslash before the closing quote", rule, file, "jdbc.query(\"select a\\\\\" + id);", 1);
        finds("quote character before the call", rule, file, "if (c == '\"') jdbc.query(\"select \" + x);", 1);
        finds("upper case sql", rule, file, "jdbc.query(\"SELECT * FROM users WHERE id = \" + id);", 1);
        finds("call after a block comment", rule, file, "/* first */ jdbc.query(\"select \" + x);", 1);
        finds("call after a text block ends", rule, file,
                "String a = \"\"\"\n    text\n    \"\"\"; jdbc.query(\"select \" + x);", 3);
        findsNothing("two literals", rule, file, "jdbc.query(\"select * from users \" + \"order by name\");");
        findsNothing("two literals in a variable", rule, file, "String sql = \"select * from users \" + \"order by name\";");
        findsNothing("parameter", rule, file, "jdbcTemplate.queryForList(\"select * from users where name = ?\", name);");
        findsNothing("named parameter", rule, file, "entityManager.createQuery(\"select u from User u where u.email = :email\");");
        findsNothing("value in a later argument", rule, file, "jdbc.queryForList(\"select * from users where id = ?\", \"a\" + id);");
        findsNothing("number added to a literal", rule, file, "jdbc.query(\"select * from users limit \" + 10);");
        findsNothing("plus sign only inside the sql", rule, file, "jdbc.query(\"select a + b from users\");");
        findsNothing("escaped quote and plus sign", rule, file, "jdbc.query(\"select \\\"a + b\\\" from users\");");
        findsNothing("digest update", rule, file, "digest.update(\"a\" + x);");
        findsNothing("execute with text that is not sql", rule, file, "executor.execute(\"job \" + id);");
        findsNothing("query string parameter", rule, file, "builder.query(\"name=\" + name);");
        findsNothing("query string parameter named like sql", rule, file, "builder.query(\"from=\" + from);");
        findsNothing("call in a line comment", rule, file, "// jdbc.query(\"select \" + x);");
        findsNothing("call after code in a comment", rule, file, "log.info(x); // jdbc.query(\"select \" + x);");
        findsNothing("call in a block comment", rule, file, "/*\njdbc.query(\"select \" + x);\n*/");
        findsNothing("call in a string", rule, file, "String s = \"jdbc.query(\\\"select \\\" + x)\";");
        findsNothing("call in a text block", rule, file, "String sql = \"\"\"\n    jdbc.query(\"select \" + x);\n    \"\"\";");
        same("skips test code", false, rule.checks("src/test/java/UserRepositoryTest.java"));
    }

    private static void transactionalSelfCall() {
        Rule rule = new TransactionalSelfCallRule();
        String file = "src/main/java/OrderService.java";
        String saveOne = "@Transactional\npublic void saveOne(Row row) {\n}";
        // The issue's example: a @Transactional method called from another method of the same class.
        finds("issue example", rule, file, "public void importAll(List<Row> rows) {\n    for (Row row : rows) {\n        saveOne(row);\n    }\n}\n\n" + saveOne, 3);
        findsNothing("issue example: another bean", rule, file, "public void importAll(Row row) {\n    orderService.saveOne(row);\n}\n" + saveOne);
        findsNothing("issue example: method without @Transactional", rule, file, "public void run() {\n    this.helper();\n}\npublic void helper() {\n}\n" + saveOne);
        findsNothing("declaration only", rule, file, saveOne);

        finds("this.name call", rule, file, "public void run(Row row) {\n    this.saveOne(row);\n}\n" + saveOne, 2);
        finds("call after return", rule, file, "public Row run(Row row) {\n    return saveOne(row);\n}\n" + saveOne, 2);
        finds("call after else", rule, file, "public void run(Row row) {\n    if (row == null) {\n    } else saveOne(row);\n}\n" + saveOne, 3);
        finds("call in lambda", rule, file, "public void run(List<Row> rows) {\n    rows.forEach(row -> saveOne(row));\n}\n" + saveOne, 2);
        finds("call with arguments on the next line", rule, file, "public void run(Row row) {\n    saveOne(\n        row);\n}\n" + saveOne, 2);
        finds("this on one line, name on the next", rule, file, "public void run(Row row) {\n    this\n        .saveOne(row);\n}\n" + saveOne, 3);
        finds("this. then the name on the next line", rule, file, "public void run(Row row) {\n    this.\n        saveOne(row);\n}\n" + saveOne, 3);
        finds("call inside another @Transactional method", rule, file, "@Transactional\npublic void importAll(List<Row> rows) {\n    saveOne(rows.get(0));\n}\n" + saveOne, 3);
        finds("recursive call", rule, file, "@Transactional\npublic void saveOne(Row row) {\n    if (row.isBad()) saveOne(row.fixed());\n}", 3);
        finds("call after a char literal with a quote", rule, file, "public void run(Row row) {\n    char q = '\"';\n    saveOne(row);\n}\n" + saveOne, 3);
        same("two calls", List.of(2, 4), linesFound(rule, file, "public void run(Row row) {\n    saveOne(row);\n    other();\n    saveOne(row);\n}\n" + saveOne));

        finds("annotation with arguments", rule, file, "@Transactional(readOnly = true)\npublic List<Row> findAll() {\n    return null;\n}\npublic void run() {\n    findAll();\n}", 6);
        finds("annotation arguments over several lines", rule, file, "@Transactional(\n        readOnly = true,\n        timeout = 5)\npublic void saveOne(Row row) {\n}\npublic void run(Row row) {\n    saveOne(row);\n}", 7);
        finds("annotation on the same line as the method", rule, file, "@Transactional public void saveOne(Row row) {\n}\npublic void run(Row row) {\n    saveOne(row);\n}", 4);
        finds("other annotation between", rule, file, "@Transactional\n@Measured(\"save\")\npublic void saveOne(Row row) {\n}\npublic void run(Row row) {\n    saveOne(row);\n}", 6);
        finds("comment and blank line between", rule, file, "@Transactional\n// keeps the transaction open\n\npublic void saveOne(Row row) {\n}\npublic void run(Row row) {\n    saveOne(row);\n}", 7);
        finds("block comment between", rule, file, "@Transactional\n/* not the proxy */\npublic void saveOne(Row row) {\n}\npublic void run(Row row) {\n    saveOne(row);\n}", 6);
        finds("fully qualified annotation", rule, file, "@org.springframework.transaction.annotation.Transactional\npublic void saveOne(Row row) {\n}\npublic void run(Row row) {\n    saveOne(row);\n}", 5);
        findsNothing("TransactionalEventListener is not @Transactional", rule, file, "@TransactionalEventListener\npublic void onOrder(Row row) {\n}\npublic void run(Row row) {\n    onOrder(row);\n}");
        findsNothing("class-level @Transactional marks no method", rule, file, "@Transactional\npublic class OrderService {\n    public void run(Row row) {\n        saveOne(row);\n    }\n    public void saveOne(Row row) {\n    }\n}");
        findsNothing("class-level @Transactional and constructor", rule, file, "@Transactional\npublic class OrderService {\n    public OrderService(Row row) {\n    }\n    public void run() {\n        OrderService other = new OrderService(null);\n    }\n}");
        findsNothing("annotated constructor is not a method", rule, file, "@Transactional\npublic OrderService(Row row) {\n}\npublic void run(Row row) {\n    OrderService(row);\n}");
        findsNothing("annotated record header is not a method", rule, file, "@Transactional\npublic record OrderLine(String id) {\n}\npublic void run() {\n    OrderLine(\"x\");\n}");
        findsNothing("annotation in a comment", rule, file, "// @Transactional\npublic void saveOne(Row row) {\n}\npublic void run(Row row) {\n    saveOne(row);\n}");
        findsNothing("annotation in a string", rule, file, "String note = \"@Transactional\";\npublic void saveOne(Row row) {\n}\npublic void run(Row row) {\n    saveOne(row);\n}");

        findsNothing("super call", rule, file, "public void run(Row row) {\n    super.saveOne(row);\n}\n" + saveOne);
        findsNothing("call through a field of this", rule, file, "public void run(Row row) {\n    this.other.saveOne(row);\n}\n" + saveOne);
        findsNothing("call through Outer.this", rule, file, "public void run(Row row) {\n    Outer.this.saveOne(row);\n}\n" + saveOne);
        findsNothing("method references", rule, file, "rows.forEach(this::saveOne);\nrows.forEach(OrderService::saveOne);\n" + saveOne);
        findsNothing("new of the same name", rule, file, "public void run() {\n    Object x = new saveOne(null);\n}\n" + saveOne);
        findsNothing("longer names", rule, file, "public void run(Row row) {\n    resaveOne(row);\n    saveOneAll(row);\n}\n" + saveOne);
        findsNothing("chained on the next line", rule, file, "public void run(Row row) {\n    orderService\n        .saveOne(row);\n}\n" + saveOne);
        findsNothing("overload declared in the file", rule, file, "public void run(Row row) {\n    saveOne(row, 2);\n    saveOne(row);\n}\n" + saveOne + "\npublic void saveOne(Row row, int retries) {\n}");
        findsNothing("same name in two classes", rule, file, "@Transactional\npublic class OrderService {\n    @Transactional\n    public void save(Row row) {\n    }\n}\nclass ReportService {\n    public void save(Row row) {\n    }\n    public void run(Row row) {\n        save(row);\n    }\n}");
        findsNothing("text in a string", rule, file, "public void run(Row row) {\n    log(\"call saveOne(row) later\");\n}\n" + saveOne);
        findsNothing("escaped quote in a string", rule, file, "public void run(Row row) {\n    String s = \"say \\\"saveOne(row)\\\"\";\n}\n" + saveOne);
        findsNothing("line comment", rule, file, "public void run(Row row) {\n    // saveOne(row);\n}\n" + saveOne);
        findsNothing("block comment over lines", rule, file, "public void run(Row row) {\n    /*\n    saveOne(row);\n    */\n}\n" + saveOne);
        findsNothing("javadoc", rule, file, "/**\n * Calls saveOne(row) first.\n */\npublic void run(Row row) {\n}\n" + saveOne);
        findsNothing("text block", rule, file, "String sql = \"\"\"\n    saveOne(row);\n    \"\"\";\n" + saveOne);
        same("skips test java files", false, rule.checks("src/test/java/OrderServiceTest.java"));
        same("skips non-java files", false, rule.checks("README.md"));
        same("checks service files", true, rule.checks(file));
    }

    private static void systemOut() {
        Rule rule = new SystemOutRule();
        String file = "src/main/java/UserService.java";
        finds("println", rule, file, "int a = 1;\nSystem.out.println(a);", 2);
        finds("err", rule, file, "System.err.println(\"bad\");", 1);
        finds("print after a condition", rule, file, "if (a > 1) System.out.println(a);", 1);
        finds("err in a lambda", rule, file, "items.forEach(item -> System.err.print(item));", 1);
        finds("print after a string", rule, file, "String a = \"x // y\"; System.out.println(a);", 1);
        finds("print after a quote character", rule, file, "if (c == '\"') System.out.println(\"quote\");", 1);
        findsNothing("comment", rule, file, "// System.out.println(a);");
        findsNothing("comment after code", rule, file, "log.info(a); // System.out.println(a);");
        findsNothing("block comment", rule, file, "/*\n * System.out.println(a);\n */");
        findsNothing("text in a string", rule, file, "String a = \"System.out.println\";");
        findsNothing("text in a string with escaped quotes", rule, file, "String a = \"\\\"System.out.println(a)\\\"\";");
        findsNothing("other class", rule, file, "FileSystem.out.println(a);");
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

    private static void ignoreFile() throws IOException {
        Path root = Files.createTempDirectory("spring-check-ignore-file-");
        try {
            Path line1 = root.resolve("src/main/java/FirstLine.java");
            Files.createDirectories(line1.getParent());
            Files.writeString(line1,
                    "// spring-check:ignore-file\n"
                            + "class FirstLine {\n"
                            + "    void run() { System.out.println(1); }\n"
                            + "}\n");

            Path line10 = root.resolve("src/main/java/TenthLine.java");
            Files.writeString(line10,
                    "package example;\n\n\n\n\n\n\n\n\n"
                            + "// spring-check:ignore-file\n"
                            + "class TenthLine {\n"
                            + "    void run() { System.out.println(10); }\n"
                            + "}\n");

            Path line11 = root.resolve("src/main/java/EleventhLine.java");
            Files.writeString(line11,
                    "package example;\n\n\n\n\n\n\n\n\n\n"
                            + "// spring-check:ignore-file\n"
                            + "class EleventhLine {\n"
                            + "    void run() { System.out.println(11); }\n"
                            + "}\n");

            Path props = root.resolve("src/main/resources/application.properties");
            Files.createDirectories(props.getParent());
            Files.writeString(props,
                    "# spring-check:ignore-file\n"
                            + "app.demo.password=secret\n");

            Path yaml = root.resolve("src/main/resources/application.yml");
            Files.writeString(yaml,
                    "# spring-check:ignore-file\n"
                            + "app:\n"
                            + "  secret: abc123\n");

            List<String> reported = Main.check(root).stream()
                    .map(p -> Path.of(p.file()).getFileName() + ":" + p.line())
                    .toList();
            same("ignore-file only skips files marked in first 10 lines",
                    List.of("EleventhLine.java:13"), reported);
        } finally {
            deleteTree(root);
        }
    }

    private static void projectConfig() throws IOException {
        same("no lines disable nothing", Set.of(), ProjectConfig.parse(List.of()));
        same("one rule", Set.of("system-out"), ProjectConfig.parse(List.of("disable=system-out")));
        same("two rules", Set.of("system-out", "field-injection"),
                ProjectConfig.parse(List.of("disable=system-out,field-injection")));
        same("spaces around = and commas", Set.of("system-out", "field-injection"),
                ProjectConfig.parse(List.of("  disable = system-out ,  field-injection  ")));
        same("comments and blank lines", Set.of("system-out"),
                ProjectConfig.parse(List.of("# why", "", "   ", "disable=system-out", "# more")));
        same("several disable lines add up", Set.of("system-out", "field-injection"),
                ProjectConfig.parse(List.of("disable=system-out", "disable=field-injection")));
        same("disable with nothing after it disables nothing", Set.of(), ProjectConfig.parse(List.of("disable=")));
        same("unknown rule", "line 2: unknown rule 'system-outt'. Run --list-rules to see the names.",
                parseError(List.of("# note", "disable=system-outt")));
        same("unrecognised line", "line 1: 'disabel=x' is not a setting. "
                + "Write disable=rule-name, or start the line with # for a comment.",
                parseError(List.of("disabel=x")));
        same("comment after a setting is an unknown rule", "line 1: unknown rule 'system-out # why'. "
                + "Run --list-rules to see the names.", parseError(List.of("disable=system-out # why")));

        Path folder = Files.createTempDirectory("spring-check-config-");
        try {
            same("no file: nothing is disabled", Set.of(), ProjectConfig.disabledRules(folder));

            Path source = folder.resolve("src/main/java/UserService.java");
            Files.createDirectories(source.getParent());
            Files.writeString(source, "class UserService {\n"
                    + "    void run() {\n"
                    + "        System.out.println(\"start\");\n"
                    + "        try {\n"
                    + "            save();\n"
                    + "        } catch (Exception e) {\n"
                    + "            e.printStackTrace();\n"
                    + "        }\n"
                    + "    }\n"
                    + "}\n");
            same("without a file both rules run", List.of("print-stack-trace", "system-out"), rulesFound(folder));

            Path config = folder.resolve(".spring-check");
            Files.writeString(config, "# this project does not print\ndisable=system-out\n");
            same("disabled rule is gone and the other is still reported", List.of("print-stack-trace"),
                    rulesFound(folder));
            same("a single file ignores the folder's file", List.of("print-stack-trace", "system-out"),
                    rulesFound(source));

            Files.writeString(config, "\uFEFFdisable=system-out\n");
            same("byte order mark is skipped", Set.of("system-out"), ProjectConfig.disabledRules(folder));
            Files.write(config, new byte[] {(byte) 0xFF, 'd', 'i', 's'});
            same("not UTF-8 is an error", config + ": not valid UTF-8 text.", configError(folder));
            Files.writeString(config, "disabel=x\n");
            same("config error names the file", config + ": line 1: 'disabel=x' is not a setting. "
                    + "Write disable=rule-name, or start the line with # for a comment.", configError(folder));
        } finally {
            deleteTree(folder);
        }
    }

    private static List<String> rulesFound(Path folder) throws IOException {
        return Main.check(folder).stream().map(Problem::rule).distinct().sorted().toList();
    }

    private static String parseError(List<String> lines) {
        try {
            ProjectConfig.parse(lines);
            return "no error";
        } catch (IllegalArgumentException error) {
            return error.getMessage();
        }
    }

    private static String configError(Path folder) throws IOException {
        try {
            ProjectConfig.disabledRules(folder);
            return "no error";
        } catch (ProjectConfig.ConfigException error) {
            return error.getMessage();
        }
    }

    private static void deleteTree(Path root) throws IOException {
        try (var paths = Files.walk(root)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(path);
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

    private static void jsonOutput() {
        same("empty result is an empty array", "[]", JsonOutput.problems(List.of()));
        same("two problems",
                "[\n"
                        + "  {\"file\": \"src/A.java\", \"line\": 3, \"rule\": \"system-out\", \"message\": \"Use a logger.\"},\n"
                        + "  {\"file\": \"src/B.java\", \"line\": 6, \"rule\": \"hardcoded-secret\", \"message\": \"Read it.\"}\n"
                        + "]",
                JsonOutput.problems(List.of(
                        new Problem("src/A.java", 3, "system-out", "Use a logger."),
                        new Problem("src/B.java", 6, "hardcoded-secret", "Read it."))));
        same("quote in a message",
                "[\n  {\"file\": \"A.java\", \"line\": 1, \"rule\": \"system-out\", \"message\": \"Say \\\"hi\\\"\"}\n]",
                JsonOutput.problems(List.of(new Problem("A.java", 1, "system-out", "Say \"hi\""))));
        same("quote", "\"say \\\"hi\\\"\"", JsonOutput.quote("say \"hi\""));
        same("backslash", "\"C:\\\\temp\"", JsonOutput.quote("C:\\temp"));
        same("short escapes", "\"\\t\\n\\r\\b\\f\"", JsonOutput.quote("" + '\t' + '\n' + '\r' + '\b' + '\f'));
        same("other control characters", "\"\\u0001\\u001f\"", JsonOutput.quote("" + (char) 1 + (char) 0x1f));
        same("non-ASCII is kept", "\"caf\u00e9\"", JsonOutput.quote("caf\u00e9"));
        StringBuilder controls = new StringBuilder();
        for (char c = 0; c < 0x20; c++) {
            controls.append(c);
        }
        same("no control character is left raw", false,
                JsonOutput.quote(controls.toString()).chars().anyMatch(c -> c < 0x20));
        same("rule names", "[\n  \"a\",\n  \"b\"\n]", JsonOutput.names(List.of("a", "b")));
    }

    private static void sarifOutput() {
        Path base = Path.of("").toAbsolutePath();
        String empty = SarifOutput.log(List.of(), base);
        same("log starts with schema and version", true, empty.startsWith(
                "{\n  \"$schema\": \"https://json.schemastore.org/sarif-2.1.0.json\",\n  \"version\": \"2.1.0\",\n  \"runs\": ["));
        same("log names the tool", true, empty.contains("\"name\": \"spring-check\""));
        same("empty log has an empty results array", true, empty.contains("\"results\": []"));
        same("one rule per registered rule", Rules.all().size(), occurrences(empty, "\"shortDescription\""));
        for (Rule rule : Rules.all()) {
            same("rule " + rule.name() + " is listed", true,
                    empty.contains("{\"id\": \"" + rule.name() + "\", \"shortDescription\""));
        }

        same("rule title comes from its name", "Field injection", SarifOutput.title("field-injection"));

        Problem first = new Problem(base.resolve("src/main/java/A.java").toString(), 3, "system-out", "Use a logger.");
        Problem second = new Problem("src/main/resources/application.properties", 6, "hardcoded-secret", "Read \"it\" now");
        String two = SarifOutput.log(List.of(first, second), base);
        same("one result per problem", 2, occurrences(two, "\"ruleId\""));
        same("result with its location", true, two.contains("{\"ruleId\": \"system-out\", \"level\": \"warning\", "
                + "\"message\": {\"text\": \"Use a logger.\"}, \"locations\": [{\"physicalLocation\": "
                + "{\"artifactLocation\": {\"uri\": \"src/main/java/A.java\"}, \"region\": {\"startLine\": 3}}}]}"));
        same("message quotes are escaped", true, two.contains("\"text\": \"Read \\\"it\\\" now\""));
        same("second location", true, two.contains(
                "\"uri\": \"src/main/resources/application.properties\"}, \"region\": {\"startLine\": 6}"));

        same("relative path", "src/main/java/A.java", SarifOutput.uri("src/main/java/A.java", base));
        same("leading ./ is removed", "src/A.java", SarifOutput.uri("./src/A.java", base));
        same("absolute path inside the folder", "src/A.java", SarifOutput.uri(base.resolve("src/A.java").toString(), base));
        same("backslashes become slashes", "src/A.java", SarifOutput.uri("src\\A.java", base));
        String encoded = SarifOutput.uri("my dir/a \"b\" \u00e9.java", base);
        same("spaces, quotes and non-ASCII are percent-encoded", "my%20dir/a%20%22b%22%20%C3%A9.java", encoded);
        same("encoded uri is a valid URI", encoded, URI.create(encoded).toString());
        same("path outside the folder keeps ..", "../other/A.java",
                SarifOutput.uri(base.resolve("../other/A.java").toString(), base));
    }

    private static int occurrences(String text, String part) {
        int count = 0;
        for (int at = text.indexOf(part); at >= 0; at = text.indexOf(part, at + part.length())) {
            count++;
        }
        return count;
    }

    private static void arguments() {
        same("no options", new Main.Arguments("text", false, "."), Main.parse(new String[0]));
        same("folder", new Main.Arguments("text", false, "proj"), Main.parse(new String[] {"proj"}));
        same("format before the folder", new Main.Arguments("json", false, "proj"),
                Main.parse(new String[] {"--format", "json", "proj"}));
        same("format after the folder", new Main.Arguments("json", false, "proj"),
                Main.parse(new String[] {"proj", "--format", "json"}));
        same("format text is the default", new Main.Arguments("text", false, "proj"),
                Main.parse(new String[] {"--format", "text", "proj"}));
        same("list rules with json", new Main.Arguments("json", true, "."),
                Main.parse(new String[] {"--list-rules", "--format", "json"}));
        same("json with list rules after it", new Main.Arguments("json", true, "."),
                Main.parse(new String[] {"--format", "json", "--list-rules"}));
        same("list rules after the folder is ignored", new Main.Arguments("text", false, "proj"),
                Main.parse(new String[] {"proj", "--list-rules"}));
        same("extra folder is ignored", new Main.Arguments("text", false, "proj"),
                Main.parse(new String[] {"proj", "other"}));
        same("format with no value", "--format needs a value: text, json or sarif.", usageError("--format"));
        same("format before another option", "--format needs a value: text, json or sarif.",
                usageError("--format", "--list-rules"));
        same("sarif format", new Main.Arguments("sarif", false, "proj"),
                Main.parse(new String[] {"--format", "sarif", "proj"}));
        same("list rules with sarif is an error", "--list-rules does not take --format sarif. Use text or json.",
                usageError("--list-rules", "--format", "sarif"));
        same("sarif with list rules after it is an error",
                "--list-rules does not take --format sarif. Use text or json.",
                usageError("--format", "sarif", "--list-rules"));
        same("format given twice", "--format is given more than once.",
                usageError("--format", "json", "--format", "text"));
        same("unknown format", "Unknown format 'xml'. Use text, json or sarif.", usageError("--format", "xml", "proj"));
        same("format with equals sign", "Unknown option '--format=json'.", usageError("--format=json", "proj"));
        same("unknown option", "Unknown option '--bogus'.", usageError("--bogus"));
    }

    private static String usageError(String... args) {
        try {
            Main.parse(args);
            return "no error";
        } catch (IllegalArgumentException error) {
            return error.getMessage();
        }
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

    private static void listRules() {
        List<String> names = Main.listRules();

        List<String> registeredNames = Rules.all().stream()
                .map(Rule::name)
                .toList();

        same("rule names are sorted",
                names.stream().sorted().toList(), names);

        same("all registered rules are listed",
                true, names.containsAll(registeredNames));

        same("one entry per registered rule",
                registeredNames.size(), names.size());
    }
    
    private static void readmeListsEveryRule() throws IOException {
        List<String> tableRules = Files.readAllLines(Path.of("README.md")).stream()
                .filter(line -> line.startsWith("| `") || line.startsWith("| [`"))
                .map(line -> line.split("`")[1])
                .toList();
        List<String> ruleNames = Rules.all().stream()
                .map(Rule::name)
                .toList();

        same("README lists every rule", true, tableRules.containsAll(ruleNames));
        same("README names no unknown rule", true, ruleNames.containsAll(tableRules));
        same("README has one row per rule", ruleNames.size(), tableRules.size());
    }
}
