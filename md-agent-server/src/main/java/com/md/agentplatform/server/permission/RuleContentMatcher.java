package com.md.agentplatform.server.permission;

import java.util.Collection;
import java.util.Map;
import java.util.Objects;

/**
 * ruleContent 的稳定、受限匹配语法。
 *
 * <p>支持用 {@code &&}、换行或逗号连接多个条件，每个条件是：
 * {@code key=value}、{@code key==value} 或 {@code key!=value}。
 * key 支持点号访问嵌套 Map，例如 {@code request.environment=prod}。
 *
 * <p>该语法只用于确定性业务匹配，不执行脚本，也不允许自然语言提示词。
 */
public final class RuleContentMatcher {

    private RuleContentMatcher() {
    }

    /** 校验保存期语法；空内容表示匹配全部调用。 */
    public static void validate(String expression) {
        if (expression == null || expression.isBlank()) {
            return;
        }
        for (String clause : clauses(expression)) {
            if (parse(clause) == null) {
                throw new IllegalArgumentException("rule-content 语法非法: " + clause);
            }
        }
    }

    public static boolean matches(String expression, Map<String, Object> input) {
        if (expression == null || expression.isBlank()) {
            return true;
        }
        try {
            for (String clause : clauses(expression)) {
                Clause parsed = parse(clause);
                if (parsed == null || !parsed.matches(input)) {
                    return false;
                }
            }
            return true;
        } catch (RuntimeException e) {
            // 无法解释的规则不能误伤或误放：按不匹配处理。
            return false;
        }
    }

    private static String[] clauses(String expression) {
        return expression.trim().split("\\s*(?:&&|,|\\r?\\n)\\s*");
    }

    private static Clause parse(String raw) {
        String clause = raw == null ? "" : raw.trim();
        if (clause.isEmpty()) {
            return null;
        }
        int operatorAt = clause.indexOf("!=");
        String operator = "!=";
        if (operatorAt < 0) {
            operatorAt = clause.indexOf("==");
            operator = "==";
        }
        if (operatorAt < 0) {
            operatorAt = clause.indexOf('=');
            operator = "=";
        }
        if (operatorAt <= 0) {
            return null;
        }
        String path = clause.substring(0, operatorAt).trim();
        String expected = unquote(clause.substring(operatorAt + operator.length()).trim());
        if (path.isEmpty() || expected.isEmpty()) {
            return null;
        }
        return new Clause(path, expected, "!=".equals(operator));
    }

    private static String unquote(String value) {
        if (value.length() >= 2) {
            char first = value.charAt(0);
            char last = value.charAt(value.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return value.substring(1, value.length() - 1);
            }
        }
        return value;
    }

    private record Clause(String path, String expected, boolean negated) {
        boolean matches(Map<String, Object> input) {
            Object actual = navigate(input, path);
            boolean equal = actual instanceof Collection<?> collection
                    ? collection.stream().map(String::valueOf).anyMatch(expected::equals)
                    : Objects.equals(expected, String.valueOf(actual));
            return negated != equal;
        }

        private static Object navigate(Map<String, Object> input, String path) {
            Object current = input;
            for (String segment : path.split("\\.")) {
                if (!(current instanceof Map<?, ?> map)) {
                    return null;
                }
                current = map.get(segment);
            }
            return current;
        }
    }
}
