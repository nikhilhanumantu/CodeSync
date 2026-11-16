package com.codesync.execution;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Component
public class SafeLocalExecutionEngine implements JavaExecutionEngine {

    private static final Logger log = LoggerFactory.getLogger(SafeLocalExecutionEngine.class);
    private static final int MAX_OUTPUT_BYTES = 200 * 1024; // 200 KB limit

    @Override
    public String getRunnerName() {
        return "LOCAL_SANDBOX";
    }

    @Override
    public boolean isAvailable() {
        try {
            Process process = new ProcessBuilder("javac", "-version").start();
            return process.waitFor(3, TimeUnit.SECONDS) && process.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public ExecutionResult runJavaProject(Long jobId, String workDir, String entryFile, String standardInput,
                                         long timeoutSeconds, Consumer<Process> onProcessStart) {
        long startTime = System.currentTimeMillis();
        Path rootPath = Paths.get(workDir);

        if (!Files.exists(rootPath)) {
            return new ExecutionResult("FAILED", 1, "", "Working directory does not exist: " + workDir,
                    0, getRunnerName(), "Sandbox validation error");
        }

        try {
            // 1. Discover all .java files in the project directory
            List<String> javaFiles;
            try (Stream<Path> stream = Files.walk(rootPath)) {
                javaFiles = stream.filter(p -> p.toString().endsWith(".java"))
                        .map(p -> rootPath.relativize(p).toString())
                        .collect(Collectors.toList());
            }

            if (javaFiles.isEmpty()) {
                return new ExecutionResult("FAILED", 1, "", "No Java source files found to compile.",
                        System.currentTimeMillis() - startTime, getRunnerName(), "Safe Local Sandbox");
            }

            // 2. Compile via javac in an isolated child process
            Path binDir = rootPath.resolve("bin");
            Files.createDirectories(binDir);

            List<String> compileCmd = new ArrayList<>();
            compileCmd.add("javac");
            compileCmd.add("-d");
            compileCmd.add(binDir.toString());
            compileCmd.add("-sourcepath");
            compileCmd.add(rootPath.toString() + File.pathSeparator + rootPath.resolve("src/main/java").toString());
            compileCmd.add("-encoding");
            compileCmd.add("UTF-8");
            compileCmd.addAll(javaFiles);

            ProcessBuilder compilePb = new ProcessBuilder(compileCmd);
            compilePb.directory(rootPath.toFile());
            for (String varName : new String[]{"TEMP", "TMP", "USERPROFILE", "SystemDrive", "LOCALAPPDATA", "APPDATA"}) {
                if (System.getenv(varName) != null) {
                    compilePb.environment().put(varName, System.getenv(varName));
                }
            }
            Process compileProcess = compilePb.start();

            if (onProcessStart != null) {
                onProcessStart.accept(compileProcess);
            }

            String compileErrors = readStream(compileProcess.getErrorStream());
            boolean compiled = compileProcess.waitFor(timeoutSeconds, TimeUnit.SECONDS);

            if (!compiled) {
                compileProcess.destroyForcibly();
                return new ExecutionResult("TIMED_OUT", -1, "", "Compilation timed out after " + timeoutSeconds + " seconds.",
                        System.currentTimeMillis() - startTime, getRunnerName(), "Safe Local Sandbox (Process Terminated)");
            }

            if (compileProcess.exitValue() != 0) {
                return new ExecutionResult("FAILED", compileProcess.exitValue(), "", compileErrors,
                        System.currentTimeMillis() - startTime, getRunnerName(), "Safe Local Sandbox (Compilation Error)");
            }

            // 3. Find main class name
            String mainClassName = detectMainClass(rootPath, entryFile);

            // 4. Run Java program strictly OUTSIDE the Spring Boot JVM in an isolated child process
            List<String> runCmd = new ArrayList<>();
            runCmd.add("java");
            runCmd.add("-cp");
            runCmd.add(binDir.toString() + File.pathSeparator + ".");
            runCmd.add("-Xmx256m"); // Enforce 256MB memory ceiling
            runCmd.add(mainClassName);

            ProcessBuilder runPb = new ProcessBuilder(runCmd);
            runPb.directory(rootPath.toFile());

            // Sanitize environment variables to isolate from host secrets
            runPb.environment().clear();
            runPb.environment().put("PATH", System.getenv("PATH") != null ? System.getenv("PATH") : "");
            if (System.getenv("JAVA_HOME") != null) {
                runPb.environment().put("JAVA_HOME", System.getenv("JAVA_HOME"));
            }
            if (System.getenv("SystemRoot") != null) {
                runPb.environment().put("SystemRoot", System.getenv("SystemRoot"));
            }
            if (System.getenv("WINDIR") != null) {
                runPb.environment().put("WINDIR", System.getenv("WINDIR"));
            }
            for (String varName : new String[]{"TEMP", "TMP", "USERPROFILE", "SystemDrive", "LOCALAPPDATA", "APPDATA"}) {
                if (System.getenv(varName) != null) {
                    runPb.environment().put(varName, System.getenv(varName));
                }
            }

            Process runProcess = runPb.start();

            if (onProcessStart != null) {
                onProcessStart.accept(runProcess);
            }

            // Pipe optional standard input
            if (standardInput != null && !standardInput.isEmpty()) {
                try (OutputStream os = runProcess.getOutputStream()) {
                    os.write(standardInput.getBytes(StandardCharsets.UTF_8));
                    os.flush();
                } catch (IOException ignored) {}
            }

            String stdout = readStream(runProcess.getInputStream());
            String stderr = readStream(runProcess.getErrorStream());

            boolean finished = runProcess.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            long duration = System.currentTimeMillis() - startTime;

            if (!finished) {
                runProcess.destroyForcibly();
                return new ExecutionResult("TIMED_OUT", -1, stdout,
                        "Execution timed out after " + timeoutSeconds + " seconds.\n" + stderr,
                        duration, getRunnerName(), "Execution Timeout Enforced (Safe Local Sandbox)");
            }

            int exitCode = runProcess.exitValue();
            String status = exitCode == 0 ? "COMPLETED" : "FAILED";

            return new ExecutionResult(
                    status,
                    exitCode,
                    stdout,
                    stderr,
                    duration,
                    getRunnerName(),
                    "Executed in Process-Isolated Java Sandbox (Memory: 256MB limit, Non-JVM Child Process, Timeout: " + timeoutSeconds + "s)"
            );

        } catch (Exception e) {
            log.error("Execution error in SafeLocalExecutionEngine", e);
            return new ExecutionResult("FAILED", 1, "", "Runtime runner exception: " + e.getMessage(),
                    System.currentTimeMillis() - startTime, getRunnerName(), "Safe Local Sandbox Exception");
        }
    }

    private String detectMainClass(Path rootPath, String entryFile) {
        try {
            Path file = entryFile != null ? rootPath.resolve(entryFile) : null;
            boolean hasMain = false;
            if (file != null && Files.exists(file)) {
                String code = Files.readString(file);
                if (code.contains("public static void main")) {
                    hasMain = true;
                }
            }

            // If entryFile doesn't exist or doesn't have a main method, search project for a file with main()
            if (!hasMain) {
                try (Stream<Path> stream = Files.walk(rootPath)) {
                    List<Path> mains = stream.filter(p -> p.toString().endsWith(".java")).collect(Collectors.toList());
                    for (Path p : mains) {
                        String code = Files.readString(p);
                        if (code.contains("public static void main")) {
                            file = p;
                            break;
                        }
                    }
                }
            }

            if (file != null && Files.exists(file)) {
                String code = Files.readString(file);
                String packageName = "";
                for (String line : code.split("\n")) {
                    line = line.trim();
                    if (line.startsWith("package ") && line.endsWith(";")) {
                        packageName = line.substring(8, line.length() - 1).trim();
                        break;
                    }
                }
                String className = file.getFileName().toString().replace(".java", "");
                return packageName.isEmpty() ? className : packageName + "." + className;
            }
        } catch (Exception ignored) {}

        return "Main";
    }

    private String readStream(InputStream inputStream) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] data = new byte[1024];
        int nRead;
        int totalBytes = 0;
        while ((nRead = inputStream.read(data, 0, data.length)) != -1) {
            if (totalBytes < MAX_OUTPUT_BYTES) {
                int toWrite = Math.min(nRead, MAX_OUTPUT_BYTES - totalBytes);
                buffer.write(data, 0, toWrite);
                totalBytes += toWrite;
            } else {
                buffer.write("\n... [Output truncated at 200KB limit]".getBytes(StandardCharsets.UTF_8));
                break;
            }
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }
}
