package com.codesync.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.ArrayList;
import java.util.List;

/**
 * Workspace-level run configuration stored inside .codesync/launch.json.
 */
public class ProjectRunConfiguration {

    @NotBlank(message = "Configuration name is required")
    private String name;

    private String language;

    @NotBlank(message = "Entry file is required")
    private String entryFile;

    private String stdin;

    public ProjectRunConfiguration() {}

    public ProjectRunConfiguration(String name, String language, String entryFile, String stdin) {
        this.name = name;
        this.language = language;
        this.entryFile = entryFile;
        this.stdin = stdin;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public String getEntryFile() {
        return entryFile;
    }

    public void setEntryFile(String entryFile) {
        this.entryFile = entryFile;
    }

    public String getStdin() {
        return stdin;
    }

    public void setStdin(String stdin) {
        this.stdin = stdin;
    }

    public static class LaunchConfigDocument {
        private String version = "1.0";
        private List<ProjectRunConfiguration> configurations = new ArrayList<>();

        public String getVersion() {
            return version;
        }

        public void setVersion(String version) {
            this.version = version;
        }

        public List<ProjectRunConfiguration> getConfigurations() {
            return configurations;
        }

        public void setConfigurations(List<ProjectRunConfiguration> configurations) {
            this.configurations = configurations != null ? configurations : new ArrayList<>();
        }
    }
}
