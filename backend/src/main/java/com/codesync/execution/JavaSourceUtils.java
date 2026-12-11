package com.codesync.execution;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Shared source inspection, output-capping, and async stream-draining utilities
 * used across Java execution engines.
 */
public final class JavaSourceUtils {

    public static final int MAX_OUTPUT_BYTES = 200 * 1024; // 200 KB cap

    private static final Pattern VALID_CLASS_NAME_PATTERN =
            Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)*$");

    private static final Pattern MAIN_METHOD_PATTERN = Pattern.compile(
            "\\b(?:(?:public|static)\\s+)*void\\s+main\\s*\\(\\s*(?:String(?:\\s*\\[\\s*\\]|\\s*\\.\\.\\.)\\s+\\w+|String\\s+\\w+\\s*\\[\\s*\\])?\\s*\\)"
    );

    private static final Pattern PUBLIC_CLASS_PATTERN = Pattern.compile("\\bpublic\\s+(?:final\\s+|abstract\\s+)?class\\s+");

    public static final Executor STREAM_EXECUTOR = Executors.newCachedThreadPool(new ThreadFactory() {
        private int count = 1;

        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "codesync-exec-stream-" + count++);
            t.setDaemon(true);
            return t;
        }
    });

    private JavaSourceUtils() {}

    public static boolean isValidClassName(String className) {
        return className != null && VALID_CLASS_NAME_PATTERN.matcher(className).matches();
    }

    public static String extractPackageName(String code) {
        if (code == null || code.isEmpty()) {
            return "";
        }
        String stripped = stripComments(code);
        for (String line : stripped.split("\\r?\\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("package ") && trimmed.endsWith(";")) {
                return trimmed.substring(8, trimmed.length() - 1).trim();
            }
        }
        return "";
    }

    public static boolean hasMainMethod(String code) {
        if (code == null || code.isEmpty()) {
            return false;
        }
        return MAIN_METHOD_PATTERN.matcher(stripComments(code)).find();
    }

    public static String ensurePublicClassIfPackaged(String content, String pkg, String simpleClassName) {
        if (content == null || pkg == null || pkg.isEmpty()) {
            return content;
        }
        if (PUBLIC_CLASS_PATTERN.matcher(content).find()) {
            return content;
        }
        return content.replaceFirst(
                "\\bclass\\s+" + Pattern.quote(simpleClassName) + "\\b",
                "public class " + simpleClassName
        );
    }

    /**
     * Strips // line comments and /* block comments * / outside of string/char literals.
     */
    public static String stripComments(String source) {
        if (source == null || source.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(source.length());
        int len = source.length();
        boolean inLineComment = false;
        boolean inBlockComment = false;
        boolean inString = false;
        boolean inChar = false;

        for (int i = 0; i < len; i++) {
            char c = source.charAt(i);
            char next = (i + 1 < len) ? source.charAt(i + 1) : '\0';

            if (inLineComment) {
                if (c == '\n' || c == '\r') {
                    inLineComment = false;
                    out.append(c);
                }
                continue;
            }
            if (inBlockComment) {
                if (c == '*' && next == '/') {
                    inBlockComment = false;
                    i++;
                }
                continue;
            }
            if (inString) {
                out.append(c);
                if (c == '\\' && i + 1 < len) {
                    out.append(next);
                    i++;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (inChar) {
                out.append(c);
                if (c == '\\' && i + 1 < len) {
                    out.append(next);
                    i++;
                } else if (c == '\'') {
                    inChar = false;
                }
                continue;
            }

            if (c == '/' && next == '/') {
                inLineComment = true;
                i++;
            } else if (c == '/' && next == '*') {
                inBlockComment = true;
                i++;
            } else {
                if (c == '"') inString = true;
                else if (c == '\'') inChar = true;
                out.append(c);
            }
        }
        return out.toString();
    }

    public static CompletableFuture<String> readStreamAsync(InputStream inputStream) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return readStreamCapped(inputStream, MAX_OUTPUT_BYTES);
            } catch (IOException e) {
                return "";
            }
        }, STREAM_EXECUTOR);
    }

    public static String collectStream(CompletableFuture<String> future) {
        try {
            return future.get(2, TimeUnit.SECONDS);
        } catch (Exception e) {
            future.cancel(true);
            return "";
        }
    }

    private static String readStreamCapped(InputStream inputStream, int maxBytes) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] data = new byte[1024];
        int nRead;
        int totalBytes = 0;
        boolean truncated = false;
        while ((nRead = inputStream.read(data, 0, data.length)) != -1) {
            if (totalBytes < maxBytes) {
                int toWrite = Math.min(nRead, maxBytes - totalBytes);
                buffer.write(data, 0, toWrite);
                totalBytes += toWrite;
                if (toWrite < nRead && !truncated) {
                    buffer.write("\n... [Output truncated at 200KB limit]".getBytes(StandardCharsets.UTF_8));
                    truncated = true;
                }
            } else if (!truncated) {
                buffer.write("\n... [Output truncated at 200KB limit]".getBytes(StandardCharsets.UTF_8));
                truncated = true;
            }
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }
}
