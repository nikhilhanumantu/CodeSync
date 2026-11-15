package com.codesync.execution;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Component
public class DockerExecutionEngine implements JavaExecutionEngine {

    private static final Logger log = LoggerFactory.getLogger(DockerExecutionEngine.class);
    private static final String DOCKER_IMAGE = "eclipse-temurin:21-jdk-alpine";
    private static final int MAX_OUTPUT_BYTES = 200 * 1024; // 200 KB limit

    @Override
    public String getRunnerName() {
        return "DOCKER";
    }

    @Override
    public boolean isAvailable() {
        try {
            Process process = new ProcessBuilder("docker", "info").start();
            return process.waitFor(2, TimeUnit.SECONDS) && process.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public ExecutionResult runJavaProject(Long jobId, String workDir, String entryFile, String standardInput,
                                         long timeoutSeconds, Consumer<Process> onProcessStart) {
        long startTime = System.currentTimeMillis();
        Path rootPath = Paths.get(workDir).toAbsolutePath();
        String containerName = jobId != null ? "codesync-job-" + jobId : "codesync-run-" + System.currentTimeMillis();

        try {
            String mainClass = detectMainClass(rootPath, entryFile);

            // Docker execution with strict security constraints:
            // --network none (strictly no internet/network access)
            // --memory 256m (enforced RAM limit)
            // --cpus 1.0 (CPU quota limit)
            // --pids-limit 64 (fork bomb prevention)
            // --rm (instant ephemeral cleanup)
            // -v workDir:/workspace:rw (isolated volume)
            List<String> dockerCmd = new ArrayList<>();
            dockerCmd.add("docker");
            dockerCmd.add("run");
            dockerCmd.add("--rm");
            dockerCmd.add("--name");
            dockerCmd.add(containerName);
            if (standardInput != null && !standardInput.isEmpty()) {
                dockerCmd.add("-i");
            }
            dockerCmd.add("--network");
            dockerCmd.add("none");
            dockerCmd.add("--memory");
            dockerCmd.add("256m");
            dockerCmd.add("--cpus");
            dockerCmd.add("1.0");
            dockerCmd.add("--pids-limit");
            dockerCmd.add("64");
            dockerCmd.add("-v");
            dockerCmd.add(rootPath.toString().replace("\\", "/") + ":/workspace:rw");
            dockerCmd.add("-w");
            dockerCmd.add("/workspace");
            dockerCmd.add(DOCKER_IMAGE);
            dockerCmd.add("sh");
            dockerCmd.add("-c");
            dockerCmd.add("mkdir -p bin && find . -name '*.java' | xargs javac -encoding UTF-8 -d bin && java -Xmx256m -cp bin " + mainClass);

            ProcessBuilder pb = new ProcessBuilder(dockerCmd);
            Process process = pb.start();

            if (onProcessStart != null) {
                onProcessStart.accept(process);
            }

            // Pipe standard input if provided
            if (standardInput != null && !standardInput.isEmpty()) {
                try (OutputStream os = process.getOutputStream()) {
                    os.write(standardInput.getBytes(StandardCharsets.UTF_8));
                    os.flush();
                } catch (IOException ignored) {}
            }

            String stdout = readStream(process.getInputStream());
            String stderr = readStream(process.getErrorStream());

            boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            long duration = System.currentTimeMillis() - startTime;

            if (!finished) {
                process.destroyForcibly();
                try {
                    new ProcessBuilder("docker", "kill", containerName).start().waitFor(2, TimeUnit.SECONDS);
                } catch (Exception ignored) {}

                return new ExecutionResult("TIMED_OUT", -1, stdout,
                        "Docker container execution timed out after " + timeoutSeconds + " seconds.\n" + stderr,
                        duration, getRunnerName(), "Docker Isolated Sandbox (Network Disabled, 256MB RAM Limit)");
            }

            int exitCode = process.exitValue();
            String status = exitCode == 0 ? "COMPLETED" : "FAILED";

            return new ExecutionResult(
                    status,
                    exitCode,
                    stdout,
                    stderr,
                    duration,
                    getRunnerName(),
                    "Executed in Production Docker Container (Isolated Sandbox, Network: NONE, RAM: 256MB, CPUs: 1.0)"
            );

        } catch (Exception e) {
            log.error("Docker execution failed", e);
            try {
                new ProcessBuilder("docker", "rm", "-f", containerName).start();
            } catch (Exception ignored) {}

            return new ExecutionResult("FAILED", 1, "", "Docker runner exception: " + e.getMessage(),
                    System.currentTimeMillis() - startTime, getRunnerName(), "Docker Execution Exception");
        }
    }

    private String detectMainClass(Path rootPath, String entryFile) {
        try {
            Path file = entryFile != null ? rootPath.resolve(entryFile) : null;
            if (file != null && Files.exists(file)) {
                String code = Files.readString(file);
                if (code.contains("public static void main")) {
                    return extractFullClassName(file, code);
                }
            }

            try (Stream<Path> stream = Files.walk(rootPath)) {
                List<Path> mains = stream.filter(p -> p.toString().endsWith(".java")).collect(Collectors.toList());
                for (Path p : mains) {
                    String code = Files.readString(p);
                    if (code.contains("public static void main")) {
                        return extractFullClassName(p, code);
                    }
                }
            }
        } catch (Exception ignored) {}

        return "com.codesync.student.Main";
    }

    private String extractFullClassName(Path file, String code) {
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
