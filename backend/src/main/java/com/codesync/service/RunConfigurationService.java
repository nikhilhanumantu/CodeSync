package com.codesync.service;

import com.codesync.dto.ProjectRunConfiguration;
import com.codesync.language.LanguageDetector;
import com.codesync.model.Project;
import com.codesync.model.ProjectFile;
import com.codesync.model.Role;
import com.codesync.model.User;
import com.codesync.repository.ProjectFileRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

/**
 * Manages workspace run configurations persisted as .codesync/launch.json in project_files.
 */
@Service
public class RunConfigurationService {

    public static final String LAUNCH_CONFIG_PATH = ".codesync/launch.json";

    private final ProjectService projectService;
    private final ProjectFileRepository fileRepository;
    private final FileService fileService;
    private final LanguageDetector languageDetector;
    private final ObjectMapper objectMapper;

    public RunConfigurationService(ProjectService projectService,
                                   ProjectFileRepository fileRepository,
                                   FileService fileService,
                                   LanguageDetector languageDetector,
                                   ObjectMapper objectMapper) {
        this.projectService = projectService;
        this.fileRepository = fileRepository;
        this.fileService = fileService;
        this.languageDetector = languageDetector;
        this.objectMapper = objectMapper.copy().enable(SerializationFeature.INDENT_OUTPUT);
    }

    @Transactional(readOnly = true)
    public List<ProjectRunConfiguration> getConfigurations(Long projectId, User user) {
        Project project = projectService.getProjectById(projectId);
        projectService.checkPermission(project, user, Role.VIEWER);
        return readConfigurationsInternal(project);
    }

    @Transactional
    public List<ProjectRunConfiguration> saveConfiguration(Long projectId, ProjectRunConfiguration input, User user) {
        Project project = projectService.getProjectById(projectId);
        projectService.checkPermission(project, user, Role.EDITOR);

        String normalizedEntry = normalizeEntryPath(input.getEntryFile());
        List<ProjectFile> files = fileRepository.findByProjectOrderByIsDirectoryDescPathAsc(project);
        List<String> projectFilePaths = new ArrayList<>();
        for (ProjectFile pf : files) {
            if (!Boolean.TRUE.equals(pf.getIsDirectory()) && pf.getPath() != null) {
                projectFilePaths.add(pf.getPath());
            }
        }

        String resolvedLang = languageDetector.detect(normalizedEntry, input.getLanguage(), projectFilePaths, "java").getId();

        ProjectRunConfiguration sanitized = new ProjectRunConfiguration(
                input.getName().trim(),
                resolvedLang,
                normalizedEntry,
                input.getStdin()
        );

        List<ProjectRunConfiguration> configs = new ArrayList<>(readConfigurationsInternal(project));
        boolean updated = false;
        for (int i = 0; i < configs.size(); i++) {
            if (configs.get(i).getName() != null
                    && configs.get(i).getName().equalsIgnoreCase(sanitized.getName())) {
                configs.set(i, sanitized);
                updated = true;
                break;
            }
        }
        if (!updated) {
            configs.add(sanitized);
        }

        writeConfigurationsInternal(project, configs);
        return configs;
    }

    @Transactional
    public List<ProjectRunConfiguration> deleteConfiguration(Long projectId, String name, User user) {
        Project project = projectService.getProjectById(projectId);
        projectService.checkPermission(project, user, Role.EDITOR);

        List<ProjectRunConfiguration> configs = new ArrayList<>(readConfigurationsInternal(project));
        configs.removeIf(cfg -> cfg.getName() != null && cfg.getName().equalsIgnoreCase(name));
        writeConfigurationsInternal(project, configs);
        return configs;
    }

    private List<ProjectRunConfiguration> readConfigurationsInternal(Project project) {
        Optional<ProjectFile> launchOpt = fileRepository.findByProjectAndPath(project, LAUNCH_CONFIG_PATH);
        if (launchOpt.isEmpty()) {
            return List.of();
        }
        String raw = launchOpt.get().getContent();
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        try {
            JsonNode root = objectMapper.readTree(raw);
            if (root.isArray()) {
                return objectMapper.convertValue(root, new TypeReference<List<ProjectRunConfiguration>>() {});
            }
            if (root.isObject() && root.has("configurations")) {
                ProjectRunConfiguration.LaunchConfigDocument doc =
                        objectMapper.treeToValue(root, ProjectRunConfiguration.LaunchConfigDocument.class);
                return doc != null ? doc.getConfigurations() : List.of();
            }
            return List.of();
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid JSON inside " + LAUNCH_CONFIG_PATH + ": " + e.getMessage());
        }
    }

    private void writeConfigurationsInternal(Project project, List<ProjectRunConfiguration> configs) {
        ProjectRunConfiguration.LaunchConfigDocument doc = new ProjectRunConfiguration.LaunchConfigDocument();
        doc.setConfigurations(configs);
        try {
            String json = objectMapper.writeValueAsString(doc);
            fileService.saveOrUpdateFile(project, LAUNCH_CONFIG_PATH, json);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize " + LAUNCH_CONFIG_PATH, e);
        }
    }

    private String normalizeEntryPath(String rawPath) {
        if (rawPath == null || rawPath.isBlank()) {
            throw new IllegalArgumentException("Entry file path is required");
        }
        String cleaned = rawPath.trim().replace('\\', '/');
        while (cleaned.startsWith("/")) {
            cleaned = cleaned.substring(1);
        }
        Path base = Paths.get("workspace").toAbsolutePath().normalize();
        Path resolved = base.resolve(cleaned).normalize();
        if (!resolved.startsWith(base)) {
            throw new IllegalArgumentException("Entry file path escapes project workspace: " + rawPath);
        }
        return base.relativize(resolved).toString().replace('\\', '/');
    }
}
