package com.codesync.execution.adapter;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Language-specific payload prepared for Wandbox Cloud compilation & execution.
 */
public final class WandboxPayload {

    private final String compiler;
    private final String code;
    private final List<Map<String, String>> codes;
    private final String compilerOptionRaw;
    private final String runtimeOptionRaw;
    private final int waitSeconds;
    private final Function<String, String> stderrSanitizer;

    public WandboxPayload(
            String compiler,
            String code,
            List<Map<String, String>> codes,
            String compilerOptionRaw,
            String runtimeOptionRaw,
            int waitSeconds,
            Function<String, String> stderrSanitizer) {
        this.compiler = compiler;
        this.code = code;
        this.codes = codes != null ? List.copyOf(codes) : List.of();
        this.compilerOptionRaw = compilerOptionRaw;
        this.runtimeOptionRaw = runtimeOptionRaw;
        this.waitSeconds = waitSeconds;
        this.stderrSanitizer = stderrSanitizer != null ? stderrSanitizer : Function.identity();
    }

    public String getCompiler() { return compiler; }
    public String getCode() { return code; }
    public List<Map<String, String>> getCodes() { return codes; }
    public String getCompilerOptionRaw() { return compilerOptionRaw; }
    public String getRuntimeOptionRaw() { return runtimeOptionRaw; }
    public int getWaitSeconds() { return waitSeconds; }
    public Function<String, String> getStderrSanitizer() { return stderrSanitizer; }
}
