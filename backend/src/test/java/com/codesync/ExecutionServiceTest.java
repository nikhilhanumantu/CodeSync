package com.codesync;

import com.codesync.dto.AuthDto;
import com.codesync.dto.ExecutionDto;
import com.codesync.dto.ProjectDto;
import com.codesync.execution.ExecutionResult;
import com.codesync.execution.SafeLocalExecutionEngine;
import com.codesync.model.Project;
import com.codesync.model.Role;
import com.codesync.model.User;
import com.codesync.repository.UserRepository;
import com.codesync.service.AuthService;
import com.codesync.service.ExecutionService;
import com.codesync.service.ProjectService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
public class ExecutionServiceTest {

    @Autowired
    private ExecutionService executionService;

    @Autowired
    private SafeLocalExecutionEngine localEngine;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Test
    public void testJavaCodeExecution() {
        String uname = "runneruser_" + System.currentTimeMillis();
        AuthDto.RegisterRequest req = new AuthDto.RegisterRequest();
        req.setUsername(uname);
        req.setEmail(uname + "@example.com");
        req.setPassword("Password123!");
        req.setFullName("Runner User");
        req.setRole(Role.OWNER);
        authService.register(req);

        User user = userRepository.findByUsername(uname).orElseThrow();
        Project project = null;
        try {
            ProjectDto.CreateProjectRequest pReq = new ProjectDto.CreateProjectRequest();
            pReq.setName("ExecTestProject");
            pReq.setDescription("Project for testing compilation and execution");
            project = projectService.createProject(pReq, user);

            // Run the template Main.java
            ExecutionDto.RunCodeRequest runReq = new ExecutionDto.RunCodeRequest();
            runReq.setProjectId(project.getId());
            runReq.setEntryFile("src/main/java/Main.java");

            ExecutionDto.ExecutionResultResponse result = executionService.compileAndRun(runReq, user);
            System.out.println("TEST EXECUTION STATUS: " + result.getStatus());
            System.out.println("TEST EXECUTION STDOUT: " + result.getStdout());
            System.out.println("TEST EXECUTION STDERR: " + result.getStderr());
            assertNotNull(result);
            assertEquals("COMPLETED", result.getStatus());
            assertEquals(0, result.getExitCode());
            assertNotNull(result.getStdout());
            assertTrue(result.getStdout().contains("Welcome to CodeSync Collaborative Java IDE"));
            assertTrue(result.getStdout().contains("StudentManagement"));
        } finally {
            if (project != null) {
                try { projectService.deleteProject(project.getId(), user); } catch (Exception ignored) {}
            }
            userRepository.delete(user);
        }
    }

    @Test
    public void testPathTraversalRejected() {
        String uname = "travuser_" + System.currentTimeMillis();
        AuthDto.RegisterRequest req = new AuthDto.RegisterRequest();
        req.setUsername(uname);
        req.setEmail(uname + "@example.com");
        req.setPassword("Password123!");
        req.setFullName("Traversal User");
        authService.register(req);

        User user = userRepository.findByUsername(uname).orElseThrow();
        Project project = null;
        try {
            ProjectDto.CreateProjectRequest pReq = new ProjectDto.CreateProjectRequest();
            pReq.setName("TraversalTestProject");
            project = projectService.createProject(pReq, user);

            ExecutionDto.RunCodeRequest badEntryReq = new ExecutionDto.RunCodeRequest();
            badEntryReq.setProjectId(project.getId());
            badEntryReq.setEntryFile("../evil.java");
            assertThrows(IllegalArgumentException.class, () -> executionService.compileAndRun(badEntryReq, user));

            ExecutionDto.RunCodeRequest badProjectFileReq = new ExecutionDto.RunCodeRequest();
            badProjectFileReq.setProjectId(project.getId());
            badProjectFileReq.setEntryFile("src/main/java/Main.java");
            badProjectFileReq.setProjectFiles(Map.of("../../escape.java", "public class Escape {}"));
            assertThrows(IllegalArgumentException.class, () -> executionService.compileAndRun(badProjectFileReq, user));
        } finally {
            if (project != null) {
                try { projectService.deleteProject(project.getId(), user); } catch (Exception ignored) {}
            }
            userRepository.delete(user);
        }
    }

    @Test
    public void testSafeLocalExecutionEngineInfiniteLoopTimeout() throws Exception {
        Path tempDir = Files.createTempDirectory("codesync_timeout_test_");
        try {
            Path srcDir = tempDir.resolve("src/main/java");
            Files.createDirectories(srcDir);
            Files.writeString(
                    srcDir.resolve("Main.java"),
                    "public class Main { public static void main(String[] args) { System.out.println(\"started\"); System.out.flush(); while (true) {} } }",
                    StandardCharsets.UTF_8
            );

            long start = System.currentTimeMillis();
            ExecutionResult res = localEngine.runJavaProject(999999L, tempDir.toString(), "src/main/java/Main.java", null, 2, null);
            long elapsed = System.currentTimeMillis() - start;

            assertEquals("TIMED_OUT", res.getStatus());
            assertTrue(elapsed < 7000, "Timeout should complete promptly without pipe deadlock; elapsed=" + elapsed + "ms");
        } finally {
            try (var walk = Files.walk(tempDir)) {
                walk.sorted((a, b) -> b.compareTo(a)).forEach(p -> {
                    try { Files.deleteIfExists(p); } catch (Exception ignored) {}
                });
            }
        }
    }
}
