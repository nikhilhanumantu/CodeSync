package com.codesync.controller;

import com.codesync.dto.ApiResponse;
import com.codesync.dto.FileDto;
import com.codesync.model.Project;
import com.codesync.model.ProjectFile;
import com.codesync.model.User;
import com.codesync.service.AuthService;
import com.codesync.service.FileService;
import com.codesync.service.ProjectService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/files")
public class FileController {

    private final FileService fileService;
    private final ProjectService projectService;
    private final AuthService authService;

    public FileController(FileService fileService, ProjectService projectService, AuthService authService) {
        this.fileService = fileService;
        this.projectService = projectService;
        this.authService = authService;
    }

    @GetMapping("/project/{projectId}")
    public ResponseEntity<ApiResponse<List<FileDto.FileResponse>>> getProjectFiles(@PathVariable Long projectId) {
        User user = authService.getCurrentAuthenticatedUser();
        Project project = projectService.getProjectById(projectId);
        projectService.checkPermission(project, user, com.codesync.model.Role.VIEWER);

        List<ProjectFile> files = fileService.getFilesForProject(project);
        List<FileDto.FileResponse> resp = files.stream().map(this::toResponse).collect(Collectors.toList());
        return ResponseEntity.ok(ApiResponse.success(resp));
    }

    @GetMapping("/tree/{projectId}")
    public ResponseEntity<ApiResponse<List<FileDto.FileNode>>> getFileTree(@PathVariable Long projectId) {
        User user = authService.getCurrentAuthenticatedUser();
        Project project = projectService.getProjectById(projectId);
        projectService.checkPermission(project, user, com.codesync.model.Role.VIEWER);

        List<FileDto.FileNode> tree = fileService.getFileTree(project);
        return ResponseEntity.ok(ApiResponse.success(tree));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<FileDto.FileResponse>> getFile(@PathVariable Long id) {
        User user = authService.getCurrentAuthenticatedUser();
        ProjectFile file = fileService.getFileById(id);
        projectService.checkPermission(file.getProject(), user, com.codesync.model.Role.VIEWER);
        return ResponseEntity.ok(ApiResponse.success(toResponse(file)));
    }

    @PostMapping("/project/{projectId}")
    public ResponseEntity<ApiResponse<FileDto.FileResponse>> createFile(
            @PathVariable Long projectId, @Valid @RequestBody FileDto.CreateFileRequest request) {
        User user = authService.getCurrentAuthenticatedUser();
        Project project = projectService.getProjectById(projectId);
        projectService.checkPermission(project, user, com.codesync.model.Role.EDITOR);

        ProjectFile file = fileService.createFile(project, request);
        return ResponseEntity.ok(ApiResponse.success(toResponse(file), "File created successfully"));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<FileDto.FileResponse>> updateFile(
            @PathVariable Long id, @RequestBody FileDto.UpdateFileRequest request) {
        User user = authService.getCurrentAuthenticatedUser();
        ProjectFile file = fileService.getFileById(id);
        projectService.checkPermission(file.getProject(), user, com.codesync.model.Role.EDITOR);

        file.setContent(request.getContent());
        ProjectFile saved = fileService.saveOrUpdateFile(file.getProject(), file.getPath(), request.getContent());
        return ResponseEntity.ok(ApiResponse.success(toResponse(saved), "File updated successfully"));
    }

    @PostMapping("/project/{projectId}/save")
    public ResponseEntity<ApiResponse<FileDto.FileResponse>> saveFileByPath(
            @PathVariable Long projectId, @Valid @RequestBody FileDto.CreateFileRequest request) {
        User user = authService.getCurrentAuthenticatedUser();
        Project project = projectService.getProjectById(projectId);
        projectService.checkPermission(project, user, com.codesync.model.Role.EDITOR);

        ProjectFile file = fileService.saveOrUpdateFile(project, request.getPath(), request.getContent());
        return ResponseEntity.ok(ApiResponse.success(toResponse(file), "File saved"));
    }

    @PutMapping("/project/{projectId}/rename")
    public ResponseEntity<ApiResponse<FileDto.FileResponse>> renameFile(
            @PathVariable Long projectId,
            @RequestParam String oldPath,
            @RequestParam String newPath) {
        User user = authService.getCurrentAuthenticatedUser();
        Project project = projectService.getProjectById(projectId);
        projectService.checkPermission(project, user, com.codesync.model.Role.EDITOR);

        ProjectFile file = fileService.renameFile(project, oldPath, newPath);
        return ResponseEntity.ok(ApiResponse.success(toResponse(file), "File renamed successfully"));
    }

    @DeleteMapping("/project/{projectId}")
    public ResponseEntity<ApiResponse<Void>> deleteFile(
            @PathVariable Long projectId, @RequestParam String path) {
        User user = authService.getCurrentAuthenticatedUser();
        Project project = projectService.getProjectById(projectId);
        projectService.checkPermission(project, user, com.codesync.model.Role.EDITOR);

        fileService.deleteFile(project, path);
        return ResponseEntity.ok(ApiResponse.success(null, "File deleted successfully"));
    }

    private FileDto.FileResponse toResponse(ProjectFile f) {
        FileDto.FileResponse r = new FileDto.FileResponse();
        r.setId(f.getId());
        r.setProjectId(f.getProject().getId());
        r.setName(f.getName());
        r.setPath(f.getPath());
        r.setIsDirectory(f.getIsDirectory());
        r.setContent(f.getContent());
        r.setLanguage(f.getLanguage());
        r.setSizeBytes(f.getSizeBytes());
        r.setUpdatedAt(f.getUpdatedAt());
        return r;
    }
}
