package com.codesync.service;

import com.codesync.dto.AuthDto;
import com.codesync.dto.ProjectDto;
import com.codesync.model.*;
import com.codesync.repository.*;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository memberRepository;
    private final CodingRoomRepository roomRepository;
    private final RoomMemberRepository roomMemberRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ProjectFileRepository projectFileRepository;
    private final FileVersionRepository fileVersionRepository;
    private final ExecutionJobRepository executionJobRepository;
    private final ActivityLogRepository activityLogRepository;
    private final UserRepository userRepository;
    private final FileService fileService;
    private final ActivityLogService activityLogService;
    private final NotificationService notificationService;

    public ProjectService(ProjectRepository projectRepository, ProjectMemberRepository memberRepository,
                          CodingRoomRepository roomRepository, RoomMemberRepository roomMemberRepository,
                          ChatMessageRepository chatMessageRepository, ProjectFileRepository projectFileRepository,
                          FileVersionRepository fileVersionRepository, ExecutionJobRepository executionJobRepository,
                          ActivityLogRepository activityLogRepository, UserRepository userRepository,
                          FileService fileService, ActivityLogService activityLogService,
                          NotificationService notificationService) {
        this.projectRepository = projectRepository;
        this.memberRepository = memberRepository;
        this.roomRepository = roomRepository;
        this.roomMemberRepository = roomMemberRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.projectFileRepository = projectFileRepository;
        this.fileVersionRepository = fileVersionRepository;
        this.executionJobRepository = executionJobRepository;
        this.activityLogRepository = activityLogRepository;
        this.userRepository = userRepository;
        this.fileService = fileService;
        this.activityLogService = activityLogService;
        this.notificationService = notificationService;
    }

    public Project createProject(ProjectDto.CreateProjectRequest request, User owner) {
        Project project = new Project(request.getName(), request.getDescription(), owner, request.getVisibility());
        project = projectRepository.save(project);

        // Add owner as OWNER member
        ProjectMember ownerMember = new ProjectMember(project, owner, Role.OWNER);
        memberRepository.save(ownerMember);

        // Initialize template files based on selected language (defaults to Java 21)
        fileService.initializeProjectTemplate(project, request.getLanguage());

        activityLogService.logActivity(project, owner, "PROJECT_CREATED", "Created project " + project.getName());

        return project;
    }

    public Project getProjectById(Long id) {
        return projectRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Project not found with id: " + id));
    }

    public List<Project> getAccessibleProjects(User user) {
        Map<Long, Project> byId = new LinkedHashMap<>();
        for (Project p : projectRepository.findByOwnerAndIsArchivedFalseOrderByUpdatedAtDesc(user)) {
            if (p.getId() != null) byId.put(p.getId(), p);
        }
        Set<Long> memberProjectIds = new LinkedHashSet<>();
        for (ProjectMember pm : memberRepository.findByUser(user)) {
            if (pm.getProject() != null && pm.getProject().getId() != null) {
                memberProjectIds.add(pm.getProject().getId());
            }
        }
        if (!memberProjectIds.isEmpty()) {
            for (Project p : projectRepository.findByIsArchivedFalseAndIdInOrderByUpdatedAtDesc(memberProjectIds)) {
                if (p.getId() != null) byId.putIfAbsent(p.getId(), p);
            }
        }
        List<Project> result = new ArrayList<>(byId.values());
        result.sort((a, b) -> {
            if (b.getUpdatedAt() == null) return -1;
            if (a.getUpdatedAt() == null) return 1;
            return b.getUpdatedAt().compareTo(a.getUpdatedAt());
        });
        return result;
    }

    public List<Project> getSharedWithMeProjects(User user) {
        Set<Long> memberProjectIds = new LinkedHashSet<>();
        for (ProjectMember pm : memberRepository.findByUser(user)) {
            if (pm.getProject() != null && pm.getProject().getId() != null) {
                memberProjectIds.add(pm.getProject().getId());
            }
        }
        if (memberProjectIds.isEmpty()) {
            return List.of();
        }
        List<Project> result = new ArrayList<>();
        for (Project p : projectRepository.findByIsArchivedFalseAndIdInOrderByUpdatedAtDesc(memberProjectIds)) {
            if (p.getOwner() != null && !p.getOwner().getId().equals(user.getId())) {
                result.add(p);
            }
        }
        return result;
    }

    public Project updateProject(Long id, ProjectDto.UpdateProjectRequest request, User user) {
        Project project = getProjectById(id);
        checkPermission(project, user, Role.OWNER);

        if (request.getName() != null && !request.getName().isBlank()) {
            project.setName(request.getName());
        }
        if (request.getDescription() != null) {
            project.setDescription(request.getDescription());
        }
        if (request.getVisibility() != null) {
            project.setVisibility(request.getVisibility());
        }
        if (request.getIsArchived() != null) {
            project.setIsArchived(request.getIsArchived());
        }
        Project saved = projectRepository.save(project);
        activityLogService.logActivity(saved, user, "PROJECT_UPDATED", "Updated project settings for " + saved.getName());
        return saved;
    }

    public Project archiveProject(Long id, Boolean archive, User user) {
        Project project = getProjectById(id);
        checkPermission(project, user, Role.OWNER);
        project.setIsArchived(archive != null && archive);
        Project saved = projectRepository.save(project);
        activityLogService.logActivity(saved, user, Boolean.TRUE.equals(archive) ? "PROJECT_ARCHIVED" : "PROJECT_UNARCHIVED",
                (Boolean.TRUE.equals(archive) ? "Archived project " : "Restored project ") + saved.getName());
        return saved;
    }

    public void deleteProject(Long id, User user) {
        Project project = getProjectById(id);
        checkPermission(project, user, Role.OWNER);
        String projName = project.getName();

        // 1. Clean up rooms and associated members & chat messages
        List<CodingRoom> rooms = roomRepository.findByProject(project);
        for (CodingRoom r : rooms) {
            chatMessageRepository.deleteByRoom(r);
            roomMemberRepository.deleteByRoom(r);
        }
        roomRepository.deleteAll(rooms);

        // 2. Clean up files and versions
        List<ProjectFile> files = projectFileRepository.findByProject(project);
        for (ProjectFile f : files) {
            fileVersionRepository.deleteByFile(f);
        }
        projectFileRepository.deleteAll(files);

        // 3. Clean up execution jobs
        executionJobRepository.deleteByProject(project);

        // 4. Detach activity logs
        List<ActivityLog> logs = activityLogRepository.findByProject(project);
        for (ActivityLog l : logs) {
            l.setProject(null);
            activityLogRepository.save(l);
        }

        // 5. Delete project members
        memberRepository.deleteByProject(project);

        // 6. Delete project
        projectRepository.delete(project);
        activityLogService.logActivity(null, user, "PROJECT_DELETED", "Deleted project " + projName);
    }

    public void addCollaborator(Long projectId, ProjectDto.AddMemberRequest request, User caller) {
        Project project = getProjectById(projectId);
        checkPermission(project, caller, Role.OWNER);

        User collaborator = userRepository.findByUsername(request.getUsernameOrEmail())
                .or(() -> userRepository.findByEmail(request.getUsernameOrEmail()))
                .orElseThrow(() -> new NoSuchElementException("User not found: " + request.getUsernameOrEmail()));

        Role roleToAssign = request.getRole() != null ? request.getRole() : Role.EDITOR;

        var existingOpt = memberRepository.findByProjectAndUser(project, collaborator);
        if (existingOpt.isPresent()) {
            ProjectMember m = existingOpt.get();
            m.setRole(roleToAssign);
            memberRepository.save(m);
        } else {
            ProjectMember member = new ProjectMember(project, collaborator, roleToAssign);
            memberRepository.save(member);
        }

        activityLogService.logActivity(project, caller, "COLLABORATOR_ADDED",
                "Added " + collaborator.getUsername() + " as " + roleToAssign.name() + " in " + project.getName());
        notificationService.sendNotification(collaborator, "Added to project",
                caller.getUsername() + " added you to project " + project.getName() + " as " + roleToAssign.name(),
                "INVITATION", "editor.html?project=" + project.getId());
    }

    public void updateCollaboratorRole(Long projectId, Long targetUserId, Role newRole, User caller) {
        Project project = getProjectById(projectId);
        checkPermission(project, caller, Role.OWNER);

        User targetUser = userRepository.findById(targetUserId)
                .orElseThrow(() -> new NoSuchElementException("User not found with id: " + targetUserId));

        if (project.getOwner().getId().equals(targetUserId)) {
            throw new IllegalArgumentException("Cannot change role of project owner");
        }

        ProjectMember member = memberRepository.findByProjectAndUser(project, targetUser)
                .orElseThrow(() -> new NoSuchElementException("User is not a collaborator on this project"));

        member.setRole(newRole);
        memberRepository.save(member);

        activityLogService.logActivity(project, caller, "ROLE_UPDATED",
                "Updated " + targetUser.getUsername() + "'s role to " + newRole.name() + " in " + project.getName());
        notificationService.sendNotification(targetUser, "Role updated",
                caller.getUsername() + " changed your role in " + project.getName() + " to " + newRole.name(),
                "ROLE_CHANGE", "editor.html?project=" + project.getId());
    }

    public void removeCollaborator(Long projectId, Long targetUserId, User caller) {
        Project project = getProjectById(projectId);
        checkPermission(project, caller, Role.OWNER);

        User targetUser = userRepository.findById(targetUserId)
                .orElseThrow(() -> new NoSuchElementException("User not found"));

        if (project.getOwner().getId().equals(targetUserId)) {
            throw new IllegalArgumentException("Cannot remove project owner");
        }

        memberRepository.deleteByProjectAndUser(project, targetUser);
        activityLogService.logActivity(project, caller, "COLLABORATOR_REMOVED",
                "Removed " + targetUser.getUsername() + " from project " + project.getName());
    }

    public ProjectDto.ProjectResponse toResponse(Project p) {
        ProjectDto.ProjectResponse resp = new ProjectDto.ProjectResponse();
        resp.setId(p.getId());
        resp.setName(p.getName());
        resp.setDescription(p.getDescription());
        resp.setVisibility(p.getVisibility());
        resp.setIsArchived(p.getIsArchived());
        resp.setDefaultBranch(p.getDefaultBranch());
        resp.setCreatedAt(p.getCreatedAt());
        resp.setUpdatedAt(p.getUpdatedAt());

        if (p.getOwner() != null) {
            resp.setOwner(new AuthDto.UserSummary(
                    p.getOwner().getId(), p.getOwner().getUsername(), p.getOwner().getEmail(),
                    p.getOwner().getFullName(), p.getOwner().getAvatarUrl(), p.getOwner().getRole()
            ));
        }

        List<ProjectMember> members = memberRepository.findByProject(p);
        resp.setMemberCount(members.size());
        resp.setActiveRoomCount(roomRepository.findByProjectAndIsActiveTrue(p).size());

        List<AuthDto.UserSummary> collabs = new ArrayList<>();
        for (ProjectMember pm : members) {
            User u = pm.getUser();
            collabs.add(new AuthDto.UserSummary(
                    u.getId(), u.getUsername(), u.getEmail(), u.getFullName(), u.getAvatarUrl(), pm.getRole()
            ));
        }
        resp.setActiveCollaborators(collabs);

        return resp;
    }

    public void checkPermission(Project project, User user, Role minRole) {
        if (project.getOwner().getId().equals(user.getId()) || user.getRole() == Role.ADMIN) {
            return;
        }
        ProjectMember member = memberRepository.findByProjectAndUser(project, user)
                .orElseThrow(() -> new SecurityException("User does not have access to this project"));

        if (minRole == Role.OWNER && member.getRole() != Role.OWNER) {
            throw new SecurityException("Owner permission required");
        }
        if (minRole == Role.EDITOR && member.getRole() == Role.VIEWER) {
            throw new SecurityException("Edit permission required");
        }
    }
}
