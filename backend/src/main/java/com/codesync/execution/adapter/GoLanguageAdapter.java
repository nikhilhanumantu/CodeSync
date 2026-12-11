package com.codesync.execution.adapter;

import com.codesync.language.LanguageRegistry;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Go execution adapter compiling entry + sibling package .go files.
 */
@Component
public class GoLanguageAdapter extends AbstractLanguageAdapter {

    private static final List<String> GO_EXTS = List.of(".go");

    public GoLanguageAdapter(LanguageRegistry registry) {
        super(registry);
    }

    @Override
    public String getLanguageId() {
        return "go";
    }

    @Override
    public List<Path> collectSourceFiles(Path rootPath, String entryFile) throws IOException {
        return collectScopedSourceFiles(rootPath, entryFile, GO_EXTS, List.of());
    }

    @Override
    public WandboxPayload prepareWandboxPayload(Path rootPath, String entryFile) throws IOException {
        Path entryPath = resolveEntryPath(rootPath, entryFile, GO_EXTS);
        if (entryPath == null) {
            throw new IllegalArgumentException("No Go (.go) source file found.");
        }
        Path entryDir = entryPath.getParent() != null ? entryPath.getParent() : rootPath;
        List<Path> goFiles = collectSourceFiles(rootPath, entryFile);
        List<Map<String, String>> codes = buildSiblingCodes(entryDir, entryPath, goFiles);

        return new WandboxPayload(
                getDefinition().getWandboxCompiler(),
                Files.readString(entryPath, StandardCharsets.UTF_8),
                codes,
                null,
                null,
                42,
                null
        );
    }

    @Override
    public SandboxCommandSpec buildDockerCommand(Path rootPath, String entryFile) throws IOException {
        Path entryPath = resolveEntryPath(rootPath, entryFile, GO_EXTS);
        if (entryPath == null) {
            throw new IllegalArgumentException("No Go (.go) source file found.");
        }
        String relDir = toUnixRelPath(rootPath, entryPath.getParent() != null ? entryPath.getParent() : rootPath);
        boolean hasGoMod = Files.exists(rootPath.resolve("go.mod"));
        String dockerCmd = hasGoMod
                ? "GOCACHE=/tmp/gocache go run ."
                : "GOCACHE=/tmp/gocache go run \"$1\"/*.go";
        return new SandboxCommandSpec(
                List.of(),
                List.of(),
                getDefinition().getDockerImage(),
                dockerCmd,
                relDir,
                Map.of()
        );
    }

    @Override
    public SandboxCommandSpec buildLocalCommand(Path rootPath, String entryFile) throws IOException {
        Path entryPath = resolveEntryPath(rootPath, entryFile, GO_EXTS);
        if (entryPath == null) {
            throw new IllegalArgumentException("No Go (.go) source file found.");
        }
        List<String> runCmd = new ArrayList<>();
        runCmd.add("go");
        runCmd.add("run");
        for (Path p : collectSourceFiles(rootPath, entryFile)) {
            runCmd.add(toUnixRelPath(rootPath, p));
        }
        return new SandboxCommandSpec(
                List.of(),
                runCmd,
                getDefinition().getDockerImage(),
                null,
                toUnixRelPath(rootPath, entryPath),
                Map.of()
        );
    }

    @Override
    public boolean isLocallySupported() {
        return checkCommandExists("go version", "go", "version");
    }
}
