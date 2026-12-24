package springcheck;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class TransactionalSelfCallRule implements Rule {
    private static final Pattern ANNOTATION = Pattern.compile("^@Transactional(?:\\s*\\([^)]*\\))?(?:\\s+|$).*");
    private static final Pattern METHOD_DECL = Pattern.compile(
            "^(?:@\\w+(?:\\([^)]*\\))?\\s+)*(?:(?:public|protected|private)\\s+)?(?:(?:static|final|synchronized)\\s+)*[\\w.<>,?\\[\\] ]+\\s+(\\w+)\\s*\\(.*$");

    @Override
    public String name() {
        return "transactional-self-call";
    }

    @Override
    public boolean checks(String file) {
        return file.endsWith(".java") && !file.contains("src/test/");
    }

    @Override
    public List<Problem> run(String file, List<String> lines) {
        Map<String, Set<Integer>> transactionalMethods = collectTransactionalMethods(lines);
        if (transactionalMethods.isEmpty()) {
            return List.of();
        }

        List<Problem> problems = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String trimmed = lines.get(i).trim();
            if (isCommentLine(trimmed)) {
                continue;
            }
            String codePart = stripLineComment(trimmed);
            for (Map.Entry<String, Set<Integer>> entry : transactionalMethods.entrySet()) {
                String method = entry.getKey();
                if (entry.getValue().contains(i)) {
                    continue;
                }
                Pattern selfCall = Pattern.compile("(?<![\\w.])(?:this\\.)?" + Pattern.quote(method) + "\\s*\\(");
                if (selfCall.matcher(codePart).find()) {
                    problems.add(new Problem(file, i + 1, name(),
                            "Method '" + method + "' is @Transactional and called from the same class, so Spring's proxy is skipped and no transaction starts."));
                }
            }
        }
        return problems;
    }

    private static Map<String, Set<Integer>> collectTransactionalMethods(List<String> lines) {
        Map<String, Set<Integer>> methods = new HashMap<>();
        for (int i = 0; i < lines.size(); i++) {
            String trimmed = lines.get(i).trim();
            if (!ANNOTATION.matcher(trimmed).matches()) {
                continue;
            }
            Declaration decl = findDeclaration(lines, i);
            if (decl == null) {
                continue;
            }
            Matcher m = METHOD_DECL.matcher(decl.text);
            if (m.matches()) {
                String methodName = m.group(1);
                methods.computeIfAbsent(methodName, k -> new HashSet<>()).add(decl.lineIndex);
            }
        }
        return methods;
    }

    private static Declaration findDeclaration(List<String> lines, int start) {
        String rest = lines.get(start).trim().replaceFirst("^@Transactional(?:\\s*\\([^)]*\\))?", "").trim();
        int lineIndex = start;
        int next = start + 1;
        while (next < lines.size() && (rest.isEmpty() || rest.matches("@\\w+(?:\\([^)]*\\))?"))) {
            rest = lines.get(next).trim();
            lineIndex = next;
            next++;
        }
        return rest.isEmpty() ? null : new Declaration(lineIndex, rest);
    }

    private static boolean isCommentLine(String trimmed) {
        return trimmed.startsWith("//") || trimmed.startsWith("/*") || trimmed.startsWith("*");
    }

    private static String stripLineComment(String trimmed) {
        int idx = trimmed.indexOf("//");
        return idx >= 0 ? trimmed.substring(0, idx) : trimmed;
    }

    private record Declaration(int lineIndex, String text) {
    }
}
