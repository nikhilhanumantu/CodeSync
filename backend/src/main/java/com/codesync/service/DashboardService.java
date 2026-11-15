package com.codesync.service;

import com.codesync.dto.AuthDto;
import com.codesync.dto.ProjectDto;
import com.codesync.dto.RoomDto;
import com.codesync.model.ActivityLog;
import com.codesync.model.CodingRoom;
import com.codesync.model.Project;
import com.codesync.model.User;
import com.codesync.repository.ActivityLogRepository;
import com.codesync.repository.CodingRoomRepository;
import com.codesync.repository.ExecutionJobRepository;
import com.codesync.repository.ProjectRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class DashboardService {

    private final ProjectRepository projectRepository;
    private final CodingRoomRepository roomRepository;
    private final ExecutionJobRepository jobRepository;
    private final ActivityLogRepository activityLogRepository;
    private final ProjectService projectService;
    private final RoomService roomService;
    private final NotificationService notificationService;

    public DashboardService(ProjectRepository projectRepository, CodingRoomRepository roomRepository,
                            ExecutionJobRepository jobRepository, ActivityLogRepository activityLogRepository,
                            ProjectService projectService, RoomService roomService,
                            NotificationService notificationService) {
        this.projectRepository = projectRepository;
        this.roomRepository = roomRepository;
        this.jobRepository = jobRepository;
        this.activityLogRepository = activityLogRepository;
        this.projectService = projectService;
        this.roomService = roomService;
        this.notificationService = notificationService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getDashboardData(User user) {
        Map<String, Object> data = new LinkedHashMap<>();

        List<Project> accessibleProjects = projectService.getAccessibleProjects(user);
        List<CodingRoom> accessibleRooms = roomService.getAccessibleRooms(user);

        // Calculate unique collaborators count across accessible projects
        Set<Long> collaboratorIds = new HashSet<>();
        List<ProjectDto.ProjectResponse> projectResponses = new ArrayList<>();
        for (Project p : accessibleProjects) {
            ProjectDto.ProjectResponse resp = projectService.toResponse(p);
            projectResponses.add(resp);
            if (resp.getActiveCollaborators() != null) {
                for (AuthDto.UserSummary u : resp.getActiveCollaborators()) {
                    collaboratorIds.add(u.getId());
                }
            }
        }

        List<RoomDto.RoomResponse> roomResponses = new ArrayList<>();
        for (CodingRoom r : accessibleRooms) {
            roomResponses.add(roomService.toResponse(r));
        }

        long runningJobsCount = jobRepository.countByStatus("RUNNING");
        long unreadNotifications = notificationService.getUnreadCount(user);
        List<ActivityLog> recentActivities = activityLogRepository.findTop20ByOrderByCreatedAtDesc();

        List<Map<String, Object>> formattedActivities = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        for (ActivityLog a : recentActivities) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", a.getId());
            map.put("action", a.getAction());
            map.put("details", a.getDetails());
            map.put("createdAt", a.getCreatedAt());

            // Friendly timeAgo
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

        data.put("totalProjects", accessibleProjects.size());
        data.put("activeRooms", accessibleRooms.size());
        data.put("totalCollaborators", Math.max(1, collaboratorIds.size()));
        data.put("runningJobs", runningJobsCount);
        data.put("unreadNotifications", unreadNotifications);

        data.put("stats", Map.of(
                "totalProjects", accessibleProjects.size(),
                "activeRooms", accessibleRooms.size(),
                "totalCollaborators", Math.max(1, collaboratorIds.size()),
                "runningJobs", runningJobsCount,
                "unreadNotifications", unreadNotifications
        ));

        data.put("recentProjects", projectResponses);
        data.put("activeRooms", roomResponses);
        data.put("activeCodingRooms", roomResponses);
        data.put("recentActivities", formattedActivities);

        return data;
    }
}
