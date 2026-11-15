package com.codesync;

import com.codesync.dto.AuthDto;
import com.codesync.dto.ExecutionDto;
import com.codesync.dto.ProjectDto;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("h2")
@Transactional
public class ExecutionServiceTest {

    @Autowired
    private ExecutionService executionService;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Test
    public void testJavaCodeExecution() {
        AuthDto.RegisterRequest req = new AuthDto.RegisterRequest();
        req.setUsername("runneruser");
        req.setEmail("runner@example.com");
        req.setPassword("Password123!");
        req.setFullName("Runner User");
        req.setRole(Role.OWNER);
        authService.register(req);

        User user = userRepository.findByUsername("runneruser").orElseThrow();

        ProjectDto.CreateProjectRequest pReq = new ProjectDto.CreateProjectRequest();
        pReq.setName("ExecTestProject");
        pReq.setDescription("Project for testing compilation and execution");
        Project project = projectService.createProject(pReq, user);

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
    }
}
