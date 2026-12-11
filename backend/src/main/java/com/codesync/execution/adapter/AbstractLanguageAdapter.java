package com.codesync.execution.adapter;

import com.codesync.language.LanguageDefinition;
import com.codesync.language.LanguageRegistry;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Shared filesystem, command-probing, and multi-file bundling helpers for LanguageAdapter implementations.
 */
public abstract class AbstractLanguageAdapter implements LanguageAdapter {

    private static final Pattern SAFE_REL_PATH_PATTERN = Pattern.compile("^[A-Za-z0-9_./\\\\-]+$");
    protected final LanguageRegistry registry;

    protected AbstractLanguageAdapter(LanguageRegistry registry) {
        this.registry = registry;
    }

    @Override
    public LanguageDefinition getDefinition() {
        return registry.getRequiredById(getLanguageId());
    }

    protected List<Path> collectByExtensions(Path rootPath, List<String> extensions) throws IOException {
        Path normalizedRoot = rootPath.toAbsolutePath().normalize();
        if (!Files.exists(normalizedRoot)) {
            return List.of();
        }
        try (Stream<Path> stream = Files.walk(normalizedRoot)) {
            return stream
                    .filter(Files::isRegularFile)
                    .filter(p -> !isBuildOutputPath(normalizedRoot, p))
                    .filter(p -> matchesExtension(p.getFileName().toString(), extensions))
                    .sorted()
                    .collect(Collectors.toList());
        }
    }

    /**
     * Collects source files scoped to the entry file's directory when entryFile is nested
     * inside a subdirectory (to avoid duplicate main symbols across unrelated subprojects),
     * while preserving top-level project files when entryFile is at root.
     */
    protected List<Path> collectScopedSourceFiles(
            Path rootPath,
            String entryFile,
            List<String> extensions,
            List<String> headerExtensions) throws IOException {
        Path normalizedRoot = rootPath.toAbsolutePath().normalize();
        Path resolvedEntry = resolveEntryPath(normalizedRoot, entryFile, extensions);
        Path searchBase = (resolvedEntry != null && resolvedEntry.getParent() != null
                && !resolvedEntry.getParent().equals(normalizedRoot))
                ? resolvedEntry.getParent()
                : normalizedRoot;

        Set<Path> collected = new LinkedHashSet<>(collectByExtensions(searchBase, extensions));
        if (headerExtensions != null && !headerExtensions.isEmpty()) {
            collected.addAll(collectByExtensions(searchBase, headerExtensions));
            if (!searchBase.equals(normalizedRoot)) {
                collected.addAll(collectByExtensions(normalizedRoot, headerExtensions));
            }
        }
        if (resolvedEntry != null && Files.exists(resolvedEntry)) {
            collected.add(resolvedEntry);
        }
        return new ArrayList<>(collected);
    }

    protected Path resolveEntryPath(Path rootPath, String entryFile, List<String> extensions) throws IOException {
        Path normalizedRoot = rootPath.toAbsolutePath().normalize();
        if (entryFile != null && !entryFile.isBlank()) {
            Path candidate = normalizedRoot.resolve(entryFile.replace('\\', '/')).normalize();
            if (!candidate.startsWith(normalizedRoot)) {
                throw new IllegalArgumentException("Entry file escapes sandbox boundary: " + entryFile);
            }
            if (Files.exists(candidate) && Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        List<Path> candidates = collectByExtensions(normalizedRoot, extensions);
        return candidates.isEmpty() ? null : candidates.get(0);
    }

    protected List<Map<String, String>> buildSiblingCodes(
            Path baseDir,
            Path entryPath,
            List<Path> files) throws IOException {
        List<Map<String, String>> codes = new ArrayList<>();
        Path normalizedBase = baseDir.toAbsolutePath().normalize();
        Path normalizedEntry = entryPath.toAbsolutePath().normalize();

        for (Path f : files) {
            Path nf = f.toAbsolutePath().normalize();
            if (nf.equals(normalizedEntry)) {
                continue;
            }
            String rel = normalizedBase.relativize(nf).toString().replace('\\', '/');
            Map<String, String> item = new LinkedHashMap<>();
            item.put("file", rel);
            item.put("code", Files.readString(nf, StandardCharsets.UTF_8));
            codes.add(item);
        }
        return codes;
    }

    protected String toUnixRelPath(Path rootPath, Path file) {
        String rel = rootPath.toAbsolutePath().normalize().relativize(file.toAbsolutePath().normalize())
                .toString().replace('\\', '/');
        if (rel.isEmpty()) {
            return ".";
        }
        if (!SAFE_REL_PATH_PATTERN.matcher(rel).matches()) {
            throw new IllegalArgumentException("Unsafe characters in source path: " + rel);
        }
        return rel;
    }

    protected static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    protected static boolean matchesExtension(String name, List<String> extensions) {
        String lower = name.toLowerCase(Locale.ROOT);
        for (String ext : extensions) {
            if (lower.endsWith(ext.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    protected static boolean checkCommandExists(String expectedOutputPrefix, String... cmd) {
        try {
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            boolean finished = p.waitFor(3, TimeUnit.SECONDS);
            if (!finished) {
                p.destroyForcibly();
                return false;
            }
            if (p.exitValue() != 0) {
                return false;
            }
            return expectedOutputPrefix == null || expectedOutputPrefix.isEmpty()
                    || out.toLowerCase(Locale.ROOT).contains(expectedOutputPrefix.toLowerCase(Locale.ROOT));
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isBuildOutputPath(Path root, Path file) {
        String rel = root.relativize(file).toString().replace('\\', '/');
        return rel.equals("bin") || rel.startsWith("bin/")
                || rel.equals("target") || rel.startsWith("target/")
                || rel.startsWith("obj/") || rel.startsWith(".git/");
    }
}
