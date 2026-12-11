package com.codesync.service;

import com.codesync.dto.AuthDto;
import com.codesync.dto.RoomDto;
import com.codesync.model.*;
import com.codesync.repository.CodingRoomRepository;
import com.codesync.repository.ProjectMemberRepository;
import com.codesync.repository.RoomMemberRepository;
import org.springframework.stereotype.Service;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

@Service
public class RoomService {

    private final CodingRoomRepository roomRepository;
    private final RoomMemberRepository roomMemberRepository;
    private final ProjectService projectService;
    private final ProjectMemberRepository projectMemberRepository;
    private final ActivityLogService activityLogService;
    private final NotificationService notificationService;

    private static final String[] CURSOR_COLORS = {
            "#7138F5", "#9747FF", "#22C55E", "#EF4444", "#F59E0B", "#06B6D4", "#EC4899", "#3B82F6"
    };
    private final SecureRandom random = new SecureRandom();

    public RoomService(CodingRoomRepository roomRepository, RoomMemberRepository roomMemberRepository,
                       ProjectService projectService, ProjectMemberRepository projectMemberRepository,
                       ActivityLogService activityLogService, NotificationService notificationService) {
        this.roomRepository = roomRepository;
        this.roomMemberRepository = roomMemberRepository;
        this.projectService = projectService;
        this.projectMemberRepository = projectMemberRepository;
        this.activityLogService = activityLogService;
        this.notificationService = notificationService;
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
        List<Project> accessibleProjects = projectService.getAccessibleProjects(user);
        if (accessibleProjects.isEmpty()) {
            return List.of();
        }
        return roomRepository.findByIsActiveTrueAndProjectInOrderByUpdatedAtDesc(accessibleProjects);
    }

    public RoomMember joinRoom(String roomCode, User user) {
        CodingRoom room = getRoomByCode(roomCode);
        if (!Boolean.TRUE.equals(room.getIsActive())) {
            throw new IllegalStateException("Coding room is inactive");
        }

        // Enforce existing project membership (do not auto-grant EDITOR by roomCode alone)
        Project project = room.getProject();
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

    private Role resolveProjectRole(Project project, User user) {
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
