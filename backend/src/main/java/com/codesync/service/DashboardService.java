package com.codesync.service;

import com.codesync.dto.AuthDto;
import com.codesync.dto.ProjectDto;
import com.codesync.dto.RoomDto;
import com.codesync.language.LanguageDefinition;
import com.codesync.language.LanguageRegistry;
import com.codesync.model.*;
import com.codesync.repository.UserRepository;
import com.codesync.util.MongoDocUtils;
import com.codesync.websocket.DirectChatWebSocketHandler;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

@Service
public class DashboardService {

    private final ProjectService projectService;
    private final RoomService roomService;
    private final NotificationService notificationService;
    private final LanguageRegistry languageRegistry;
    private final DirectChatWebSocketHandler directChatWebSocketHandler;
    private final MongoTemplate mongoTemplate;
    private final UserRepository userRepository;

    private final ExecutorService dashboardExecutor = Executors.newFixedThreadPool(6, new ThreadFactory() {
        private int count = 1;

        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "codesync-dashboard-" + count++);
            t.setDaemon(true);
            return t;
        }
    });

    public DashboardService(ProjectService projectService,
                            RoomService roomService,
                            NotificationService notificationService,
                            LanguageRegistry languageRegistry,
                            DirectChatWebSocketHandler directChatWebSocketHandler,
                            MongoTemplate mongoTemplate,
                            UserRepository userRepository) {
        this.projectService = projectService;
        this.roomService = roomService;
        this.notificationService = notificationService;
        this.languageRegistry = languageRegistry;
        this.directChatWebSocketHandler = directChatWebSocketHandler;
        this.mongoTemplate = mongoTemplate;
        this.userRepository = userRepository;
    }

    private record FileStatsResult(long totalFiles, long totalStorageBytes, Map<Long, Set<String>> langsByProject) {}
    private record JobStatsResult(long running, long total, long completed, long failed) {}

    public Map<String, Object> getDashboardData(User user) {
        Map<String, Object> data = new LinkedHashMap<>();

        List<Project> accessibleProjects = projectService.getAccessibleProjects(user);
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime weekAgo = now.minusDays(7);

        List<Long> projectIds = new ArrayList<>();
        Map<Long, Project> projectById = new HashMap<>();
        long projectsThisWeek = 0;
        for (Project p : accessibleProjects) {
            if (p.getCreatedAt() != null && p.getCreatedAt().isAfter(weekAgo)) {
                projectsThisWeek++;
            }
            if (p.getId() != null) {
                projectIds.add(p.getId());
                projectById.put(p.getId(), p);
            }
        }

        // Fan out independent MongoDB read batches concurrently over the driver connection pool
        CompletableFuture<FileStatsResult> fileStatsFuture = CompletableFuture.supplyAsync(
                () -> loadFileStats(projectIds), dashboardExecutor);
        CompletableFuture<JobStatsResult> jobStatsFuture = CompletableFuture.supplyAsync(
                () -> loadJobStats(projectIds), dashboardExecutor);
        CompletableFuture<List<ProjectDto.ProjectResponse>> projectResponsesFuture = CompletableFuture.supplyAsync(
                () -> projectService.toResponseList(accessibleProjects), dashboardExecutor);
        CompletableFuture<List<RoomDto.RoomResponse>> roomResponsesFuture = CompletableFuture.supplyAsync(
                () -> roomService.toResponseList(roomService.getAccessibleRoomsForProjects(accessibleProjects, user), user),
                dashboardExecutor);
        CompletableFuture<Long> unreadCountFuture = CompletableFuture.supplyAsync(
                () -> notificationService.getUnreadCount(user), dashboardExecutor);
        CompletableFuture<List<Document>> rawActivitiesFuture = CompletableFuture.supplyAsync(
                () -> loadRecentActivityDocs(user, projectIds), dashboardExecutor);

        CompletableFuture.allOf(
                fileStatsFuture, jobStatsFuture, projectResponsesFuture,
                roomResponsesFuture, unreadCountFuture, rawActivitiesFuture
        ).join();

        FileStatsResult fileStats = fileStatsFuture.join();
        JobStatsResult jobStats = jobStatsFuture.join();
        List<ProjectDto.ProjectResponse> batchResponses = projectResponsesFuture.join();
        List<RoomDto.RoomResponse> roomResponses = roomResponsesFuture.join();
        long unreadNotifications = unreadCountFuture.join();
        List<Document> rawActivities = rawActivitiesFuture.join();

        Set<Long> collaboratorIds = new HashSet<>();
        Map<Long, User> knownUsersById = new HashMap<>();
        if (user.getId() != null) {
            collaboratorIds.add(user.getId());
            knownUsersById.put(user.getId(), user);
        }

        List<ProjectDto.ProjectResponse> projectResponses = new ArrayList<>(batchResponses.size());
        for (ProjectDto.ProjectResponse resp : batchResponses) {
            if (resp.getActiveCollaborators() != null) {
                for (AuthDto.UserSummary u : resp.getActiveCollaborators()) {
                    if (u.getId() != null) {
                        collaboratorIds.add(u.getId());
                    }
                }
            }
            Set<String> detectedLangLabels = resp.getId() != null
                    ? fileStats.langsByProject().getOrDefault(resp.getId(), Collections.emptySet())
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

        int roomsOnlineUsers = 0;
        for (RoomDto.RoomResponse roomDto : roomResponses) {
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

        Set<Long> missingActivityUserIds = new LinkedHashSet<>();
        for (Document a : rawActivities) {
            Long uid = MongoDocUtils.extractRefId(a.get("user"));
            if (uid != null && !knownUsersById.containsKey(uid)) {
                missingActivityUserIds.add(uid);
            }
        }
        if (!missingActivityUserIds.isEmpty()) {
            for (User u : userRepository.findAllById(missingActivityUserIds)) {
                if (u.getId() != null) {
                    knownUsersById.put(u.getId(), u);
                }
            }
        }

        List<Map<String, Object>> formattedActivities = formatActivities(rawActivities, knownUsersById, projectById, now);
        String storageFormatted = formatBytes(fileStats.totalStorageBytes());

        data.put("totalProjects", accessibleProjects.size());
        data.put("projectsThisWeek", projectsThisWeek);
        data.put("totalFiles", fileStats.totalFiles());
        data.put("totalStorageBytes", fileStats.totalStorageBytes());
        data.put("storageFormatted", storageFormatted);
        data.put("activeRoomsCount", roomResponses.size());
        data.put("roomsOnlineUsers", roomsOnlineUsers);
        data.put("totalCollaborators", totalCollaborators);
        data.put("onlineCollaborators", onlineCollaborators);
        data.put("runningJobs", jobStats.running());
        data.put("totalJobs", jobStats.total());
        data.put("completedJobs", jobStats.completed());
        data.put("failedJobs", jobStats.failed());
        data.put("unreadNotifications", unreadNotifications);

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalProjects", accessibleProjects.size());
        stats.put("projectsThisWeek", projectsThisWeek);
        stats.put("totalFiles", fileStats.totalFiles());
        stats.put("totalStorageBytes", fileStats.totalStorageBytes());
        stats.put("storageFormatted", storageFormatted);
        stats.put("activeRooms", roomResponses.size());
        stats.put("roomsOnlineUsers", roomsOnlineUsers);
        stats.put("totalCollaborators", totalCollaborators);
        stats.put("onlineCollaborators", onlineCollaborators);
        stats.put("runningJobs", jobStats.running());
        stats.put("totalJobs", jobStats.total());
        stats.put("completedJobs", jobStats.completed());
        stats.put("failedJobs", jobStats.failed());
        stats.put("unreadNotifications", unreadNotifications);
        data.put("stats", stats);

        data.put("recentProjects", projectResponses);
        data.put("activeRooms", roomResponses);
        data.put("activeCodingRooms", roomResponses);
        data.put("recentActivities", formattedActivities);

        return data;
    }

    private FileStatsResult loadFileStats(List<Long> projectIds) {
        if (projectIds.isEmpty()) {
            return new FileStatsResult(0, 0, Collections.emptyMap());
        }
        // Compute byte_size inside MongoDB so full source "content" never crosses the network
        AggregationOperation projectOp = context -> new Document("$project", new Document()
                .append("project", 1)
                .append("path", 1)
                .append("byte_size", new Document("$cond", Arrays.asList(
                        new Document("$gt", Arrays.asList("$size_bytes", 0)),
                        "$size_bytes",
                        new Document("$strLenBytes", new Document("$ifNull", Arrays.asList("$content", "")))
                ))));

        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(new Criteria().andOperator(
                        Criteria.where("project").in(projectIds),
                        Criteria.where("is_directory").ne(true)
                )),
                projectOp
        );

        long totalFilesCount = 0;
        long totalStorageBytes = 0;
        Map<Long, Set<String>> langsByProject = new HashMap<>();

        List<Document> docs = mongoTemplate.aggregate(agg, "project_files", Document.class).getMappedResults();
        for (Document doc : docs) {
            totalFilesCount++;
            Long bytes = MongoDocUtils.toLong(doc.get("byte_size"));
            if (bytes != null && bytes > 0) {
                totalStorageBytes += bytes;
            }
            Long pid = MongoDocUtils.extractRefId(doc.get("project"));
            String path = doc.getString("path");
            if (pid != null && path != null) {
                languageRegistry.findByExtension(path)
                        .map(LanguageDefinition::getRuntimeBadge)
                        .ifPresent(badge -> langsByProject.computeIfAbsent(pid, k -> new LinkedHashSet<>()).add(badge));
            }
        }
        return new FileStatsResult(totalFilesCount, totalStorageBytes, langsByProject);
    }

    private JobStatsResult loadJobStats(List<Long> projectIds) {
        if (projectIds.isEmpty()) {
            return new JobStatsResult(0, 0, 0, 0);
        }
        Query jobQuery = new Query(Criteria.where("project").in(projectIds));
        jobQuery.fields().include("_id", "project", "status");
        List<Document> rawJobs = mongoTemplate.find(jobQuery, Document.class, "execution_jobs");
        Set<Long> seenJobIds = new HashSet<>();
        long running = 0, total = 0, completed = 0, failed = 0;
        for (Document doc : rawJobs) {
            Object idObj = doc.get("_id");
            if (idObj instanceof Number n && !seenJobIds.add(n.longValue())) {
                continue;
            }
            total++;
            String rawStatus = doc.getString("status");
            String st = rawStatus != null ? rawStatus.toUpperCase(Locale.ROOT) : "";
            if ("RUNNING".equals(st) || "QUEUED".equals(st)) {
                running++;
            } else if ("COMPLETED".equals(st)) {
                completed++;
            } else if ("FAILED".equals(st) || "TIMED_OUT".equals(st)) {
                failed++;
            }
        }
        return new JobStatsResult(running, total, completed, failed);
    }

    private List<Document> loadRecentActivityDocs(User user, List<Long> projectIds) {
        Criteria actCriteria = projectIds.isEmpty()
                ? Criteria.where("user").is(user.getId())
                : new Criteria().orOperator(
                        Criteria.where("project").in(projectIds),
                        Criteria.where("user").is(user.getId()));
        Query actQuery = new Query(actCriteria)
                .with(Sort.by(Sort.Direction.DESC, "created_at"))
                .limit(20);
        return mongoTemplate.find(actQuery, Document.class, "activity_logs");
    }

    private List<Map<String, Object>> formatActivities(List<Document> rawActivities,
                                                       Map<Long, User> activityUsers,
                                                       Map<Long, Project> projectById,
                                                       LocalDateTime now) {
        List<Map<String, Object>> formattedActivities = new ArrayList<>(rawActivities.size());
        for (Document a : rawActivities) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", MongoDocUtils.toLong(a.get("_id")));
            map.put("action", a.getString("action"));
            map.put("details", a.getString("details"));

            LocalDateTime createdAt = MongoDocUtils.toLocalDateTime(a.get("created_at"));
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

            Long uid = MongoDocUtils.extractRefId(a.get("user"));
            User actUser = uid != null ? activityUsers.get(uid) : null;
            if (actUser != null) {
                map.put("userId", actUser.getId());
                map.put("username", actUser.getUsername());
                map.put("fullName", actUser.getFullName());
                map.put("avatarUrl", actUser.getAvatarUrl());
            }
            Long pid = MongoDocUtils.extractRefId(a.get("project"));
            Project actProj = pid != null ? projectById.get(pid) : null;
            if (actProj != null) {
                map.put("projectId", actProj.getId());
                map.put("projectName", actProj.getName());
            }
            formattedActivities.add(map);
        }
        return formattedActivities;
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
