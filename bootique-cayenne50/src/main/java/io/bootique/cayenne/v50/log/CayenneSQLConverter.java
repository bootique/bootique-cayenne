/*
 * Licensed to ObjectStyle LLC under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ObjectStyle LLC licenses
 * this file to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package io.bootique.cayenne.v50.log;

import io.bootique.log.ANSIConverter;

import java.util.Locale;
import java.util.Set;

/**
 * Adds ANSI colors to the messages of the Cayenne SQL logger. Only inserts escape codes, never changes or
 * drops any of the message text. Messages of unknown shape are returned unchanged.
 *
 * @since 4.0
 */
public class CayenneSQLConverter implements ANSIConverter {

    static final String LOGGER_NAME = "cayenne-sql";

    static final String RESET = "\u001b[0m";
    static final String KEYWORD = "\u001b[1;34m";
    static final String PARAM = "\u001b[1;33m";
    static final String STRING = "\u001b[32m";
    static final String NUMBER = "\u001b[36m";
    static final String NULL = "\u001b[35m";
    static final String FAINT = "\u001b[2m";
    static final String BOLD = "\u001b[1m";
    static final String ERROR = "\u001b[1;31m";
    static final String WARN = "\u001b[33m";

    // labels that may follow the " | " separator between the SQL and the rest of the statement line
    private static final String[] TAIL_START_LABELS = {"bind:", "selected:", "updated:", "time_ms:"};

    // first words of SQL statements that Cayenne may log without the " | ..." part
    private static final Set<String> STATEMENT_START = Set.of(
            "ALTER", "CALL", "CREATE", "DELETE", "DROP", "INSERT", "MERGE", "SELECT", "TRUNCATE", "UPDATE", "VALUES",
            "WITH");

    private static final Set<String> KEYWORDS = Set.of(
            "ADD", "ALL", "ALTER", "AND", "ANY", "AS", "ASC", "BETWEEN", "BIGINT", "BY", "CALL", "CASCADE", "CASE",
            "CAST", "CHAR", "CHECK", "COLUMN", "CONSTRAINT", "CREATE", "CROSS", "DEFAULT", "DELETE", "DESC",
            "DISTINCT", "DROP", "ELSE", "END", "ESCAPE", "EXCEPT", "EXISTS", "FALSE", "FETCH", "FIRST", "FOR",
            "FOREIGN", "FROM", "FULL", "GROUP", "HAVING", "ILIKE", "IN", "INDEX", "INNER", "INSERT", "INTEGER",
            "INTERSECT", "INTO", "IS", "JOIN", "KEY", "LEFT", "LIKE", "LIMIT", "LOCKED", "MERGE", "NATURAL", "NEXT",
            "NOT", "NOWAIT", "NULL", "NULLS", "OFFSET", "ON", "ONLY", "OR", "ORDER", "OUTER", "OVER", "PARTITION",
            "PRIMARY", "RECURSIVE", "REFERENCES", "RETURNING", "RIGHT", "ROW", "ROWS", "SELECT", "SEQUENCE", "SET",
            "SHARE", "SKIP", "TABLE", "THEN", "TRUE", "TRUNCATE", "UNION", "UNIQUE", "UPDATE", "USING", "VALUES",
            "VARCHAR", "VIEW", "WHEN", "WHERE", "WITH");

    @Override
    public String convert(String loggerName, String message) {
        return LOGGER_NAME.equals(loggerName) ? highlight(message) : message;
    }

    private static String highlight(String message) {

        switch (message) {
            case "tx started", "tx committed":
                return FAINT + message + RESET;
            case "tx rolled back":
                return WARN + message + RESET;
        }

        if (message.startsWith("also selected:") || message.startsWith("also updated:")) {
            StringBuilder out = new StringBuilder(message.length() + 32);
            appendTail(out, message, "also ".length(), true);
            return FAINT + "also " + RESET + out;
        }

        int split = findTailSeparator(message);
        if (split < 0) {

            // raw SQL logged as is, e.g. schema generation or PK sequence lookups
            if (startsWithStatement(message)) {
                StringBuilder out = new StringBuilder(message.length() + 64);
                appendSql(out, message, message.length());
                return out.toString();
            }

            return message;
        }

        StringBuilder out = new StringBuilder(message.length() + 128);
        appendSql(out, message, split);
        out.append(FAINT).append(" |").append(RESET);
        appendTail(out, message, split + 2, false);
        return out.toString();
    }

