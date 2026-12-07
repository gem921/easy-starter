package cn.smart.core.exception;

import java.util.regex.Pattern;

public final class ErrorMessageSanitizer {

    private static final Pattern WINDOWS_PATH = Pattern.compile(
            "(?i)(?<![A-Z0-9_])[A-Z]:[\\\\/]|\\\\\\\\[^\\\\/\\s]+\\\\[^\\\\/\\s]+");
    private static final Pattern UNIX_SERVER_PATH = Pattern.compile(
            "(?<![\\p{L}\\p{N}_/])/(?:[^/\\s\"'<>]+/)*[^/\\s\"'<>]+");
    private static final Pattern SQL_DETAILS = Pattern.compile(
            "(?i)###\\s*(?:SQL|Cause)\\s*:|\\bSQL(?:State)?\\s*[:：=]"
                    + "|\\b(?:SQLException|SQLSyntaxErrorException|SQLIntegrityConstraintViolationException"
                    + "|BadSqlGrammarException|SQLGrammarException)\\b"
                    + "|\\byou have an error in your SQL syntax\\b|\\bbad SQL grammar\\b"
                    + "|\\b(?:SELECT\\s+[^;]{1,200}\\s+FROM|INSERT\\s+INTO|UPDATE\\s+\\S+\\s+SET|DELETE\\s+FROM)\\b");
    private static final Pattern STACK_TRACE = Pattern.compile(
            "(?m)^\\h*(?:at\\h+[\\w.$]+\\([^\\r\\n]+\\)|Caused by:\\h+[\\w.$]+(?:Exception|Error)\\b)");

    private ErrorMessageSanitizer() {
    }

    public static boolean containsSensitiveDetails(String message) {
        return message != null && (WINDOWS_PATH.matcher(message).find()
                || UNIX_SERVER_PATH.matcher(message).find()
                || SQL_DETAILS.matcher(message).find()
                || STACK_TRACE.matcher(message).find());
    }
}
