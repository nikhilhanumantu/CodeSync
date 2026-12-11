package com.codesync.execution.adapter;

import com.codesync.language.LanguageRegistry;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * C# adapter targeting Wandbox Mono, Docker .NET SDK (csproj or standalone), and local dotnet/mcs.
 */
@Component
public class CSharpLanguageAdapter extends AbstractLanguageAdapter {

    private static final List<String> CS_EXTS = List.of(".cs");

    public CSharpLanguageAdapter(LanguageRegistry registry) {
        super(registry);
    }

    @Override
    public String getLanguageId() {
        return "csharp";
    }

    @Override
    public List<Path> collectSourceFiles(Path rootPath, String entryFile) throws IOException {
        return collectScopedSourceFiles(rootPath, entryFile, CS_EXTS, List.of());
    }

    @Override
    public WandboxPayload prepareWandboxPayload(Path rootPath, String entryFile) throws IOException {
        Path entryPath = resolveEntryPath(rootPath, entryFile, CS_EXTS);
        if (entryPath == null) {
            throw new IllegalArgumentException("No C# (.cs) source file found.");
        }
        Path entryDir = entryPath.getParent() != null ? entryPath.getParent() : rootPath;
        List<Path> csFiles = collectSourceFiles(rootPath, entryFile);
        List<Map<String, String>> codes = buildSiblingCodes(entryDir, entryPath, csFiles);

        List<String> extraSources = new ArrayList<>();
        for (Map<String, String> c : codes) {
            extraSources.add(c.get("file"));
        }
        String opts = extraSources.isEmpty() ? null : String.join("\n", extraSources);

        return new WandboxPayload(
                getDefinition().getWandboxCompiler(),
                Files.readString(entryPath, StandardCharsets.UTF_8),
                codes,
                opts,
                null,
                16,
                null
        );
    }

    @Override
    public SandboxCommandSpec buildDockerCommand(Path rootPath, String entryFile) throws IOException {
        Path entryPath = resolveEntryPath(rootPath, entryFile, CS_EXTS);
        if (entryPath == null) {
            throw new IllegalArgumentException("No C# (.cs) source file found.");
        }
        String relEntry = toUnixRelPath(rootPath, entryPath);
        boolean hasCsproj = !collectByExtensions(rootPath, List.of(".csproj")).isEmpty();
        String dockerCmd = hasCsproj
                ? "DOTNET_CLI_TELEMETRY_OPTOUT=1 dotnet run --no-restore --project \"$(dirname \"$1\")\""
                : "mkdir -p /tmp/csapp && cp \"$1\" /tmp/csapp/Program.cs && printf '<Project Sdk=\"Microsoft.NET.Sdk\"><PropertyGroup><OutputType>Exe</OutputType><TargetFramework>net8.0</TargetFramework></PropertyGroup></Project>' > /tmp/csapp/app.csproj && DOTNET_CLI_TELEMETRY_OPTOUT=1 dotnet run --project /tmp/csapp --no-restore";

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
        Path entryPath = resolveEntryPath(rootPath, entryFile, CS_EXTS);
        if (entryPath == null) {
            throw new IllegalArgumentException("No C# (.cs) source file found.");
        }
        if (checkCommandExists(null, "mcs", "--version")) {
            Path outExe = rootPath.toAbsolutePath().normalize().resolve("app.exe");
            List<String> compileCmd = new ArrayList<>();
            compileCmd.add("mcs");
            compileCmd.add("-out:" + outExe);
            for (Path p : collectSourceFiles(rootPath, entryFile)) {
                compileCmd.add(toUnixRelPath(rootPath, p));
            }
            List<String> runCmd = isWindows()
                    ? List.of(outExe.toString())
                    : List.of("mono", outExe.toString());
            return new SandboxCommandSpec(compileCmd, runCmd, getDefinition().getDockerImage(), null, toUnixRelPath(rootPath, entryPath), Map.of());
        }
        return new SandboxCommandSpec(
                List.of(),
                List.of("dotnet", "run", "--no-restore"),
                getDefinition().getDockerImage(),
                null,
                toUnixRelPath(rootPath, entryPath),
                Map.of("DOTNET_CLI_TELEMETRY_OPTOUT", "1")
        );
    }

    @Override
    public boolean isLocallySupported() {
        return checkCommandExists(null, "mcs", "--version")
                || checkCommandExists(null, "dotnet", "--version");
    }
}
