package com.codesync.language;

import java.util.List;

/**
 * Immutable metadata descriptor for a programming language supported by CodeSync.
 */
public final class LanguageDefinition {

    private final String id;
    private final String displayName;
    private final String icon;
    private final String defaultExtension;
    private final List<String> extensions;
    private final String monacoLanguage;
    private final String wandboxCompiler;
    private final String dockerImage;
    private final String defaultEntryFile;
    private final boolean compiled;
    private final String runtimeBadge;

    public LanguageDefinition(
            String id,
            String displayName,
            String icon,
            String defaultExtension,
            List<String> extensions,
            String monacoLanguage,
            String wandboxCompiler,
            String dockerImage,
            String defaultEntryFile,
            boolean compiled,
            String runtimeBadge) {
        this.id = id;
        this.displayName = displayName;
        this.icon = icon;
        this.defaultExtension = defaultExtension;
        this.extensions = List.copyOf(extensions);
        this.monacoLanguage = monacoLanguage;
        this.wandboxCompiler = wandboxCompiler;
        this.dockerImage = dockerImage;
        this.defaultEntryFile = defaultEntryFile;
        this.compiled = compiled;
        this.runtimeBadge = runtimeBadge;
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public String getIcon() { return icon; }
    public String getDefaultExtension() { return defaultExtension; }
    public List<String> getExtensions() { return extensions; }
    public String getMonacoLanguage() { return monacoLanguage; }
    public String getWandboxCompiler() { return wandboxCompiler; }
    public String getDockerImage() { return dockerImage; }
    public String getDefaultEntryFile() { return defaultEntryFile; }
    public boolean isCompiled() { return compiled; }
    public String getRuntimeBadge() { return runtimeBadge; }
}
