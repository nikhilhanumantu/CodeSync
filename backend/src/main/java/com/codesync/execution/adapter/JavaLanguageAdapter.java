package com.codesync.execution.adapter;

import com.codesync.execution.JavaSourceUtils;
import com.codesync.language.LanguageRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Multi-file Java 21 adapter supporting packaged projects, prog.java Wandbox proxying, and ProcessBuilder isolation.
 */
@Component
public class JavaLanguageAdapter extends AbstractLanguageAdapter {

    private static final List<String> JAVA_EXTENSIONS = List.of(".java");

    @Value("${codesync.execution.wandbox.compiler:openjdk-jdk-21+35}")
    private String configuredJavaCompiler;

    public JavaLanguageAdapter(LanguageRegistry registry) {
        super(registry);
    }

    @Override
    public String getLanguageId() {
        return "java";
    }

    @Override
    public List<Path> collectSourceFiles(Path rootPath, String entryFile) throws IOException {
        return collectByExtensions(rootPath, JAVA_EXTENSIONS);
    }

    @Override
    public WandboxPayload prepareWandboxPayload(Path rootPath, String entryFile) throws IOException {
        List<Path> javaFiles = collectSourceFiles(rootPath, entryFile);
        if (javaFiles.isEmpty()) {
            throw new IllegalArgumentException("No Java source files found in workspace to compile.");
        }

        List<Map<String, String>> codesList = new ArrayList<>();
        String detectedMainClass = null;
        Path entryFilePath = (entryFile != null && !entryFile.isBlank())
                ? rootPath.resolve(entryFile.replace('\\', '/')).normalize()
                : null;

        for (Path p : javaFiles) {
            String content = Files.readString(p, StandardCharsets.UTF_8);
            String pkg = JavaSourceUtils.extractPackageName(content);
            String fileName = p.getFileName().toString();
            String simpleClassName = fileName.endsWith(".java") ? fileName.substring(0, fileName.length() - 5) : fileName;
            String fullClassName = pkg.isEmpty() ? simpleClassName : pkg + "." + simpleClassName;
            String wandboxRelativePath = pkg.isEmpty() ? fileName : pkg.replace('.', '/') + "/" + fileName;

            if (JavaSourceUtils.hasMainMethod(content)) {
                if (p.toAbsolutePath().normalize().equals(entryFilePath != null ? entryFilePath.toAbsolutePath().normalize() : null)) {
                    detectedMainClass = fullClassName;
                } else if (detectedMainClass == null) {
                    detectedMainClass = fullClassName;
                }
            }

            String adjustedCode = JavaSourceUtils.ensurePublicClassIfPackaged(content, pkg, simpleClassName);
            Map<String, String> fileMap = new LinkedHashMap<>();
            fileMap.put("file", wandboxRelativePath);
            fileMap.put("code", adjustedCode);
            codesList.add(fileMap);
        }

        if (detectedMainClass == null || !JavaSourceUtils.isValidClassName(detectedMainClass)) {
            detectedMainClass = "Main";
        }

        String runnerCode = "class prog {\n"
                + "    public static void main(String[] args) throws Throwable {\n"
                + "        " + detectedMainClass + ".main(args);\n"
                + "    }\n"
                + "}\n";

        String compilerId = (configuredJavaCompiler != null && !configuredJavaCompiler.isBlank())
                ? configuredJavaCompiler
                : getDefinition().getWandboxCompiler();

        return new WandboxPayload(
                compilerId,
                runnerCode,
                codesList,
                null,
                null,
                12,
                rawStderr -> rawStderr.replaceAll("(?m)^\\s+at prog\\.main\\(prog\\.java:\\d+\\)$\\R?", "").trim()
        );
    }

    @Override
    public SandboxCommandSpec buildDockerCommand(Path rootPath, String entryFile) throws IOException {
        String mainClass = detectMainClass(rootPath, entryFile, "com.codesync.student.Main");
        if (!JavaSourceUtils.isValidClassName(mainClass)) {
            throw new IllegalArgumentException("Invalid Java main class identifier: " + mainClass);
        }
        return new SandboxCommandSpec(
                List.of(),
                List.of(),
                getDefinition().getDockerImage(),
                "mkdir -p bin && find . -name '*.java' | xargs javac -encoding UTF-8 -d bin && java -Xmx256m -cp bin \"$1\"",
                mainClass,
                Map.of()
        );
    }

    @Override
    public SandboxCommandSpec buildLocalCommand(Path rootPath, String entryFile) throws IOException {
        List<Path> javaPaths = collectSourceFiles(rootPath, entryFile);
        if (javaPaths.isEmpty()) {
            throw new IllegalArgumentException("No Java source files found to compile.");
        }

        Path binDir = rootPath.resolve("bin");
        Files.createDirectories(binDir);

        List<String> compileCmd = new ArrayList<>();
        compileCmd.add("javac");
        compileCmd.add("-d");
        compileCmd.add(binDir.toString());
        compileCmd.add("-sourcepath");
        compileCmd.add(rootPath.toString() + File.pathSeparator + rootPath.resolve("src/main/java"));
        compileCmd.add("-encoding");
        compileCmd.add("UTF-8");
        for (Path p : javaPaths) {
            compileCmd.add(rootPath.toAbsolutePath().normalize().relativize(p.toAbsolutePath().normalize()).toString());
        }

        String mainClass = detectMainClass(rootPath, entryFile, "Main");
        List<String> runCmd = List.of("java", "-cp", binDir.toString() + File.pathSeparator + ".", "-Xmx256m", mainClass);

        return new SandboxCommandSpec(compileCmd, runCmd, getDefinition().getDockerImage(), null, mainClass, Map.of());
    }

    @Override
    public boolean isLocallySupported() {
        return checkCommandExists(null, "javac", "-version");
    }

    private String detectMainClass(Path rootPath, String entryFile, String defaultFallback) {
        try {
            Path normalizedRoot = rootPath.toAbsolutePath().normalize();
            Path file = entryFile != null ? normalizedRoot.resolve(entryFile.replace('\\', '/')).normalize() : null;
            boolean hasMain = false;
            if (file != null && file.startsWith(normalizedRoot) && Files.exists(file)) {
                String code = Files.readString(file, StandardCharsets.UTF_8);
                if (JavaSourceUtils.hasMainMethod(code)) {
                    hasMain = true;
                }
            }
            if (!hasMain) {
                for (Path p : collectByExtensions(normalizedRoot, JAVA_EXTENSIONS)) {
                    String code = Files.readString(p, StandardCharsets.UTF_8);
                    if (JavaSourceUtils.hasMainMethod(code)) {
                        file = p;
                        break;
                    }
                }
            }
            if (file != null && Files.exists(file)) {
                String code = Files.readString(file, StandardCharsets.UTF_8);
                String packageName = JavaSourceUtils.extractPackageName(code);
                String simple = file.getFileName().toString().replace(".java", "");
                String fullClass = packageName.isEmpty() ? simple : packageName + "." + simple;
                if (!JavaSourceUtils.isValidClassName(fullClass)) {
                    throw new IllegalArgumentException("Invalid Java main class name: " + fullClass);
                }
                return fullClass;
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception ignored) {}
        return defaultFallback;
    }
}
