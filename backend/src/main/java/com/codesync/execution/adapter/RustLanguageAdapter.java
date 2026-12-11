package com.codesync.execution.adapter;

import com.codesync.language.LanguageRegistry;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Rust adapter using Wandbox rustc or Docker cargo --offline / rustc compilation.
 */
@Component
public class RustLanguageAdapter extends AbstractLanguageAdapter {

    private static final List<String> RS_EXTS = List.of(".rs");

    public RustLanguageAdapter(LanguageRegistry registry) {
        super(registry);
    }

    @Override
    public String getLanguageId() {
        return "rust";
    }

    @Override
    public List<Path> collectSourceFiles(Path rootPath, String entryFile) throws IOException {
        return collectScopedSourceFiles(rootPath, entryFile, RS_EXTS, List.of());
    }

    @Override
    public WandboxPayload prepareWandboxPayload(Path rootPath, String entryFile) throws IOException {
        Path entryPath = resolveEntryPath(rootPath, entryFile, RS_EXTS);
        if (entryPath == null) {
            throw new IllegalArgumentException("No Rust (.rs) source file found.");
        }
        Path entryDir = entryPath.getParent() != null ? entryPath.getParent() : rootPath;
        List<Path> rsFiles = collectSourceFiles(rootPath, entryFile);
        List<Map<String, String>> codes = buildSiblingCodes(entryDir, entryPath, rsFiles);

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
        Path entryPath = resolveEntryPath(rootPath, entryFile, RS_EXTS);
        if (entryPath == null) {
            throw new IllegalArgumentException("No Rust (.rs) source file found.");
        }
        boolean hasCargoToml = Files.exists(rootPath.resolve("Cargo.toml"));
        String relEntry = toUnixRelPath(rootPath, entryPath);
        String dockerCmd = hasCargoToml
                ? "cargo run --offline"
                : "rustc \"$1\" -O -o /tmp/app && /tmp/app";
        return new SandboxCommandSpec(
                List.of(),
                List.of(),
                getDefinition().getDockerImage(),
                dockerCmd,
                relEntry,
                Map.of()
        );
    }

    @Override
    public SandboxCommandSpec buildLocalCommand(Path rootPath, String entryFile) throws IOException {
        Path entryPath = resolveEntryPath(rootPath, entryFile, RS_EXTS);
        if (entryPath == null) {
            throw new IllegalArgumentException("No Rust (.rs) source file found.");
        }
        if (Files.exists(rootPath.resolve("Cargo.toml")) && checkCommandExists(null, "cargo", "--version")) {
            return new SandboxCommandSpec(
                    List.of(),
                    List.of("cargo", "run", "--offline"),
                    getDefinition().getDockerImage(),
                    null,
                    toUnixRelPath(rootPath, entryPath),
                    Map.of()
            );
        }
        Path outBin = rootPath.toAbsolutePath().normalize().resolve(isWindows() ? "app.exe" : "app");
        List<String> compileCmd = List.of("rustc", toUnixRelPath(rootPath, entryPath), "-O", "-o", outBin.toString());
        return new SandboxCommandSpec(
                compileCmd,
                List.of(outBin.toString()),
                getDefinition().getDockerImage(),
                null,
                toUnixRelPath(rootPath, entryPath),
                Map.of()
        );
    }

    @Override
    public boolean isLocallySupported() {
        return checkCommandExists(null, "rustc", "--version")
                || checkCommandExists(null, "cargo", "--version");
    }
}
