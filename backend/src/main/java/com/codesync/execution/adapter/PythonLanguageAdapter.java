package com.codesync.execution.adapter;

import com.codesync.language.LanguageRegistry;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Python 3 execution adapter preserving sibling module imports via PYTHONPATH and Wandbox codes.
 */
@Component
public class PythonLanguageAdapter extends AbstractLanguageAdapter {

    private static final List<String> PY_EXTS = List.of(".py");

    public PythonLanguageAdapter(LanguageRegistry registry) {
        super(registry);
    }

    @Override
    public String getLanguageId() {
        return "python";
    }

    @Override
    public List<Path> collectSourceFiles(Path rootPath, String entryFile) throws IOException {
        return collectByExtensions(rootPath, PY_EXTS);
    }

    @Override
    public WandboxPayload prepareWandboxPayload(Path rootPath, String entryFile) throws IOException {
        Path entryPath = resolveEntryPath(rootPath, entryFile, PY_EXTS);
        if (entryPath == null) {
            throw new IllegalArgumentException("No Python script found to execute.");
        }
        Path entryDir = entryPath.getParent() != null ? entryPath.getParent() : rootPath;
        List<Path> pyFiles = collectScopedSourceFiles(rootPath, entryFile, PY_EXTS, List.of());
        List<Map<String, String>> codes = buildSiblingCodes(entryDir, entryPath, pyFiles);

        return new WandboxPayload(
                getDefinition().getWandboxCompiler(),
                Files.readString(entryPath, StandardCharsets.UTF_8),
                codes,
                null,
                null,
                14,
                null
        );
    }

    @Override
    public SandboxCommandSpec buildDockerCommand(Path rootPath, String entryFile) throws IOException {
        Path entryPath = resolveEntryPath(rootPath, entryFile, PY_EXTS);
        if (entryPath == null) {
            throw new IllegalArgumentException("No Python script found.");
        }
        String relEntry = toUnixRelPath(rootPath, entryPath);
        return new SandboxCommandSpec(
                List.of(),
                List.of(),
                getDefinition().getDockerImage(),
                "PYTHONPATH=/workspace python3 \"$1\"",
                relEntry,
                Map.of()
        );
    }

    @Override
    public SandboxCommandSpec buildLocalCommand(Path rootPath, String entryFile) throws IOException {
        Path entryPath = resolveEntryPath(rootPath, entryFile, PY_EXTS);
        if (entryPath == null) {
            throw new IllegalArgumentException("No Python script found.");
        }
        String pyBin = resolvePythonBinary();
        String relEntry = toUnixRelPath(rootPath, entryPath);
        String pythonPath = rootPath.toAbsolutePath().normalize().toString();
        if (entryPath.getParent() != null) {
            pythonPath = entryPath.getParent().toAbsolutePath().normalize()
                    + java.io.File.pathSeparator + pythonPath;
        }
        return new SandboxCommandSpec(
                List.of(),
                List.of(pyBin, relEntry),
                getDefinition().getDockerImage(),
                null,
                relEntry,
                Map.of("PYTHONPATH", pythonPath)
        );
    }

    @Override
    public boolean isLocallySupported() {
        return checkCommandExists("Python 3", "python3", "--version")
                || checkCommandExists("Python 3", "python", "--version");
    }

    private String resolvePythonBinary() {
        if (checkCommandExists("Python 3", "python3", "--version")) {
            return "python3";
        }
        return "python";
    }
}
