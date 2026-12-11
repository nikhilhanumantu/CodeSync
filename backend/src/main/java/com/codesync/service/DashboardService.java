package com.codesync.service;

import com.codesync.dto.AuthDto;
import com.codesync.dto.ProjectDto;
import com.codesync.dto.RoomDto;
import com.codesync.language.LanguageDefinition;
import com.codesync.language.LanguageRegistry;
import com.codesync.model.*;
import com.codesync.repository.*;
import com.codesync.websocket.DirectChatWebSocketHandler;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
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
    private final MongoTemplate mongoTemplate;
    private final UserRepository userRepository;

    public DashboardService(ExecutionJobRepository jobRepository,
                            ActivityLogRepository activityLogRepository,
                            ProjectFileRepository projectFileRepository,
                            ProjectService projectService,
                            RoomService roomService,
                            NotificationService notificationService,
                            LanguageRegistry languageRegistry,
                            DirectChatWebSocketHandler directChatWebSocketHandler,
                            MongoTemplate mongoTemplate,
                            UserRepository userRepository) {
        this.jobRepository = jobRepository;
        this.activityLogRepository = activityLogRepository;
        this.projectFileRepository = projectFileRepository;
        this.projectService = projectService;
        this.roomService = roomService;
        this.notificationService = notificationService;
        this.languageRegistry = languageRegistry;
        this.directChatWebSocketHandler = directChatWebSocketHandler;
        this.mongoTemplate = mongoTemplate;
        this.userRepository = userRepository;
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

        List<Long> projectIds = new ArrayList<>();
        for (Project p : accessibleProjects) {
            if (p.getId() != null) {
                projectIds.add(p.getId());
            }
        }

        Map<Long, Set<String>> langsByProject = new HashMap<>();
        if (!projectIds.isEmpty()) {
            // Bulk-read scalar fields via MongoTemplate so @DocumentReference links do not trigger N+1 round trips.
            Query fileQuery = new Query(Criteria.where("project").in(projectIds));
            fileQuery.fields().include("project", "path", "is_directory", "size_bytes", "content");
            List<org.bson.Document> rawFiles = mongoTemplate.find(fileQuery, org.bson.Document.class, "project_files");
            for (org.bson.Document doc : rawFiles) {
                if (Boolean.TRUE.equals(doc.getBoolean("is_directory"))) {
                    continue;
                }
                totalFilesCount++;
                Object sb = doc.get("size_bytes");
                long bytes = (sb instanceof Number n && n.longValue() > 0) ? n.longValue() : 0L;
                if (bytes == 0L) {
                    String content = doc.getString("content");
                    if (content != null) {
                        bytes = content.getBytes(StandardCharsets.UTF_8).length;
                    }
                }
                totalStorageBytes += bytes;

                Long pid = extractRefId(doc.get("project"));
                String path = doc.getString("path");
                if (pid != null && path != null) {
                    languageRegistry.findByExtension(path)
                            .map(LanguageDefinition::getRuntimeBadge)
                            .ifPresent(badge -> langsByProject.computeIfAbsent(pid, k -> new LinkedHashSet<>()).add(badge));
                }
            }

            Query jobQuery = new Query(Criteria.where("project").in(projectIds));
            jobQuery.fields().include("_id", "project", "status");
            List<org.bson.Document> rawJobs = mongoTemplate.find(jobQuery, org.bson.Document.class, "execution_jobs");
            for (org.bson.Document doc : rawJobs) {
                Object idObj = doc.get("_id");
                if (idObj instanceof Number n && !seenJobIds.add(n.longValue())) {
                    continue;
                }
                totalJobsCount++;
                String rawStatus = doc.getString("status");
                String st = rawStatus != null ? rawStatus.toUpperCase(Locale.ROOT) : "";
                if ("RUNNING".equals(st) || "QUEUED".equals(st)) {
                    runningJobsCount++;
                } else if ("COMPLETED".equals(st)) {
                    completedJobsCount++;
                } else if ("FAILED".equals(st) || "TIMED_OUT".equals(st)) {
                    failedJobsCount++;
                }
            }
        }

        List<ProjectDto.ProjectResponse> batchResponses = projectService.toResponseList(accessibleProjects);
        Map<Long, Project> projectById = new HashMap<>();
        for (Project p : accessibleProjects) {
            if (p.getCreatedAt() != null && p.getCreatedAt().isAfter(weekAgo)) {
                projectsThisWeek++;
            }
            if (p.getId() != null) {
                projectById.put(p.getId(), p);
            }
        }
        for (ProjectDto.ProjectResponse resp : batchResponses) {
            if (resp.getActiveCollaborators() != null) {
                for (AuthDto.UserSummary u : resp.getActiveCollaborators()) {
                    if (u.getId() != null) {
                        collaboratorIds.add(u.getId());
                    }
                }
            }
            Set<String> detectedLangLabels = resp.getId() != null
                    ? langsByProject.getOrDefault(resp.getId(), Collections.emptySet())
                    : Collections.emptySet();
            if (detectedLangLabels.isEmpty()) {
                resp.setPrimaryLanguage("Workspace");
            } else if (detectedLangLabels.size() == 1) {
                resp.setPrimaryLanguage(detectedLangLabels.iterator().next());
            } else {
                resp.setPrimaryLanguage("Multi-Language (" + detectedLangLabels.size() + ")");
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
        Criteria actCriteria = projectIds.isEmpty()
                ? Criteria.where("user").is(user.getId())
                : new Criteria().orOperator(
                        Criteria.where("project").in(projectIds),
                        Criteria.where("user").is(user.getId()));
        Query actQuery = new Query(actCriteria)
                .with(Sort.by(Sort.Direction.DESC, "created_at"))
                .limit(20);
        List<org.bson.Document> rawActivities = mongoTemplate.find(actQuery, org.bson.Document.class, "activity_logs");

        Set<Long> activityUserIds = new LinkedHashSet<>();
        for (org.bson.Document a : rawActivities) {
            Long uid = extractRefId(a.get("user"));
            if (uid != null) {
                activityUserIds.add(uid);
            }
        }
        Map<Long, User> activityUsers = new HashMap<>();
        if (!activityUserIds.isEmpty()) {
            for (User u : userRepository.findAllById(activityUserIds)) {
                if (u.getId() != null) {
                    activityUsers.put(u.getId(), u);
                }
            }
        }

        List<Map<String, Object>> formattedActivities = new ArrayList<>();
        for (org.bson.Document a : rawActivities) {
            Map<String, Object> map = new LinkedHashMap<>();
            Object idObj = a.get("_id");
            map.put("id", idObj instanceof Number n ? n.longValue() : null);
            map.put("action", a.getString("action"));
            map.put("details", a.getString("details"));

            LocalDateTime createdAt = null;
            Object rawDate = a.get("created_at");
            if (rawDate instanceof java.util.Date d) {
                createdAt = d.toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime();
            } else if (rawDate instanceof LocalDateTime ldt) {
                createdAt = ldt;
            }
            map.put("createdAt", createdAt);

            if (createdAt != null) {
                Duration d = Duration.between(createdAt, now);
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

            Long uid = extractRefId(a.get("user"));
            User actUser = uid != null ? activityUsers.get(uid) : null;
            if (actUser != null) {
                map.put("userId", actUser.getId());
                map.put("username", actUser.getUsername());
                map.put("fullName", actUser.getFullName());
                map.put("avatarUrl", actUser.getAvatarUrl());
            }
            Long pid = extractRefId(a.get("project"));
            Project actProj = pid != null ? projectById.get(pid) : null;
            if (actProj != null) {
                map.put("projectId", actProj.getId());
                map.put("projectName", actProj.getName());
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

    private Long extractRefId(Object ref) {
        if (ref instanceof Number n) {
            return n.longValue();
        }
        if (ref instanceof org.bson.Document d) {
            Object id = d.get("$id");
            if (id instanceof Number n) {
                return n.longValue();
            }
        }
        return null;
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
