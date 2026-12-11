package com.codesync.language;

import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Resolves the target LanguageDefinition for an execution request using entry file extension,
 * sibling file inspection (for ambiguous .h headers), explicit override, and project fallback.
 */
@Component
public class LanguageDetector {

    private static final List<String> CPP_SIGNALS = List.of(".cpp", ".cc", ".cxx", ".hpp");
    private final LanguageRegistry registry;

    public LanguageDetector(LanguageRegistry registry) {
        this.registry = registry;
    }

    public boolean needsProjectPathsForDetection(String entryFile, String explicitLanguage) {
        String ext = LanguageRegistry.extractExtension(entryFile);
        if (".h".equals(ext)) {
            return true;
        }
        if (registry.findByExtension(entryFile).isPresent()) {
            return false;
        }
        return registry.findById(explicitLanguage).isEmpty();
    }

    public LanguageDefinition detect(
            String entryFile,
            String explicitLanguage,
            Collection<String> projectFilePaths,
            String projectDefaultLanguage) {

        String ext = LanguageRegistry.extractExtension(entryFile);
        if (".h".equals(ext)) {
            if (hasAnyExtension(projectFilePaths, CPP_SIGNALS)) {
                return registry.getRequiredById("cpp");
            }
            if (hasAnyExtension(projectFilePaths, List.of(".c"))) {
                return registry.getRequiredById("c");
            }
            if (explicitLanguage != null && !explicitLanguage.isBlank()) {
                Optional<LanguageDefinition> explicit = registry.findById(explicitLanguage);
                if (explicit.isPresent()) {
                    return explicit.get();
                }
            }
            return registry.getRequiredById("c");
        }

        Optional<LanguageDefinition> byEntry = registry.findByExtension(entryFile);
        if (byEntry.isPresent()) {
            return byEntry.get();
        }

        Optional<LanguageDefinition> byExplicit = registry.findById(explicitLanguage);
        if (byExplicit.isPresent()) {
            return byExplicit.get();
        }

        Optional<LanguageDefinition> byProject = registry.findById(projectDefaultLanguage);
        if (byProject.isPresent()) {
            return byProject.get();
        }

        return registry.getRequiredById("java");
    }

    private boolean hasAnyExtension(Collection<String> paths, List<String> suffixes) {
        if (paths == null || paths.isEmpty()) {
            return false;
        }
        for (String p : paths) {
            if (p == null) continue;
            String lower = p.toLowerCase(Locale.ROOT);
            for (String suffix : suffixes) {
                if (lower.endsWith(suffix)) {
                    return true;
                }
            }
        }
        return false;
    }
}
