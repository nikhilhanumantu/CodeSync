package com.codesync.service;

import com.codesync.dto.AuthDto;
import com.codesync.dto.VersionDto;
import com.codesync.model.FileVersion;
import com.codesync.model.ProjectFile;
import com.codesync.model.User;
import com.codesync.repository.FileVersionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class VersionService {

    private final FileVersionRepository versionRepository;
    private final FileService fileService;

    public VersionService(FileVersionRepository versionRepository, FileService fileService) {
        this.versionRepository = versionRepository;
        this.fileService = fileService;
    }

    @Transactional
    public FileVersion createSnapshot(VersionDto.CreateSnapshotRequest request, User author) {
        ProjectFile file = fileService.getFileById(request.getFileId());
        String currentContent = request.getContent() != null ? request.getContent() : file.getContent();

        int nextVersion = versionRepository.findFirstByFileOrderByVersionNumberDesc(file)
                .map(v -> v.getVersionNumber() + 1)
                .orElse(1);

        // Calculate lines added/deleted compared to previous version
        int added = 0;
        int deleted = 0;
        Optional<FileVersion> prevOpt = versionRepository.findFirstByFileOrderByVersionNumberDesc(file);
        if (prevOpt.isPresent()) {
            String prevContent = prevOpt.get().getContentSnapshot();
            int prevLines = prevContent.split("\n").length;
            int curLines = currentContent.split("\n").length;
            if (curLines >= prevLines) {
                added = curLines - prevLines;
            } else {
                deleted = prevLines - curLines;
            }
        } else {
            added = currentContent.split("\n").length;
        }

        FileVersion version = new FileVersion(
                file, nextVersion, request.getCommitMessage(), currentContent, author, added, deleted
        );

        // Also update file content in DB
        file.setContent(currentContent);
        return versionRepository.save(version);
    }

    @Transactional(readOnly = true)
    public List<VersionDto.VersionResponse> getVersionsForFile(Long fileId) {
        ProjectFile file = fileService.getFileById(fileId);
        List<FileVersion> list = versionRepository.findByFileOrderByVersionNumberDesc(file);

        List<VersionDto.VersionResponse> responses = new ArrayList<>();
        for (FileVersion v : list) {
            responses.add(toResponse(v));
        }
        return responses;
    }

    public VersionDto.VersionResponse toResponse(FileVersion v) {
        VersionDto.VersionResponse r = new VersionDto.VersionResponse();
        r.setId(v.getId());
        r.setFileId(v.getFile() != null ? v.getFile().getId() : null);
        r.setVersionNumber(v.getVersionNumber());
        r.setCommitMessage(v.getCommitMessage());
        r.setContentSnapshot(v.getContentSnapshot());
        r.setLinesAdded(v.getLinesAdded());
        r.setLinesDeleted(v.getLinesDeleted());
        r.setCreatedAt(v.getCreatedAt());

        User a = v.getAuthor();
        if (a != null) {
            r.setAuthor(new AuthDto.UserSummary(a.getId(), a.getUsername(), a.getEmail(), a.getFullName(), a.getAvatarUrl(), a.getRole()));
        }
        return r;
    }

    @Transactional
    public ProjectFile restoreVersion(Long versionId, User user) {
        FileVersion version = versionRepository.findById(versionId)
                .orElseThrow(() -> new NoSuchElementException("Version not found with id: " + versionId));

        ProjectFile file = version.getFile();
        file.setContent(version.getContentSnapshot());

        // Create a new version recording the restore
        createSnapshot(new VersionDto.CreateSnapshotRequest() {{
            setFileId(file.getId());
            setCommitMessage("Restored to version " + version.getVersionNumber() + ": " + version.getCommitMessage());
            setContent(version.getContentSnapshot());
        }}, user);

        return file;
    }

    public VersionDto.VersionDiffResponse compareVersions(Long fileId, int oldVersionNum, int newVersionNum) {
        ProjectFile file = fileService.getFileById(fileId);
        FileVersion oldV = versionRepository.findByFileAndVersionNumber(file, oldVersionNum)
                .orElseThrow(() -> new NoSuchElementException("Version " + oldVersionNum + " not found"));
        FileVersion newV = versionRepository.findByFileAndVersionNumber(file, newVersionNum)
                .orElseThrow(() -> new NoSuchElementException("Version " + newVersionNum + " not found"));

        String[] oldLines = oldV.getContentSnapshot().split("\\r?\\n", -1);
        String[] newLines = newV.getContentSnapshot().split("\\r?\\n", -1);

        int m = oldLines.length;
        int n = newLines.length;
        int[][] dp = new int[m + 1][n + 1];

        for (int i = 0; i < m; i++) {
            for (int j = 0; j < n; j++) {
                if (oldLines[i].equals(newLines[j])) {
                    dp[i + 1][j + 1] = dp[i][j] + 1;
                } else {
                    dp[i + 1][j + 1] = Math.max(dp[i + 1][j], dp[i][j + 1]);
                }
            }
        }

        List<VersionDto.DiffLine> reversed = new ArrayList<>();
        int i = m, j = n;
        int added = 0;
        int deleted = 0;

        while (i > 0 || j > 0) {
            if (i > 0 && j > 0 && oldLines[i - 1].equals(newLines[j - 1])) {
                reversed.add(new VersionDto.DiffLine("UNCHANGED", i, j, oldLines[i - 1]));
                i--;
                j--;
            } else if (j > 0 && (i == 0 || dp[i][j - 1] >= dp[i - 1][j])) {
                reversed.add(new VersionDto.DiffLine("ADDED", null, j, newLines[j - 1]));
                j--;
                added++;
            } else if (i > 0 && (j == 0 || dp[i][j - 1] < dp[i - 1][j])) {
                reversed.add(new VersionDto.DiffLine("DELETED", i, null, oldLines[i - 1]));
                i--;
                deleted++;
            }
        }

        Collections.reverse(reversed);
        return new VersionDto.VersionDiffResponse(oldVersionNum, newVersionNum, reversed, added, deleted);
    }
}
