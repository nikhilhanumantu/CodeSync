package com.codesync.execution.adapter;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Process command specification for Docker or SafeLocal sandbox execution.
 */
public final class SandboxCommandSpec {

    private final List<String> compileCommand;
    private final List<String> runCommand;
    private final String dockerImage;
    private final String dockerShellCommand;
    private final String dockerArg;
    private final Map<String, String> extraEnv;

    public SandboxCommandSpec(
            List<String> compileCommand,
            List<String> runCommand,
            String dockerImage,
            String dockerShellCommand,
            String dockerArg,
            Map<String, String> extraEnv) {
        this.compileCommand = compileCommand != null ? List.copyOf(compileCommand) : List.of();
        this.runCommand = runCommand != null ? List.copyOf(runCommand) : List.of();
        this.dockerImage = dockerImage;
        this.dockerShellCommand = dockerShellCommand;
        this.dockerArg = dockerArg;
        this.extraEnv = extraEnv != null ? Collections.unmodifiableMap(extraEnv) : Map.of();
    }

    public List<String> getCompileCommand() { return compileCommand; }
    public List<String> getRunCommand() { return runCommand; }
    public String getDockerImage() { return dockerImage; }
    public String getDockerShellCommand() { return dockerShellCommand; }
    public String getDockerArg() { return dockerArg; }
    public Map<String, String> getExtraEnv() { return extraEnv; }
    public boolean hasCompileStep() { return !compileCommand.isEmpty(); }
}
