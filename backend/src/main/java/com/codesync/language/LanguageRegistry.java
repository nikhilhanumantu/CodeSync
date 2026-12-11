package com.codesync.language;

import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Central registry of all languages supported by CodeSync.
 */
@Component
public class LanguageRegistry {

    private final Map<String, LanguageDefinition> languages = new LinkedHashMap<>();
    private final Map<String, LanguageDefinition> extensionIndex = new LinkedHashMap<>();

    public LanguageRegistry() {
        register(new LanguageDefinition(
                "java",
                "Java (JDK 21 LTS)",
                "coffee",
                ".java",
                List.of(".java"),
                "java",
                "openjdk-jdk-21+35",
                "eclipse-temurin:21-jdk-alpine",
                "src/main/java/com/codesync/student/Main.java",
                true,
                "Java 21 LTS"
        ));

        register(new LanguageDefinition(
                "cpp",
                "C++ (GCC 13 / C++20)",
                "memory",
                ".cpp",
                List.of(".cpp", ".cc", ".cxx", ".hpp"),
                "cpp",
                "gcc-13.2.0",
                "gcc:13",
                "main.cpp",
                true,
                "C++20"
        ));

        register(new LanguageDefinition(
                "c",
                "C (GCC 13 / C17)",
                "developer_board",
                ".c",
                List.of(".c", ".h"),
                "c",
                "gcc-13.2.0-c",
                "gcc:13",
                "main.c",
                true,
                "C17"
        ));

        register(new LanguageDefinition(
                "python",
                "Python 3",
                "terminal",
                ".py",
                List.of(".py"),
                "python",
                "cpython-3.12.16",
                "python:3.12-alpine",
                "main.py",
                false,
                "Python 3.12"
        ));

        register(new LanguageDefinition(
                "csharp",
                "C# (.NET / Mono)",
                "tag",
                ".cs",
                List.of(".cs"),
                "csharp",
                "mono-6.12.0.199",
                "mcr.microsoft.com/dotnet/sdk:8.0",
                "Program.cs",
                true,
                "C# (.NET)"
        ));

        register(new LanguageDefinition(
                "go",
                "Go (1.24)",
                "bolt",
                ".go",
                List.of(".go"),
                "go",
                "go-1.24.13",
                "golang:1.24-alpine",
                "main.go",
                true,
                "Go 1.24"
        ));

        register(new LanguageDefinition(
                "rust",
                "Rust",
                "settings",
                ".rs",
                List.of(".rs"),
                "rust",
                "rust-1.100.0",
                "rust:1.83-alpine",
                "main.rs",
                true,
                "Rust"
        ));
    }

    private void register(LanguageDefinition def) {
        languages.put(def.getId(), def);
        for (String ext : def.getExtensions()) {
            extensionIndex.putIfAbsent(ext.toLowerCase(Locale.ROOT), def);
        }
    }

    public Collection<LanguageDefinition> getAll() {
        return Collections.unmodifiableCollection(languages.values());
    }

    public Optional<LanguageDefinition> findById(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        String normalized = normalizeLanguageAlias(id.trim().toLowerCase(Locale.ROOT));
        return Optional.ofNullable(languages.get(normalized));
    }

    public LanguageDefinition getRequiredById(String id) {
        return findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Unsupported programming language: " + id));
    }

    public Optional<LanguageDefinition> findByExtension(String fileNameOrExt) {
        String ext = extractExtension(fileNameOrExt);
        if (ext == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(extensionIndex.get(ext));
    }

    public String resolveMonacoLanguage(String fileNameOrPath) {
        if (fileNameOrPath == null || fileNameOrPath.isBlank()) {
            return "plaintext";
        }
        String lower = fileNameOrPath.toLowerCase(Locale.ROOT);
        Optional<LanguageDefinition> registered = findByExtension(lower);
        if (registered.isPresent()) {
            return registered.get().getMonacoLanguage();
        }
        if (lower.endsWith(".xml") || lower.endsWith(".csproj")) return "xml";
        if (lower.endsWith(".json")) return "json";
        if (lower.endsWith(".md")) return "markdown";
        if (lower.endsWith(".html") || lower.endsWith(".htm")) return "html";
        if (lower.endsWith(".css")) return "css";
        if (lower.endsWith(".js") || lower.endsWith(".mjs")) return "javascript";
        if (lower.endsWith(".ts")) return "typescript";
        if (lower.endsWith(".yml") || lower.endsWith(".yaml")) return "yaml";
        if (lower.endsWith(".toml")) return "ini";
        if (lower.endsWith(".sql")) return "sql";
        if (lower.endsWith(".sh")) return "shell";
        return "plaintext";
    }

    public static String extractExtension(String fileNameOrExt) {
        if (fileNameOrExt == null || fileNameOrExt.isBlank()) {
            return null;
        }
        String trimmed = fileNameOrExt.trim().toLowerCase(Locale.ROOT);
        int dotIdx = trimmed.lastIndexOf('.');
        int slashIdx = Math.max(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('\\'));
        if (dotIdx >= 0 && dotIdx > slashIdx) {
            return trimmed.substring(dotIdx);
        }
        if (trimmed.startsWith(".")) {
            return trimmed;
        }
        return null;
    }

    private String normalizeLanguageAlias(String key) {
        return switch (key) {
            case "c++", "cplusplus" -> "cpp";
            case "py", "python3" -> "python";
            case "cs", "c#" -> "csharp";
            case "golang" -> "go";
            case "rs" -> "rust";
            default -> key;
        };
    }
}
