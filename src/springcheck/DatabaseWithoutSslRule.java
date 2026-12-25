package springcheck;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DatabaseWithoutSslRule implements Rule {
    private static final Pattern JDBC_HOST = Pattern.compile("jdbc:[a-z0-9]+://([^/?#\\s]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SSL_OFF = Pattern.compile("(?:\\?|&)(?:usessl=false|sslmode=disable)(?:&|$)", Pattern.CASE_INSENSITIVE);

    @Override
    public String name() {
        return "database-without-ssl";
    }

    @Override
    public boolean checks(String file) {
        String name = file.substring(file.lastIndexOf('/') + 1);
        boolean settings = name.startsWith("application") || name.startsWith("bootstrap");
        return settings && name.endsWith(".properties") && !file.contains("src/test/");
    }

    @Override
    public List<Problem> run(String file, List<String> lines) {
        List<Problem> problems = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String trimmed = lines.get(i).trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("!")) {
                continue;
            }
            if (hasRemoteDisabledSsl(trimmed)) {
                problems.add(new Problem(file, i + 1, name(),
                        "Database URL turns SSL off for a non-local host. Turn SSL on (for example sslmode=require) so credentials and queries are encrypted."));
            }
        }
        return problems;
    }

    private static boolean hasRemoteDisabledSsl(String line) {
        int eq = line.indexOf('=');
        if (eq < 0) {
            return false;
        }
        String value = stripInlineComment(line.substring(eq + 1).trim());
        Matcher hostMatch = JDBC_HOST.matcher(value);
        if (!hostMatch.find()) {
            return false;
        }
        String host = extractHost(hostMatch.group(1));
        if (isLocalHost(host)) {
            return false;
        }
        return SSL_OFF.matcher(value).find();
    }

    private static String stripInlineComment(String value) {
        int hash = value.indexOf('#');
        if (hash >= 0) {
            value = value.substring(0, hash).trim();
        }
        return value;
    }

    private static String extractHost(String authority) {
        if (authority.startsWith("[")) {
            int end = authority.indexOf(']');
            if (end > 1) {
                return authority.substring(1, end).toLowerCase(Locale.ROOT);
            }
        }
        int colon = authority.indexOf(':');
        String host = colon >= 0 ? authority.substring(0, colon) : authority;
        return host.toLowerCase(Locale.ROOT);
    }

    private static boolean isLocalHost(String host) {
        return "localhost".equals(host) || "127.0.0.1".equals(host) || "::1".equals(host);
    }
}
