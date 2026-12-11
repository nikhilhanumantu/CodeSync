package com.codesync.service;

import com.codesync.dto.AuthDto;
import com.codesync.dto.RoomDto;
import com.codesync.model.*;
import com.codesync.repository.CodingRoomRepository;
import com.codesync.repository.ProjectMemberRepository;
import com.codesync.repository.RoomMemberRepository;
import com.codesync.repository.UserRepository;
import com.codesync.util.MongoDocUtils;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class RoomService {

    private final CodingRoomRepository roomRepository;
    private final RoomMemberRepository roomMemberRepository;
    private final ProjectService projectService;
    private final ProjectMemberRepository projectMemberRepository;
    private final ActivityLogService activityLogService;
    private final NotificationService notificationService;
    private final UserRepository userRepository;
    private final MongoTemplate mongoTemplate;

    private static final String[] CURSOR_COLORS = {
            "#7138F5", "#9747FF", "#22C55E", "#EF4444", "#F59E0B", "#06B6D4", "#EC4899", "#3B82F6"
    };
    private final SecureRandom random = new SecureRandom();

    public RoomService(CodingRoomRepository roomRepository, RoomMemberRepository roomMemberRepository,
                       ProjectService projectService, ProjectMemberRepository projectMemberRepository,
                       ActivityLogService activityLogService, NotificationService notificationService,
                       UserRepository userRepository, MongoTemplate mongoTemplate) {
        this.roomRepository = roomRepository;
        this.roomMemberRepository = roomMemberRepository;
        this.projectService = projectService;
        this.projectMemberRepository = projectMemberRepository;
        this.activityLogService = activityLogService;
        this.notificationService = notificationService;
        this.userRepository = userRepository;
        this.mongoTemplate = mongoTemplate;
    }

    public record WebSocketSessionAuth(User user, Role role) {}

    public WebSocketSessionAuth authorizeWebSocketSession(String username, String roomCode) {
        if (username == null || roomCode == null || roomCode.isBlank()) {
            throw new IllegalArgumentException("Missing username or room code");
        }
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new NoSuchElementException("User not found: " + username));

        Query rq = new Query(Criteria.where("room_code").is(roomCode));
        rq.fields().include("project", "is_active");
        org.bson.Document roomDoc = mongoTemplate.findOne(rq, org.bson.Document.class, "coding_rooms");
        if (roomDoc == null && "JAVA-4821".equalsIgnoreCase(roomCode)) {
            CodingRoom fallback = ensureDefaultStudioRoom();
            projectService.checkPermission(fallback.getProject(), user, Role.VIEWER);
            return new WebSocketSessionAuth(user, resolveProjectRole(fallback.getProject(), user));
        }
        if (roomDoc == null) {
            throw new NoSuchElementException("Coding room not found with code: " + roomCode);
        }
        Long projectId = MongoDocUtils.extractRefId(roomDoc.get("project"));
        if (projectId == null) {
            throw new IllegalStateException("Room is not linked to a project");
        }
        if (user.getRole() == Role.ADMIN) {
            return new WebSocketSessionAuth(user, Role.OWNER);
        }

        Query pq = new Query(Criteria.where("_id").is(projectId));
        pq.fields().include("owner");
        org.bson.Document projDoc = mongoTemplate.findOne(pq, org.bson.Document.class, "projects");
        if (projDoc == null) {
            throw new NoSuchElementException("Project not found: " + projectId);
        }
        Long ownerId = MongoDocUtils.extractRefId(projDoc.get("owner"));
        if (ownerId != null && ownerId.equals(user.getId())) {
            return new WebSocketSessionAuth(user, Role.OWNER);
        }

        Query mq = new Query(new Criteria().andOperator(
                Criteria.where("project").is(projectId),
                Criteria.where("user").is(user.getId())
        ));
        mq.fields().include("role");
        org.bson.Document memDoc = mongoTemplate.findOne(mq, org.bson.Document.class, "project_members");
        if (memDoc == null) {
            throw new SecurityException("User does not have access to this project");
        }
        Role role = Role.EDITOR;
        Object rawRole = memDoc.get("role");
        if (rawRole != null) {
            try {
                role = Role.valueOf(String.valueOf(rawRole));
            } catch (IllegalArgumentException ignored) {}
        }
        return new WebSocketSessionAuth(user, role);
    }

    public CodingRoom createRoom(RoomDto.CreateRoomRequest request, User host) {
        Project project = projectService.getProjectById(request.getProjectId());
        projectService.checkPermission(project, host, Role.EDITOR);

        String roomCode = generateRoomCode();
        String inviteToken = UUID.randomUUID().toString().replace("-", "");

        CodingRoom room = new CodingRoom(roomCode, request.getName(), request.getDescription(), project, host);
        room.setMaxMembers(request.getMaxMembers() != null ? request.getMaxMembers() : 10);
        room.setInviteToken(inviteToken);
        room.setActiveFile(request.getActiveFile() != null ? request.getActiveFile() : "src/main/java/com/codesync/student/Main.java");

        room = roomRepository.save(room);

        // Add host as active member
        RoomMember hostMember = new RoomMember(room, host, Role.OWNER, CURSOR_COLORS[0]);
        hostMember.setIsOnline(true);
        roomMemberRepository.save(hostMember);

        activityLogService.logActivity(project, host, "ROOM_CREATED",
                "Launched coding room " + room.getName() + " (" + roomCode + ") for " + project.getName());

        return room;
    }

    public CodingRoom ensureDefaultRoomForProject(Long projectId, User user) {
        Project project = projectService.getProjectById(projectId);
        projectService.checkPermission(project, user, Role.VIEWER);

        List<CodingRoom> existing = roomRepository.findByIsActiveTrueAndProjectInOrderByUpdatedAtDesc(List.of(project));
        if (!existing.isEmpty()) {
            return existing.get(0);
        }

        // Only EDITORS/OWNERS may auto-provision a workspace room when none exists yet
        projectService.checkPermission(project, user, Role.EDITOR);
        synchronized (("room-ensure-" + projectId).intern()) {
            List<CodingRoom> doubleCheck = roomRepository.findByIsActiveTrueAndProjectInOrderByUpdatedAtDesc(List.of(project));
            if (!doubleCheck.isEmpty()) {
                return doubleCheck.get(0);
            }
            RoomDto.CreateRoomRequest req = new RoomDto.CreateRoomRequest();
            req.setProjectId(projectId);
            req.setName((project.getName() != null && !project.getName().isBlank() ? project.getName() : "Workspace") + " Studio");
            req.setDescription("Live collaborative coding room for " + (project.getName() != null ? project.getName() : "project"));
            req.setMaxMembers(10);
            return createRoom(req, user);
        }
    }

    public CodingRoom getRoomByCode(String code) {
        return roomRepository.findByRoomCode(code)
                .orElseGet(() -> {
                    if ("JAVA-4821".equalsIgnoreCase(code)) {
                        return ensureDefaultStudioRoom();
                    }
                    throw new NoSuchElementException("Coding room not found with code: " + code);
                });
    }

    private CodingRoom ensureDefaultStudioRoom() {
        return roomRepository.findByRoomCode("JAVA-4821").orElseGet(() -> {
            try {
                Project p = projectService.getProjectById(1L);
                User host = p.getOwner();
                CodingRoom room = new CodingRoom("JAVA-4821", "StudentManagement Studio", "Default real-time IDE collaborative room", p, host);
                room.setMaxMembers(10);
                room.setInviteToken("studio-java-4821-token");
                room.setActiveFile("src/main/java/com/codesync/student/Main.java");
                room = roomRepository.save(room);
                RoomMember hostMember = new RoomMember(room, host, Role.OWNER, CURSOR_COLORS[0]);
                roomMemberRepository.save(hostMember);
                return room;
            } catch (Exception e) {
                throw new NoSuchElementException("Coding room not found with code: JAVA-4821");
            }
        });
    }

    public CodingRoom getRoomByInviteToken(String inviteToken) {
        return roomRepository.findByInviteToken(inviteToken)
                .orElseThrow(() -> new NoSuchElementException("Coding room not found for invite token: " + inviteToken));
    }

    public CodingRoom getRoomById(Long id) {
        return roomRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Coding room not found with id: " + id));
    }

    public List<CodingRoom> getAccessibleRooms(User user) {
        return getAccessibleRoomsForProjects(projectService.getAccessibleProjects(user), user);
    }

    public List<CodingRoom> getAccessibleRoomsForProjects(List<Project> accessibleProjects, User viewer) {
        if (accessibleProjects == null || accessibleProjects.isEmpty()) {
            return List.of();
        }
        Map<Long, Project> projectById = new HashMap<>();
        List<Long> projectIds = new ArrayList<>();
        Map<Long, User> knownUsers = new HashMap<>();
        if (viewer != null && viewer.getId() != null) {
            knownUsers.put(viewer.getId(), viewer);
        }
        for (Project p : accessibleProjects) {
            if (p.getId() != null) {
                projectById.put(p.getId(), p);
                projectIds.add(p.getId());
            }
            if (p.getOwner() != null && p.getOwner().getId() != null) {
                knownUsers.putIfAbsent(p.getOwner().getId(), p.getOwner());
            }
        }
        if (projectIds.isEmpty()) {
            return List.of();
        }

        Query q = new Query(new Criteria().andOperator(
                Criteria.where("project").in(projectIds),
                Criteria.where("is_active").is(true)
        )).with(Sort.by(Sort.Direction.DESC, "updated_at"));
        List<org.bson.Document> rawRooms = mongoTemplate.find(q, org.bson.Document.class, "coding_rooms");
        if (rawRooms.isEmpty()) {
            return List.of();
        }

        Set<Long> missingHostIds = new LinkedHashSet<>();
        for (org.bson.Document doc : rawRooms) {
            Long hostId = MongoDocUtils.extractRefId(doc.get("host_user"));
            if (hostId != null && !knownUsers.containsKey(hostId)) {
                missingHostIds.add(hostId);
            }
        }
        if (!missingHostIds.isEmpty()) {
            for (User u : userRepository.findAllById(missingHostIds)) {
                if (u.getId() != null) {
                    knownUsers.put(u.getId(), u);
                }
            }
        }

        List<CodingRoom> result = new ArrayList<>(rawRooms.size());
        for (org.bson.Document doc : rawRooms) {
            Long pid = MongoDocUtils.extractRefId(doc.get("project"));
            Project proj = pid != null ? projectById.get(pid) : null;
            if (proj == null) {
                continue;
            }
            CodingRoom r = new CodingRoom();
            r.setId(MongoDocUtils.toLong(doc.get("_id")));
            r.setRoomCode(doc.getString("room_code"));
            r.setName(doc.getString("name"));
            r.setDescription(doc.getString("description"));
            r.setProject(proj);
            Long hostId = MongoDocUtils.extractRefId(doc.get("host_user"));
            if (hostId != null) {
                r.setHostUser(knownUsers.get(hostId));
            }
            r.setIsActive(MongoDocUtils.toBoolean(doc.get("is_active"), true));
            r.setMaxMembers(MongoDocUtils.toInt(doc.get("max_members"), 10));
            r.setInviteToken(doc.getString("invite_token"));
            r.setActiveFile(doc.getString("active_file"));
            r.setCreatedAt(MongoDocUtils.toLocalDateTime(doc.get("created_at")));
            r.setUpdatedAt(MongoDocUtils.toLocalDateTime(doc.get("updated_at")));
            result.add(r);
        }
        return result;
    }

    public RoomMember joinRoom(String roomCode, User user) {
        CodingRoom room = getRoomByCode(roomCode);
        if (!Boolean.TRUE.equals(room.getIsActive())) {
            throw new IllegalStateException("Coding room is inactive");
        }

        // Allow room-code join directly for SHARED/PUBLIC projects; keep PRIVATE projects invite-token / collaborator only
        Project project = room.getProject();
        boolean isSharedOrPublic = "SHARED".equalsIgnoreCase(project.getVisibility())
                || "PUBLIC".equalsIgnoreCase(project.getVisibility());
        if (isSharedOrPublic && !project.getOwner().getId().equals(user.getId()) && user.getRole() != Role.ADMIN) {
            if (projectMemberRepository.findByProjectAndUser(project, user).isEmpty()) {
                projectMemberRepository.save(new ProjectMember(project, user, Role.EDITOR));
            }
        }
        projectService.checkPermission(project, user, Role.VIEWER);

        Role effectiveRole = resolveProjectRole(project, user);

        RoomMember member = roomMemberRepository.findByRoomAndUser(room, user)
                .map(m -> {
                    m.setIsOnline(true);
                    m.setLastSeenAt(LocalDateTime.now());
                    return roomMemberRepository.save(m);
                })
                .orElseGet(() -> {
                    long currentCount = roomMemberRepository.findByRoomAndIsOnlineTrue(room).size();
                    if (currentCount >= room.getMaxMembers()) {
                        throw new IllegalStateException("Room has reached max capacity (" + room.getMaxMembers() + ")");
                    }
                    String color = CURSOR_COLORS[random.nextInt(CURSOR_COLORS.length)];
                    RoomMember newMember = new RoomMember(room, user, effectiveRole, color);
                    newMember.setIsOnline(true);
                    return roomMemberRepository.save(newMember);
                });

        activityLogService.logActivity(project, user, "ROOM_JOINED",
                user.getUsername() + " joined live coding room " + room.getName());

        return member;
    }

    public CodingRoom joinByInviteToken(String inviteToken, User user) {
        CodingRoom room = getRoomByInviteToken(inviteToken);
        if (!Boolean.TRUE.equals(room.getIsActive())) {
            throw new IllegalStateException("Coding room is inactive");
        }

        Project project = room.getProject();
        if (!project.getOwner().getId().equals(user.getId()) && user.getRole() != Role.ADMIN) {
            if (projectMemberRepository.findByProjectAndUser(project, user).isEmpty()) {
                ProjectMember pm = new ProjectMember(project, user, Role.EDITOR);
                projectMemberRepository.save(pm);
            }
        }

        joinRoom(room.getRoomCode(), user);
        return room;
    }

    public boolean isRoomMember(CodingRoom room, User user) {
        return roomMemberRepository.findByRoomAndUser(room, user).isPresent();
    }

    public Role resolveProjectRole(Project project, User user) {
        if (project.getOwner().getId().equals(user.getId()) || user.getRole() == Role.ADMIN) {
            return Role.OWNER;
        }
        return projectMemberRepository.findByProjectAndUser(project, user)
                .map(ProjectMember::getRole)
                .orElse(Role.VIEWER);
    }

    public CodingRoom revokeInviteToken(String roomCode, User user) {
        CodingRoom room = getRoomByCode(roomCode);
        projectService.checkPermission(room.getProject(), user, Role.EDITOR);

        String newToken = UUID.randomUUID().toString().replace("-", "");
        room.setInviteToken(newToken);
        CodingRoom saved = roomRepository.save(room);

        activityLogService.logActivity(room.getProject(), user, "INVITE_REVOKED",
                "Revoked and regenerated invite link for room " + room.getName());
        return saved;
    }

    public void updateMemberRole(String roomCode, Long userId, Role newRole, User caller) {
        CodingRoom room = getRoomByCode(roomCode);
        projectService.checkPermission(room.getProject(), caller, Role.OWNER);

        List<RoomMember> members = roomMemberRepository.findByRoom(room);
        for (RoomMember m : members) {
            if (m.getUser().getId().equals(userId)) {
                if (m.getUser().getId().equals(room.getHostUser().getId())) {
                    throw new IllegalArgumentException("Cannot change role of room host");
                }
                m.setRole(newRole);
                roomMemberRepository.save(m);
                activityLogService.logActivity(room.getProject(), caller, "ROOM_ROLE_UPDATED",
                        "Changed " + m.getUser().getUsername() + "'s role to " + newRole.name() + " in room " + room.getName());
                return;
            }
        }
        throw new NoSuchElementException("Member not found in room");
    }

    public void leaveRoom(String roomCode, User user) {
        CodingRoom room = getRoomByCode(roomCode);
        roomMemberRepository.findByRoomAndUser(room, user).ifPresent(m -> {
            m.setIsOnline(false);
            m.setLastSeenAt(LocalDateTime.now());
            roomMemberRepository.save(m);
        });
    }

    public void updateCursor(String roomCode, User user, int line, int col) {
        CodingRoom room = getRoomByCode(roomCode);
        roomMemberRepository.findByRoomAndUser(room, user).ifPresent(m -> {
            m.setCurrentCursorLine(line);
            m.setCurrentCursorCol(col);
            m.setLastSeenAt(LocalDateTime.now());
            roomMemberRepository.save(m);
        });
    }

    public List<RoomDto.RoomResponse> toResponseList(List<CodingRoom> rooms, User viewer) {
        if (rooms == null || rooms.isEmpty()) {
            return List.of();
        }
        List<Long> roomIds = new ArrayList<>();
        Set<Long> projectsNeedingRoleLookup = new LinkedHashSet<>();
        Map<Long, User> knownUsers = new HashMap<>();
        if (viewer != null && viewer.getId() != null) {
            knownUsers.put(viewer.getId(), viewer);
        }
        for (CodingRoom room : rooms) {
            if (room.getId() != null) {
                roomIds.add(room.getId());
            }
            if (room.getHostUser() != null && room.getHostUser().getId() != null) {
                knownUsers.putIfAbsent(room.getHostUser().getId(), room.getHostUser());
            }
            if (viewer != null && viewer.getRole() != Role.ADMIN && room.getProject() != null
                    && room.getProject().getId() != null && room.getProject().getOwner() != null
                    && !room.getProject().getOwner().getId().equals(viewer.getId())) {
                projectsNeedingRoleLookup.add(room.getProject().getId());
            }
        }

        Map<Long, List<org.bson.Document>> membersByRoom = new HashMap<>();
        Set<Long> missingUserIds = new LinkedHashSet<>();
        if (!roomIds.isEmpty()) {
            Query mq = new Query(Criteria.where("room").in(roomIds));
            for (org.bson.Document doc : mongoTemplate.find(mq, org.bson.Document.class, "room_members")) {
                Long rid = MongoDocUtils.extractRefId(doc.get("room"));
                Long uid = MongoDocUtils.extractRefId(doc.get("user"));
                if (rid != null) {
                    membersByRoom.computeIfAbsent(rid, k -> new ArrayList<>()).add(doc);
                }
                if (uid != null && !knownUsers.containsKey(uid)) {
                    missingUserIds.add(uid);
                }
            }
        }

        if (!missingUserIds.isEmpty()) {
            for (User u : userRepository.findAllById(missingUserIds)) {
                if (u.getId() != null) {
                    knownUsers.put(u.getId(), u);
                }
            }
        }

        Map<Long, Role> viewerRoleByProject = new HashMap<>();
        if (viewer != null && viewer.getId() != null && !projectsNeedingRoleLookup.isEmpty()) {
            Query pq = new Query(new Criteria().andOperator(
                    Criteria.where("project").in(projectsNeedingRoleLookup),
                    Criteria.where("user").is(viewer.getId())
            ));
            pq.fields().include("project", "role");
            for (org.bson.Document doc : mongoTemplate.find(pq, org.bson.Document.class, "project_members")) {
                Long pid = MongoDocUtils.extractRefId(doc.get("project"));
                Object rawRole = doc.get("role");
                if (pid != null && rawRole != null) {
                    try {
                        viewerRoleByProject.put(pid, Role.valueOf(String.valueOf(rawRole)));
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
        }

        List<RoomDto.RoomResponse> responses = new ArrayList<>(rooms.size());
        for (CodingRoom room : rooms) {
            RoomDto.RoomResponse resp = new RoomDto.RoomResponse();
            resp.setId(room.getId());
            resp.setRoomCode(room.getRoomCode());
            resp.setName(room.getName());
            resp.setDescription(room.getDescription());
            if (room.getProject() != null) {
                resp.setProjectId(room.getProject().getId());
                resp.setProjectName(room.getProject().getName());
            }
            resp.setIsActive(room.getIsActive());
            resp.setMaxMembers(room.getMaxMembers());

            String inviteToken = room.getInviteToken();
            if (viewer != null && viewer.getRole() != Role.ADMIN && room.getProject() != null
                    && room.getProject().getOwner() != null
                    && !room.getProject().getOwner().getId().equals(viewer.getId())) {
                Role viewerRole = viewerRoleByProject.getOrDefault(room.getProject().getId(), Role.VIEWER);
                if (viewerRole == Role.VIEWER) {
                    inviteToken = null;
                }
            }
            resp.setInviteToken(inviteToken);
            resp.setActiveFile(room.getActiveFile());
            resp.setCreatedAt(room.getCreatedAt());
            resp.setUpdatedAt(room.getUpdatedAt());

            if (room.getHostUser() != null) {
                User h = room.getHostUser();
                resp.setHostUser(new AuthDto.UserSummary(h.getId(), h.getUsername(), h.getEmail(), h.getFullName(), h.getAvatarUrl(), h.getRole()));
            }

            List<org.bson.Document> rawMembers = room.getId() != null
                    ? membersByRoom.getOrDefault(room.getId(), List.of())
                    : List.of();
            int onlineCount = 0;
            List<RoomDto.RoomMemberDto> memberDtos = new ArrayList<>(rawMembers.size());
            for (org.bson.Document mDoc : rawMembers) {
                Long uid = MongoDocUtils.extractRefId(mDoc.get("user"));
                User u = uid != null ? knownUsers.get(uid) : null;
                if (u == null) {
                    continue;
                }
                boolean isOnline = Boolean.TRUE.equals(mDoc.getBoolean("is_online"));
                if (isOnline) {
                    onlineCount++;
                }
                RoomDto.RoomMemberDto dto = new RoomDto.RoomMemberDto();
                dto.setUserId(u.getId());
                dto.setUsername(u.getUsername());
                dto.setFullName(u.getFullName());
                dto.setAvatarUrl(u.getAvatarUrl());
                Object rawRole = mDoc.get("role");
                dto.setRole(rawRole != null ? String.valueOf(rawRole) : Role.EDITOR.name());
                dto.setIsOnline(isOnline);
                dto.setCursorColor(mDoc.getString("cursor_color"));
                dto.setCursorLine(MongoDocUtils.toInt(mDoc.get("current_cursor_line"), 1));
                dto.setCursorCol(MongoDocUtils.toInt(mDoc.get("current_cursor_col"), 1));
                memberDtos.add(dto);
            }
            resp.setOnlineMembersCount(onlineCount);
            resp.setMembers(memberDtos);
            responses.add(resp);
        }
        return responses;
    }

    public RoomDto.RoomResponse toResponse(CodingRoom room, User viewer) {
        RoomDto.RoomResponse resp = toResponse(room);
        if (viewer != null && resolveProjectRole(room.getProject(), viewer) == Role.VIEWER) {
            resp.setInviteToken(null);
        }
        return resp;
    }

    public RoomDto.RoomResponse toResponse(CodingRoom room) {
        RoomDto.RoomResponse resp = new RoomDto.RoomResponse();
        resp.setId(room.getId());
        resp.setRoomCode(room.getRoomCode());
        resp.setName(room.getName());
        resp.setDescription(room.getDescription());
        resp.setProjectId(room.getProject().getId());
        resp.setProjectName(room.getProject().getName());
        resp.setIsActive(room.getIsActive());
        resp.setMaxMembers(room.getMaxMembers());
        resp.setInviteToken(room.getInviteToken());
        resp.setActiveFile(room.getActiveFile());
        resp.setCreatedAt(room.getCreatedAt());
        resp.setUpdatedAt(room.getUpdatedAt());

        if (room.getHostUser() != null) {
            User h = room.getHostUser();
            resp.setHostUser(new AuthDto.UserSummary(h.getId(), h.getUsername(), h.getEmail(), h.getFullName(), h.getAvatarUrl(), h.getRole()));
        }

        List<RoomMember> members = roomMemberRepository.findByRoom(room);
        resp.setOnlineMembersCount((int) members.stream().filter(m -> Boolean.TRUE.equals(m.getIsOnline())).count());

        List<RoomDto.RoomMemberDto> memberDtos = new ArrayList<>();
        for (RoomMember m : members) {
            RoomDto.RoomMemberDto dto = new RoomDto.RoomMemberDto();
            dto.setUserId(m.getUser().getId());
            dto.setUsername(m.getUser().getUsername());
            dto.setFullName(m.getUser().getFullName());
            dto.setAvatarUrl(m.getUser().getAvatarUrl());
            dto.setRole(m.getRole().name());
            dto.setIsOnline(m.getIsOnline());
            dto.setCursorColor(m.getCursorColor());
            dto.setCursorLine(m.getCurrentCursorLine());
            dto.setCursorCol(m.getCurrentCursorCol());
            memberDtos.add(dto);
        }
        resp.setMembers(memberDtos);

        return resp;
    }

    private String generateRoomCode() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            sb.append(chars.charAt(random.nextInt(chars.length())));
        }
        return sb.toString();
    }
}
