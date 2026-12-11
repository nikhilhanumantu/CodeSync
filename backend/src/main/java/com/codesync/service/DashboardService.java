package com.codesync.service;

import com.codesync.dto.AuthDto;
import com.codesync.dto.ProjectDto;
import com.codesync.dto.RoomDto;
import com.codesync.language.LanguageDefinition;
import com.codesync.language.LanguageRegistry;
import com.codesync.model.*;
import com.codesync.repository.*;
import com.codesync.websocket.DirectChatWebSocketHandler;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class DashboardService {

    private final ExecutionJobRepository jobRepository;
    private final ActivityLogRepository activityLogRepository;
    private final ProjectFileRepository projectFileRepository;
    private final ProjectService projectService;
    private final RoomService roomService;
    private final NotificationService notificationService;
    private final LanguageRegistry languageRegistry;
    private final DirectChatWebSocketHandler directChatWebSocketHandler;

    public DashboardService(ExecutionJobRepository jobRepository,
                            ActivityLogRepository activityLogRepository,
                            ProjectFileRepository projectFileRepository,
                            ProjectService projectService,
                            RoomService roomService,
                            NotificationService notificationService,
                            LanguageRegistry languageRegistry,
                            DirectChatWebSocketHandler directChatWebSocketHandler) {
        this.jobRepository = jobRepository;
        this.activityLogRepository = activityLogRepository;
        this.projectFileRepository = projectFileRepository;
        this.projectService = projectService;
        this.roomService = roomService;
        this.notificationService = notificationService;
        this.languageRegistry = languageRegistry;
        this.directChatWebSocketHandler = directChatWebSocketHandler;
    }

    public Map<String, Object> getDashboardData(User user) {
        Map<String, Object> data = new LinkedHashMap<>();

        List<Project> accessibleProjects = projectService.getAccessibleProjects(user);
        List<CodingRoom> accessibleRooms = roomService.getAccessibleRooms(user);
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime weekAgo = now.minusDays(7);

        long projectsThisWeek = 0;
        long totalFilesCount = 0;
        long totalStorageBytes = 0;
        Set<Long> collaboratorIds = new HashSet<>();
        if (user.getId() != null) {
            collaboratorIds.add(user.getId());
        }

        List<ProjectDto.ProjectResponse> projectResponses = new ArrayList<>();
        Set<Long> seenJobIds = new HashSet<>();
        long runningJobsCount = 0;
        long totalJobsCount = 0;
        long completedJobsCount = 0;
        long failedJobsCount = 0;

        for (Project p : accessibleProjects) {
            if (p.getCreatedAt() != null && p.getCreatedAt().isAfter(weekAgo)) {
                projectsThisWeek++;
            }
            ProjectDto.ProjectResponse resp = projectService.toResponse(p);
            if (resp.getActiveCollaborators() != null) {
                for (AuthDto.UserSummary u : resp.getActiveCollaborators()) {
                    if (u.getId() != null) {
                        collaboratorIds.add(u.getId());
                    }
                }
            }

            List<ProjectFile> files = projectFileRepository.findByProject(p);
            Set<String> detectedLangLabels = new LinkedHashSet<>();
            for (ProjectFile pf : files) {
                if (Boolean.TRUE.equals(pf.getIsDirectory())) {
                    continue;
                }
                totalFilesCount++;
                if (pf.getSizeBytes() != null && pf.getSizeBytes() > 0) {
                    totalStorageBytes += pf.getSizeBytes();
                } else if (pf.getContent() != null) {
                    totalStorageBytes += pf.getContent().getBytes(StandardCharsets.UTF_8).length;
                }
                languageRegistry.findByExtension(pf.getPath())
                        .map(LanguageDefinition::getRuntimeBadge)
                        .ifPresent(detectedLangLabels::add);
            }
            if (detectedLangLabels.isEmpty()) {
                resp.setPrimaryLanguage("Workspace");
            } else if (detectedLangLabels.size() == 1) {
                resp.setPrimaryLanguage(detectedLangLabels.iterator().next());
            } else {
                resp.setPrimaryLanguage("Multi-Language (" + detectedLangLabels.size() + ")");
            }

            for (ExecutionJob job : jobRepository.findByProjectOrderByCreatedAtDesc(p)) {
                if (job.getId() != null && !seenJobIds.add(job.getId())) {
                    continue;
                }
                totalJobsCount++;
                String st = job.getStatus() != null ? job.getStatus().toUpperCase(Locale.ROOT) : "";
                if ("RUNNING".equals(st) || "QUEUED".equals(st)) {
                    runningJobsCount++;
                } else if ("COMPLETED".equals(st)) {
                    completedJobsCount++;
                } else if ("FAILED".equals(st) || "TIMED_OUT".equals(st)) {
                    failedJobsCount++;
                }
            }

            projectResponses.add(resp);
        }

        List<RoomDto.RoomResponse> roomResponses = new ArrayList<>();
        int roomsOnlineUsers = 0;
        for (CodingRoom r : accessibleRooms) {
            RoomDto.RoomResponse roomDto = roomService.toResponse(r, user);
            roomResponses.add(roomDto);
            if (roomDto.getOnlineMembersCount() != null) {
                roomsOnlineUsers += roomDto.getOnlineMembersCount();
            }
        }

        long onlineCollaborators = 0;
        for (Long cid : collaboratorIds) {
            if ((user.getId() != null && cid.equals(user.getId()))
                    || directChatWebSocketHandler.isUserOnline(cid)) {
                onlineCollaborators++;
            }
        }
        int totalCollaborators = Math.max(1, collaboratorIds.size());
        onlineCollaborators = Math.min(Math.max(1, onlineCollaborators), totalCollaborators);

        long unreadNotifications = notificationService.getUnreadCount(user);
        List<ActivityLog> recentActivities = accessibleProjects.isEmpty()
                ? activityLogRepository.findByUserOrderByCreatedAtDesc(user, org.springframework.data.domain.PageRequest.of(0, 20))
                : activityLogRepository.findByProjectInOrUserOrderByCreatedAtDesc(
                        accessibleProjects, user, org.springframework.data.domain.PageRequest.of(0, 20));

        List<Map<String, Object>> formattedActivities = new ArrayList<>();
        for (ActivityLog a : recentActivities) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", a.getId());
            map.put("action", a.getAction());
            map.put("details", a.getDetails());
            map.put("createdAt", a.getCreatedAt());

            if (a.getCreatedAt() != null) {
                Duration d = Duration.between(a.getCreatedAt(), now);
                long minutes = d.toMinutes();
                if (minutes < 1) {
                    map.put("timeAgo", "Just now");
                } else if (minutes < 60) {
                    map.put("timeAgo", minutes + "m ago");
                } else if (d.toHours() < 24) {
                    map.put("timeAgo", d.toHours() + "h ago");
                } else {
                    map.put("timeAgo", d.toDays() + "d ago");
                }
            } else {
                map.put("timeAgo", "Recently");
            }

            if (a.getUser() != null) {
                map.put("userId", a.getUser().getId());
                map.put("username", a.getUser().getUsername());
                map.put("fullName", a.getUser().getFullName());
                map.put("avatarUrl", a.getUser().getAvatarUrl());
            }
            if (a.getProject() != null) {
                map.put("projectId", a.getProject().getId());
                map.put("projectName", a.getProject().getName());
            }
            formattedActivities.add(map);
        }

        String storageFormatted = formatBytes(totalStorageBytes);

        data.put("totalProjects", accessibleProjects.size());
        data.put("projectsThisWeek", projectsThisWeek);
        data.put("totalFiles", totalFilesCount);
        data.put("totalStorageBytes", totalStorageBytes);
        data.put("storageFormatted", storageFormatted);
        data.put("activeRoomsCount", accessibleRooms.size());
        data.put("roomsOnlineUsers", roomsOnlineUsers);
        data.put("totalCollaborators", totalCollaborators);
        data.put("onlineCollaborators", onlineCollaborators);
        data.put("runningJobs", runningJobsCount);
        data.put("totalJobs", totalJobsCount);
        data.put("completedJobs", completedJobsCount);
        data.put("failedJobs", failedJobsCount);
        data.put("unreadNotifications", unreadNotifications);

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalProjects", accessibleProjects.size());
        stats.put("projectsThisWeek", projectsThisWeek);
        stats.put("totalFiles", totalFilesCount);
        stats.put("totalStorageBytes", totalStorageBytes);
        stats.put("storageFormatted", storageFormatted);
        stats.put("activeRooms", accessibleRooms.size());
        stats.put("roomsOnlineUsers", roomsOnlineUsers);
        stats.put("totalCollaborators", totalCollaborators);
        stats.put("onlineCollaborators", onlineCollaborators);
        stats.put("runningJobs", runningJobsCount);
        stats.put("totalJobs", totalJobsCount);
        stats.put("completedJobs", completedJobsCount);
        stats.put("failedJobs", failedJobsCount);
        stats.put("unreadNotifications", unreadNotifications);
        data.put("stats", stats);

        data.put("recentProjects", projectResponses);
        data.put("activeRooms", roomResponses);
        data.put("activeCodingRooms", roomResponses);
        data.put("recentActivities", formattedActivities);

        return data;
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024 * 1024) {
            return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        }
        return String.format(Locale.ROOT, "%.2f MB", bytes / (1024.0 * 1024.0));
    }
}
