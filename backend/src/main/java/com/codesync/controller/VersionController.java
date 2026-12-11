package com.codesync.controller;

import com.codesync.dto.ApiResponse;
import com.codesync.dto.FileDto;
import com.codesync.dto.VersionDto;
import com.codesync.model.FileVersion;
import com.codesync.model.ProjectFile;
import com.codesync.model.User;
import com.codesync.service.AuthService;
import com.codesync.service.VersionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/versions")
public class VersionController {

    private final VersionService versionService;
    private final AuthService authService;

    public VersionController(VersionService versionService, AuthService authService) {
        this.versionService = versionService;
        this.authService = authService;
    }

    @PostMapping("/snapshot")
    public ResponseEntity<ApiResponse<VersionDto.VersionResponse>> createSnapshot(
            @Valid @RequestBody VersionDto.CreateSnapshotRequest request) {
        User user = authService.getCurrentAuthenticatedUser();
        FileVersion version = versionService.createSnapshot(request, user);
        return ResponseEntity.ok(ApiResponse.success(versionService.toResponse(version), "Version snapshot created"));
    }

    @GetMapping("/file/{fileId}")
    public ResponseEntity<ApiResponse<List<VersionDto.VersionResponse>>> getVersions(
            @PathVariable Long fileId) {
        User user = authService.getCurrentAuthenticatedUser();
        List<VersionDto.VersionResponse> versions = versionService.getVersionsForFile(fileId, user);
        return ResponseEntity.ok(ApiResponse.success(versions));
    }

    @PostMapping("/{versionId}/restore")
    public ResponseEntity<ApiResponse<FileDto.FileResponse>> restoreVersion(
            @PathVariable Long versionId) {
        User user = authService.getCurrentAuthenticatedUser();
        ProjectFile file = versionService.restoreVersion(versionId, user);
        FileDto.FileResponse resp = new FileDto.FileResponse();
        resp.setId(file.getId());
        resp.setName(file.getName());
        resp.setPath(file.getPath());
        resp.setIsDirectory(file.getIsDirectory());
        resp.setContent(file.getContent());
        resp.setLanguage(file.getLanguage());
        resp.setSizeBytes(file.getSizeBytes());
        return ResponseEntity.ok(ApiResponse.success(resp, "File restored to version"));
    }

    @GetMapping("/file/{fileId}/compare")
    public ResponseEntity<ApiResponse<VersionDto.VersionDiffResponse>> compareVersions(
            @PathVariable Long fileId,
            @RequestParam int oldVersion,
            @RequestParam int newVersion) {
        User user = authService.getCurrentAuthenticatedUser();
        VersionDto.VersionDiffResponse diff = versionService.compareVersions(fileId, oldVersion, newVersion, user);
        return ResponseEntity.ok(ApiResponse.success(diff));
    }
}
