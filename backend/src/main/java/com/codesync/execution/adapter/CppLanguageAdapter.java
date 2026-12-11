package com.codesync.execution.adapter;

import com.codesync.language.LanguageRegistry;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * C++20 adapter compiling entry + sibling .cpp/.cc/.cxx translation units and .hpp/.h headers.
 */
@Component
public class CppLanguageAdapter extends AbstractLanguageAdapter {

    private static final List<String> SOURCE_EXTS = List.of(".cpp", ".cc", ".cxx");
    private static final List<String> HEADER_EXTS = List.of(".hpp", ".h");

    public CppLanguageAdapter(LanguageRegistry registry) {
        super(registry);
    }

    @Override
    public String getLanguageId() {
        return "cpp";
    }

    @Override
    public List<Path> collectSourceFiles(Path rootPath, String entryFile) throws IOException {
        return collectScopedSourceFiles(rootPath, entryFile, SOURCE_EXTS, HEADER_EXTS);
    }

    @Override
    public WandboxPayload prepareWandboxPayload(Path rootPath, String entryFile) throws IOException {
        Path entryPath = resolveEntryPath(rootPath, entryFile, SOURCE_EXTS);
        if (entryPath == null) {
            throw new IllegalArgumentException("No C++ source file found to compile.");
        }
        Path entryDir = entryPath.getParent() != null ? entryPath.getParent() : rootPath;
        List<Path> allFiles = collectSourceFiles(rootPath, entryFile);
        List<Map<String, String>> codes = buildSiblingCodes(entryDir, entryPath, allFiles);

        List<String> compilerOpts = new ArrayList<>();
        compilerOpts.add("-std=c++20");
        compilerOpts.add("-O2");
        compilerOpts.add("-I.");
        for (Map<String, String> c : codes) {
            String f = c.get("file");
            if (matchesExtension(f, SOURCE_EXTS)) {
                compilerOpts.add(f);
            }
        }

        return new WandboxPayload(
                getDefinition().getWandboxCompiler(),
                Files.readString(entryPath, StandardCharsets.UTF_8),
                codes,
                String.join("\n", compilerOpts),
                null,
                35,
                null
        );
    }

    @Override
    public SandboxCommandSpec buildDockerCommand(Path rootPath, String entryFile) throws IOException {
        Path entryPath = resolveEntryPath(rootPath, entryFile, SOURCE_EXTS);
        if (entryPath == null) {
            throw new IllegalArgumentException("No C++ source file found.");
        }
        String relDir = toUnixRelPath(rootPath, entryPath.getParent() != null ? entryPath.getParent() : rootPath);
        if (relDir.isEmpty()) relDir = ".";
        return new SandboxCommandSpec(
                List.of(),
                List.of(),
                getDefinition().getDockerImage(),
                "g++ -std=c++20 -O2 -I. $(find \"$1\" -maxdepth 2 \\( -name '*.cpp' -o -name '*.cc' -o -name '*.cxx' \\)) -o /tmp/app && /tmp/app",
                relDir,
                Map.of()
        );
    }

    @Override
    public SandboxCommandSpec buildLocalCommand(Path rootPath, String entryFile) throws IOException {
        Path entryPath = resolveEntryPath(rootPath, entryFile, SOURCE_EXTS);
        if (entryPath == null) {
            throw new IllegalArgumentException("No C++ source file found.");
        }
        List<Path> sources = collectSourceFiles(rootPath, entryFile);
        Path outBin = rootPath.toAbsolutePath().normalize().resolve(isWindows() ? "app.exe" : "app");

        List<String> compileCmd = new ArrayList<>();
        compileCmd.add("g++");
        compileCmd.add("-std=c++20");
        compileCmd.add("-O2");
        compileCmd.add("-I" + rootPath.toAbsolutePath().normalize());
        for (Path p : sources) {
            if (matchesExtension(p.getFileName().toString(), SOURCE_EXTS)) {
                compileCmd.add(toUnixRelPath(rootPath, p));
            }
        }
        compileCmd.add("-o");
        compileCmd.add(outBin.toString());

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
        return checkCommandExists(null, "g++", "--version");
    }
}
