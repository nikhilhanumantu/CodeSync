package com.codesync;

import com.codesync.dto.AuthDto;
import com.codesync.dto.FileDto;
import com.codesync.dto.ProjectDto;
import com.codesync.dto.RoomDto;
import com.codesync.dto.VersionDto;
import com.codesync.model.*;
import com.codesync.repository.ExecutionJobRepository;
import com.codesync.repository.UserRepository;
import com.codesync.service.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
public class SecurityHardeningAndVersioningTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AuthService authService;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private FileService fileService;

    @Autowired
    private VersionService versionService;

    @Autowired
    private RoomService roomService;

    @Autowired
    private DashboardService dashboardService;

    @Autowired
    private ExecutionJobRepository jobRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    public void testSecurityHardeningEndpointsAndVersioning() throws Exception {
        long ts = System.currentTimeMillis();
        String ownerName = "sec_owner_" + ts;
        String outsiderName = "sec_outsider_" + ts;

        User owner = null;
        User outsider = null;
        Project privateProject = null;
        ExecutionJob savedJob = null;

        try {
            // 0. Public auth UI pages, styles, scripts, and mascot assets must be accessible without auth
            mockMvc.perform(get("/login.html")).andExpect(status().isOk());
            mockMvc.perform(get("/register.html")).andExpect(status().isOk());
            mockMvc.perform(get("/css/auth-experience.css")).andExpect(status().isOk());
            mockMvc.perform(get("/js/auth-mascot.js")).andExpect(status().isOk());
            mockMvc.perform(get("/assets/mascot-login.png")).andExpect(status().isOk());
            mockMvc.perform(get("/assets/mascot-login-chat.png")).andExpect(status().isOk());
            mockMvc.perform(get("/assets/mascot-register.png")).andExpect(status().isOk());
            mockMvc.perform(get("/assets/mascot-register-wave.png")).andExpect(status().isOk());
            mockMvc.perform(get("/assets/mascot-register-robot-wave.png")).andExpect(status().isOk());
            mockMvc.perform(get("/assets/mascot-forgot-idle.png")).andExpect(status().isOk());
            mockMvc.perform(get("/assets/mascot-forgot-send.png")).andExpect(status().isOk());
            mockMvc.perform(get("/assets/mascot-forgot-sent.png")).andExpect(status().isOk());
            mockMvc.perform(get("/assets/codesync-logo.svg")).andExpect(status().isOk());
            mockMvc.perform(get("/assets/lang/java.png")).andExpect(status().isOk());

            // 1. Verify /api/auth/register ignores "role": "ADMIN" and assigns Role.EDITOR
            MvcResult regRes = mockMvc.perform(post("/api/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "username", ownerName,
                                    "email", ownerName + "@example.com",
                                    "password", "Password123!",
                                    "fullName", "Sec Owner",
                                    "role", "ADMIN"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.user.role").value("EDITOR"))
                    .andReturn();

            JsonNode ownerAuth = objectMapper.readTree(regRes.getResponse().getContentAsString()).path("data");
            String ownerAccessToken = ownerAuth.path("token").asText();
            String ownerRefreshToken = ownerAuth.path("refreshToken").asText();

            // Register outsider
            AuthDto.RegisterRequest outsiderReq = new AuthDto.RegisterRequest();
            outsiderReq.setUsername(outsiderName);
            outsiderReq.setEmail(outsiderName + "@example.com");
            outsiderReq.setPassword("Password123!");
            outsiderReq.setFullName("Sec Outsider");
            AuthDto.AuthResponse outsiderAuth = authService.register(outsiderReq);
            String outsiderToken = outsiderAuth.getToken();

            owner = userRepository.findByUsername(ownerName).orElseThrow();
            outsider = userRepository.findByUsername(outsiderName).orElseThrow();

            // 2. Refresh token must be rejected as a Bearer access token, accepted by /api/auth/refresh
            mockMvc.perform(get("/api/projects")
                            .header("Authorization", "Bearer " + ownerRefreshToken))
                    .andExpect(status().isForbidden());

            mockMvc.perform(post("/api/auth/refresh")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("refreshToken", ownerRefreshToken))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.token").isNotEmpty());

            // 3. Create owner's private project, room, file snapshot, and job
            ProjectDto.CreateProjectRequest pReq = new ProjectDto.CreateProjectRequest();
            pReq.setName("PrivateVault_" + ts);
            pReq.setVisibility("PRIVATE");
            privateProject = projectService.createProject(pReq, owner);

            List<ProjectFile> files = fileService.getFilesForProject(privateProject);
            ProjectFile targetFile = files.stream()
                    .filter(f -> !Boolean.TRUE.equals(f.getIsDirectory()))
                    .findFirst()
                    .orElseThrow();

            // Test VersionService LCS snapshot counters on same-line-count modification
            VersionDto.CreateSnapshotRequest snap1Req = new VersionDto.CreateSnapshotRequest();
            snap1Req.setFileId(targetFile.getId());
            snap1Req.setCommitMessage("v1");
            snap1Req.setContent("line1\nline2\nline3");
            FileVersion v1 = versionService.createSnapshot(snap1Req, owner);
            assertEquals(3, v1.getLinesAdded());
            assertEquals(0, v1.getLinesDeleted());

            VersionDto.CreateSnapshotRequest snap2Req = new VersionDto.CreateSnapshotRequest();
            snap2Req.setFileId(targetFile.getId());
            snap2Req.setCommitMessage("v2 same line count edit");
            snap2Req.setContent("line1\nline2_changed\nline3");
            FileVersion v2 = versionService.createSnapshot(snap2Req, owner);
            assertEquals(1, v2.getLinesAdded(), "Replacing 1 line in 3-line file must record 1 added line");
            assertEquals(1, v2.getLinesDeleted(), "Replacing 1 line in 3-line file must record 1 deleted line");

            RoomDto.CreateRoomRequest roomReq = new RoomDto.CreateRoomRequest();
            roomReq.setName("PrivateRoom");
            roomReq.setProjectId(privateProject.getId());
            CodingRoom room = roomService.createRoom(roomReq, owner);

            savedJob = new ExecutionJob(privateProject, owner, targetFile.getPath(), "LOCAL_SANDBOX");
            savedJob.setStatus("COMPLETED");
            savedJob = jobRepository.save(savedJob);

            // 4. Outsider must receive 403 Forbidden across all private resources
            mockMvc.perform(get("/api/files/project/" + privateProject.getId())
                            .header("Authorization", "Bearer " + outsiderToken))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get("/api/versions/file/" + targetFile.getId())
                            .header("Authorization", "Bearer " + outsiderToken))
                    .andExpect(status().isForbidden());

            mockMvc.perform(post("/api/versions/snapshot")
                            .header("Authorization", "Bearer " + outsiderToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "fileId", targetFile.getId(),
                                    "commitMessage", "unauthorized",
                                    "content", "hack"
                            ))))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get("/api/execution/" + savedJob.getId())
                            .header("Authorization", "Bearer " + outsiderToken))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get("/api/rooms/" + room.getRoomCode())
                            .header("Authorization", "Bearer " + outsiderToken))
                    .andExpect(status().isForbidden());

            mockMvc.perform(post("/api/rooms/" + room.getRoomCode() + "/join")
                            .header("Authorization", "Bearer " + outsiderToken))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get("/api/chat/room/" + room.getRoomCode())
                            .header("Authorization", "Bearer " + outsiderToken))
                    .andExpect(status().isForbidden());

            mockMvc.perform(post("/api/chat/room/" + room.getRoomCode())
                            .header("Authorization", "Bearer " + outsiderToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("message", "intrusion"))))
                    .andExpect(status().isForbidden());

            // 5. Path traversal via REST execution endpoint is rejected (400 Bad Request)
            mockMvc.perform(post("/api/execution/run")
                            .header("Authorization", "Bearer " + ownerAccessToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "projectId", privateProject.getId(),
                                    "entryFile", "../evil.java",
                                    "sourceCode", "public class Evil {}"
                            ))))
                    .andExpect(status().isBadRequest());

            // 5b. Path traversal / illegal paths via FileService operations are rejected
            final Project targetProj = privateProject;
            for (String badPath : List.of("../evil.java", "src\\evil.java", "/etc/passwd", "C:\\evil.java", "foo\0bar.java", "  ")) {
                assertThrows(IllegalArgumentException.class, () -> fileService.validateRelativePath(badPath),
                        "Expected validateRelativePath to reject: " + badPath);
                assertThrows(IllegalArgumentException.class, () -> fileService.saveOrUpdateFile(targetProj, badPath, "x"),
                        "Expected saveOrUpdateFile to reject: " + badPath);
                FileDto.CreateFileRequest badReq = new FileDto.CreateFileRequest();
                badReq.setPath(badPath);
                badReq.setContent("x");
                assertThrows(IllegalArgumentException.class, () -> fileService.createFile(targetProj, badReq),
                        "Expected createFile to reject: " + badPath);
                assertThrows(IllegalArgumentException.class, () -> fileService.renameFile(targetProj, "README.md", badPath),
                        "Expected renameFile to reject: " + badPath);
                assertThrows(IllegalArgumentException.class, () -> fileService.deleteFile(targetProj, badPath),
                        "Expected deleteFile to reject: " + badPath);
            }
            assertEquals("src/main/App.java", fileService.validateRelativePath("src/main/App.java"));

            // 6. DashboardService preserves activeRoomsCount vs activeRooms list and scopes activities
            Map<String, Object> outsiderDash = dashboardService.getDashboardData(outsider);
            assertTrue(outsiderDash.get("activeRoomsCount") instanceof Number);
            assertTrue(outsiderDash.get("activeRooms") instanceof List);
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> outsiderActs = (List<Map<String, Object>>) outsiderDash.get("recentActivities");
            final Long privateProjectId = privateProject.getId();
            long leakedProjectActs = outsiderActs.stream()
                    .filter(a -> privateProjectId.equals(a.get("projectId")))
                    .count();
            assertEquals(0, leakedProjectActs, "Outsider dashboard must not leak owner's private project activity");
        } finally {
            if (savedJob != null && savedJob.getId() != null) {
                try { jobRepository.deleteById(savedJob.getId()); } catch (Exception ignored) {}
            }
            if (privateProject != null && owner != null) {
                try { projectService.deleteProject(privateProject.getId(), owner); } catch (Exception ignored) {}
            }
            if (owner != null) {
                try { userRepository.delete(owner); } catch (Exception ignored) {}
            }
            if (outsider != null) {
                try { userRepository.delete(outsider); } catch (Exception ignored) {}
            }
        }
    }
}
