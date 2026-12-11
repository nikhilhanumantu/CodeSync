package com.codesync;

import com.codesync.dto.AuthDto;
import com.codesync.dto.ProjectDto;
import com.codesync.dto.RoomDto;
import com.codesync.model.Project;
import com.codesync.model.Role;
import com.codesync.model.User;
import com.codesync.repository.CodingRoomRepository;
import com.codesync.repository.ProjectRepository;
import com.codesync.repository.UserRepository;
import com.codesync.service.AuthService;
import com.codesync.service.ProjectService;
import com.codesync.service.RoomService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class CodeSyncApplication {

    public static void main(String[] args) {
        SpringApplication.run(CodeSyncApplication.class, args);
    }

    @Bean
    public CommandLineRunner seedDemoData(UserRepository userRepository,
                                          ProjectRepository projectRepository,
                                          CodingRoomRepository roomRepository,
                                          AuthService authService,
                                          ProjectService projectService,
                                          RoomService roomService) {
        return args -> {
            if (userRepository.count() == 0) {
                System.out.println(">>> Seeding CodeSync demo users and initial project...");

                // 1. Create demo users
                AuthDto.RegisterRequest u1 = new AuthDto.RegisterRequest();
                u1.setUsername("nikhil");
                u1.setEmail("nikhil@codesync.dev");
                u1.setFullName("Nikhil Hanumantu");
                u1.setPassword("password123");
                u1.setRole(Role.OWNER);
                authService.register(u1);

                AuthDto.RegisterRequest u2 = new AuthDto.RegisterRequest();
                u2.setUsername("rahul");
                u2.setEmail("rahul@codesync.dev");
                u2.setFullName("Rahul Sharma");
                u2.setPassword("password123");
                u2.setRole(Role.EDITOR);
                authService.register(u2);

                AuthDto.RegisterRequest u3 = new AuthDto.RegisterRequest();
                u3.setUsername("kiran");
                u3.setEmail("kiran@codesync.dev");
                u3.setFullName("Kiran Patel");
                u3.setPassword("password123");
                u3.setRole(Role.EDITOR);
                authService.register(u3);

                User nikhil = userRepository.findByUsername("nikhil").orElseThrow();
                nikhil.setRole(Role.OWNER);
                nikhil = userRepository.save(nikhil);
                User rahul = userRepository.findByUsername("rahul").orElseThrow();
                User kiran = userRepository.findByUsername("kiran").orElseThrow();

                // 2. Create demo projects
                ProjectDto.CreateProjectRequest p1Req = new ProjectDto.CreateProjectRequest();
                p1Req.setName("StudentManagement");
                p1Req.setDescription("REST API backend with PostgreSQL and Spring Boot 3.2 data layer.");
                p1Req.setVisibility("SHARED");
                Project p1 = projectService.createProject(p1Req, nikhil);

                projectService.addCollaborator(p1.getId(), new ProjectDto.AddMemberRequest() {{
                    setUsernameOrEmail("rahul");
                    setRole(Role.EDITOR);
                }}, nikhil);

                projectService.addCollaborator(p1.getId(), new ProjectDto.AddMemberRequest() {{
                    setUsernameOrEmail("kiran");
                    setRole(Role.EDITOR);
                }}, nikhil);

                ProjectDto.CreateProjectRequest p2Req = new ProjectDto.CreateProjectRequest();
                p2Req.setName("OnlineExam");
                p2Req.setDescription("Real-time code test sandbox with Wandbox container isolated cloud runners.");
                p2Req.setVisibility("PRIVATE");
                projectService.createProject(p2Req, nikhil);

                // 3. Create demo coding room
                RoomDto.CreateRoomRequest r1Req = new RoomDto.CreateRoomRequest();
                r1Req.setName("Java Team Room");
                r1Req.setDescription("Collaborative Sprint Alpha on StudentManagement");
                r1Req.setProjectId(p1.getId());
                r1Req.setMaxMembers(10);
                r1Req.setActiveFile("src/main/java/Main.java");
                roomService.createRoom(r1Req, nikhil);

                System.out.println(">>> CodeSync demo data successfully seeded!");
                System.out.println(">>> Login credentials: nikhil / password123");
            }
        };
    }
}