    private static boolean startsWithStatement(String s) {
        int i = 0;
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) {
            i++;
        }

        int end = endOfIdentifier(s, i, s.length());
        return end > i && STATEMENT_START.contains(s.substring(i, end).toUpperCase(Locale.ROOT));
    }

    /**
     * Finds the " | " separator that ends the SQL part of a statement line. It must be outside SQL literals and
     * comments and followed by one of the known labels, as SQL itself may contain " | " (e.g. a bitwise "OR").
     */
    private static int findTailSeparator(String s) {
        int len = s.length();
        int i = 0;
        while (i < len) {
            int end = skipLiteralOrComment(s, i, len);
            if (end > i) {
                i = end;
                continue;
            }

            if (s.startsWith(" | ", i)) {
                for (String label : TAIL_START_LABELS) {
                    if (s.startsWith(label, i + 3)) {
                        return i;
                    }
                }
            }

            i++;
        }

        return -1;
    }

    /**
     * If position "i" starts an SQL string literal, a quoted identifier or a comment, returns the index right after
     * its end. Otherwise, returns "i".
     */
    private static int skipLiteralOrComment(String s, int i, int to) {
        char c = s.charAt(i);
        switch (c) {
            case '\'':
                return endOfQuoted(s, i, to, '\'');
            case '"':
            case '`':
                return endOfQuoted(s, i, to, c);
            case '-':
                if (i + 1 < to && s.charAt(i + 1) == '-') {
                    int eol = s.indexOf('\n', i);
                    return eol < 0 || eol > to ? to : eol;
                }
                return i;
            case '/':
                if (i + 1 < to && s.charAt(i + 1) == '*') {
                    int end = s.indexOf("*/", i + 2);
                    return end < 0 || end + 2 > to ? to : end + 2;
                }
                return i;
            default:
                return i;
        }
    }

    // a quote char inside the literal is escaped by doubling it
    private static int endOfQuoted(String s, int i, int to, char quote) {
        int j = i + 1;
        while (j < to) {
            if (s.charAt(j) == quote) {
                if (j + 1 < to && s.charAt(j + 1) == quote) {
                    j += 2;
                    continue;
                }
                return j + 1;
            }
            j++;
        }
        return to;
    }

    private static void appendSql(StringBuilder out, String s, int to) {
        int i = 0;
        while (i < to) {
            char c = s.charAt(i);

            int end = skipLiteralOrComment(s, i, to);
            if (end > i) {
                String style = c == '\'' ? STRING : (c == '-' || c == '/') ? FAINT : null;
                append(out, style, s, i, end);
                i = end;
            } else if (c == '?') {
                append(out, PARAM, s, i, i + 1);
                i++;
            } else if (Character.isLetter(c) || c == '_') {
                end = endOfIdentifier(s, i, to);

                // a name qualified with a table alias ("t0.KEY") is never a keyword
                boolean keyword = (i == 0 || s.charAt(i - 1) != '.')
                        && KEYWORDS.contains(s.substring(i, end).toUpperCase(Locale.ROOT));

                append(out, keyword ? KEYWORD : null, s, i, end);
                i = end;
            } else if (Character.isDigit(c)) {
                end = i + 1;
                while (end < to && (Character.isDigit(s.charAt(end)) || s.charAt(end) == '.')) {
                    end++;
                }
                append(out, NUMBER, s, i, end);
                i = end;
            } else {
                out.append(c);
                i++;
            }
        }
    }

    /**
     * Appends the part of a statement line after the SQL, e.g. " bind:[NAME:'x',ID:5] selected:1 time_ms:3".
     */
    private static void appendTail(StringBuilder out, String s, int from, boolean countOnly) {
        int len = s.length();
        int i = from;
        while (i < len) {
            char c = s.charAt(i);

            if (c == '[') {
                i = appendBracketedValues(out, s, i);
            } else if (!countOnly && s.startsWith("error:", i)) {
                // the error message is the rest of the line
                append(out, ERROR, s, i, len);
                return;
            } else if (s.startsWith("..", i)) {
                // elided batch rows: "..96.."
                int end = endOfDigits(s, i + 2);
                if (end > i + 2 && s.startsWith("..", end)) {
                    append(out, FAINT, s, i, end + 2);
                    i = end + 2;
                } else {
                    out.append(c);
                    i++;
                }
            } else if (Character.isLetter(c)) {
                int end = endOfIdentifier(s, i, len);
                if (end < len && s.charAt(end) == ':') {
                    String label = s.substring(i, end);
                    append(out, FAINT, s, i, end + 1);
                    i = end + 1;

                    if (label.equals("selected") || label.equals("updated")) {
                        end = endOfDigits(s, i);
                        append(out, BOLD, s, i, end);
                        i = end;
                    } else if (label.equals("time_ms")) {
                        end = endOfDigits(s, i);
                        append(out, FAINT, s, i, end);
                        i = end;
                    }
                } else {
                    out.append(s, i, end);
                    i = end;
                }
            } else {
                out.append(c);
                i++;
            }
        }
    }

    /**
     * Appends a "[NAME:value,NAME:value]" fragment starting at "i", returning the index right after it.
     */
    private static int appendBracketedValues(StringBuilder out, String s, int i) {
        int len = s.length();
        append(out, FAINT, s, i, i + 1);
        i++;

        while (i < len) {

            // optional "NAME:" prefix
            if (Character.isLetter(s.charAt(i)) || s.charAt(i) == '_') {
                int end = endOfIdentifier(s, i, len);
                if (end < len && s.charAt(end) == ':') {
                    append(out, FAINT, s, i, end + 1);
                    i = end + 1;
                }
            }

            int end = endOfValue(s, i);
            append(out, valueStyle(s, i, end), s, i, end);
            i = end;

            if (i >= len) {
                return len;
            }

            append(out, FAINT, s, i, i + 1);
            if (s.charAt(i) == ']') {
                return i + 1;
            }

            i++;
        }

        return len;
    }

    // ends at the next "," or "]" outside a quoted string
    private static int endOfValue(String s, int i) {
        int len = s.length();

        // Cayenne doesn't escape quotes inside quoted values, so a value ends at a quote followed by "," or "]"
        if (i < len && s.charAt(i) == '\'') {
            for (int j = i + 1; j < len; j++) {
                if (s.charAt(j) == '\'' && (j + 1 == len || s.charAt(j + 1) == ',' || s.charAt(j + 1) == ']')) {
                    return j + 1;
                }
            }
            return len;
        }

        for (int j = i; j < len; j++) {
            char c = s.charAt(j);
            if (c == ',' || c == ']') {
                return j;
            }
        }

        return len;
    }

    private static String valueStyle(String s, int from, int to) {
        if (from >= to) {
            return null;
        }

        if (s.charAt(from) == '\'') {
            return STRING;
        }

        String value = s.substring(from, to);
        if (value.equals("NULL")) {
            return NULL;
        }

        if (value.equals("true") || value.equals("false") || isNumber(value)) {
            return NUMBER;
        }

        return null;
    }

    private static boolean isNumber(String value) {
        int start = value.startsWith("-") ? 1 : 0;
        if (start == value.length()) {
            return false;
        }

        boolean dot = false;
        for (int i = start; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '.' && !dot) {
                dot = true;
            } else if (!Character.isDigit(c)) {
                return false;
            }
        }

        return true;
    }

    private static int endOfIdentifier(String s, int i, int to) {
        int j = i;
        while (j < to && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '_' || s.charAt(j) == '$')) {
            j++;
        }
        return j;
    }

    private static int endOfDigits(String s, int i) {
        int j = i;
        while (j < s.length() && Character.isDigit(s.charAt(j))) {
            j++;
        }
        return j;
    }

    private static void append(StringBuilder out, String style, String s, int from, int to) {
        if (from >= to) {
            return;
        }

        if (style == null) {
            out.append(s, from, to);
        } else {
            out.append(style).append(s, from, to).append(RESET);
        }
    }
}
