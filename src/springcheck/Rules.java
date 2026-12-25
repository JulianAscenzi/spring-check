package springcheck;

import java.util.List;

public class Rules {
    public static List<Rule> all() {
        return List.of(
                new HardcodedSecretRule(),
                new FieldInjectionRule(),
                new PrivateTransactionalRule(),
                new PrivateAsyncRule(),
                new MissingValidRule(),
                new RequestMappingAnyMethodRule(),
                new SystemOutRule(),
                new OpenRequestsRule(),
                new EmptyCatchRule(),
                new PlainTextPasswordsRule(),
                new ErrorStacktraceRule(),
                new PrintStackTraceRule(),
                new SqlConcatenationRule(),
                new TransactionalSelfCallRule(),
                new DatabaseWithoutSslRule());
    }
}
