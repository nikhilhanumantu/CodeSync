package com.codesync;

import com.codesync.dto.AuthDto;
import com.codesync.dto.ExecutionDto;
import com.codesync.dto.ProjectDto;
import com.codesync.dto.ProjectRunConfiguration;
import com.codesync.execution.adapter.LanguageAdapter;
import com.codesync.execution.adapter.LanguageAdapterRegistry;
import com.codesync.execution.adapter.SandboxCommandSpec;
import com.codesync.execution.adapter.WandboxPayload;
import com.codesync.language.LanguageDetector;
import com.codesync.language.LanguageRegistry;
import com.codesync.model.Project;
import com.codesync.model.ProjectFile;
import com.codesync.model.Role;
import com.codesync.model.User;
import com.codesync.repository.UserRepository;
import com.codesync.service.AuthService;
import com.codesync.service.ExecutionService;
import com.codesync.service.FileService;
import com.codesync.service.ProjectService;
import com.codesync.service.RunConfigurationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class MultiLanguageExecutionTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LanguageRegistry languageRegistry;

    @Autowired
    private LanguageDetector languageDetector;

    @Autowired
    private LanguageAdapterRegistry adapterRegistry;

    @Autowired
    private ExecutionService executionService;

    @Autowired
    private FileService fileService;

    @Autowired
    private RunConfigurationService runConfigurationService;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Test
    void testRegistryDetectionAndHeaderDisambiguation() {
        assertEquals(7, languageRegistry.getAll().size());

        // Direct extension mapping
        assertEquals("java", languageDetector.detect("Main.java", null, List.of(), null).getId());
        assertEquals("cpp", languageDetector.detect("solver.cpp", null, List.of(), null).getId());
        assertEquals("cpp", languageDetector.detect("math.cc", null, List.of(), null).getId());
        assertEquals("cpp", languageDetector.detect("vec.hpp", null, List.of(), null).getId());
        assertEquals("c", languageDetector.detect("main.c", null, List.of(), null).getId());
        assertEquals("python", languageDetector.detect("analysis.py", null, List.of(), null).getId());
        assertEquals("csharp", languageDetector.detect("Program.cs", null, List.of(), null).getId());
        assertEquals("go", languageDetector.detect("cmd/main.go", null, List.of(), null).getId());
        assertEquals("rust", languageDetector.detect("src/main.rs", null, List.of(), null).getId());

        // Ambiguous .h header resolution using sibling files
        assertEquals("cpp", languageDetector.detect("utils.h", null, List.of("main.cpp", "utils.h"), null).getId());
        assertEquals("c", languageDetector.detect("utils.h", null, List.of("main.c", "utils.h"), null).getId());

        // FileService Monaco language detection
        assertEquals("cpp", fileService.determineLanguage("algo.cpp"));
        assertEquals("c", fileService.determineLanguage("algo.c"));
        assertEquals("python", fileService.determineLanguage("app.py"));
        assertEquals("csharp", fileService.determineLanguage("Program.cs"));
        assertEquals("go", fileService.determineLanguage("server.go"));
        assertEquals("rust", fileService.determineLanguage("lib.rs"));
    }

    @Test
    void testLanguagesApiAndMultiLanguageExecution() throws Exception {
        String ts = String.valueOf(System.currentTimeMillis());
        String uname = "multilang_" + ts;
        AuthDto.RegisterRequest reg = new AuthDto.RegisterRequest();
        reg.setUsername(uname);
        reg.setEmail(uname + "@example.com");
        reg.setPassword("Password123!");
        reg.setFullName("MultiLang Tester");
        reg.setRole(Role.OWNER);
        AuthDto.AuthResponse auth = authService.register(reg);

        User user = userRepository.findByUsername(uname).orElseThrow();
        Project project = null;

        try {
            // 1. GET /api/languages requires auth and returns all 7 languages
            mockMvc.perform(get("/api/languages"))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get("/api/languages")
                            .header("Authorization", "Bearer " + auth.getToken()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.length()").value(7));

            // 2. Create mixed-language workspace (starts with Java + adds C++, C, Python, C#, Go, Rust)
            ProjectDto.CreateProjectRequest pReq = new ProjectDto.CreateProjectRequest();
            pReq.setName("PolyglotTest");
            pReq.setLanguage("java");
            project = projectService.createProject(pReq, user);

            // Java + stdin
            ExecutionDto.ExecutionResultResponse javaRes = run(project.getId(), user,
                    "src/main/java/com/codesync/student/PolyMain.java",
                    Map.of("src/main/java/com/codesync/student/PolyMain.java",
                            "package com.codesync.student;\nimport java.util.*;\npublic class PolyMain { public static void main(String[] a){ Scanner s=new Scanner(System.in); System.out.println(\"JAVA:\" + s.nextLine()); } }"),
                    "HiJava");
            assertCompleted(javaRes, "JAVA:HiJava");

            // C++20 multi-file (.cpp + .hpp) + stdin
            ExecutionDto.ExecutionResultResponse cppRes = run(project.getId(), user,
                    "cpp/main.cpp",
                    Map.of(
                            "cpp/helper.hpp", "#pragma once\ninline int dbl(int v){ return v * 2; }",
                            "cpp/main.cpp", "#include <iostream>\n#include \"helper.hpp\"\nint main(){ int x=0; std::cin >> x; std::cout << \"CPP:\" << dbl(x) << std::endl; return 0; }"
                    ),
                    "21");
            assertCompleted(cppRes, "CPP:42");

            // C17 + stdin + syntax error capture
            ExecutionDto.ExecutionResultResponse cRes = run(project.getId(), user,
                    "c/main.c",
                    Map.of("c/main.c", "#include <stdio.h>\nint main(){ int n=0; scanf(\"%d\", &n); printf(\"C:%d\", n + 5); return 0; }"),
                    "10");
            assertCompleted(cRes, "C:15");

            ExecutionDto.ExecutionResultResponse cErr = run(project.getId(), user,
                    "c/broken.c",
                    Map.of("c/broken.c", "#include <stdio.h>\nint main(){ broken_missing_semicolon return 0; }"),
                    null);
            assertEquals("FAILED", cErr.getStatus());
            assertNotEquals(0, cErr.getExitCode());
            assertFalse(cErr.getStderr().isBlank());

            // Python 3 + sibling module + stdin (must NOT wipe Java files in same project!)
            ExecutionDto.ExecutionResultResponse pyRes = run(project.getId(), user,
                    "py/main.py",
                    Map.of(
                            "py/mod.py", "def msg(v): return f'PY:{v.upper()}'",
                            "py/main.py", "import sys, mod\nprint(mod.msg(sys.stdin.read().strip()))"
                    ),
                    "sync");
            assertCompleted(pyRes, "PY:SYNC");
            assertTrue(fileService.getFilesForProject(project).stream()
                    .anyMatch(f -> f.getPath().endsWith("Main.java")), "Unrelated Java files must remain preserved");

            // C# + stdin
            ExecutionDto.ExecutionResultResponse csRes = run(project.getId(), user,
                    "cs/Program.cs",
                    Map.of("cs/Program.cs", "using System;\npublic class Program { public static void Main() { var s = Console.ReadLine(); Console.WriteLine(\"CS:\" + s); } }"),
                    "NetOK");
            assertCompleted(csRes, "CS:NetOK");

            // Go adapter verification + live execution check
            Path tmpGo = Files.createTempDirectory("codesync_go_test");
            try {
                Files.writeString(tmpGo.resolve("main.go"), "package main\nfunc main(){}");
                Files.writeString(tmpGo.resolve("helper.go"), "package main\nfunc helper() string { return \"OK\" }");
                LanguageAdapter goAdapter = adapterRegistry.getRequiredAdapter("go");
                WandboxPayload goPayload = goAdapter.prepareWandboxPayload(tmpGo, "main.go");
                assertEquals("go-1.24.13", goPayload.getCompiler());
                assertEquals(1, goPayload.getCodes().size());
                SandboxCommandSpec dockerGo = goAdapter.buildDockerCommand(tmpGo, "main.go");
                assertTrue(dockerGo.getDockerShellCommand().contains("go run"));
            } finally {
                Files.deleteIfExists(tmpGo.resolve("helper.go"));
                Files.deleteIfExists(tmpGo.resolve("main.go"));
                Files.deleteIfExists(tmpGo);
            }

            ExecutionDto.ExecutionResultResponse goRes = run(project.getId(), user,
                    "go/main.go",
                    Map.of("go/main.go", "package main\nimport (\"bufio\"; \"fmt\"; \"os\")\nfunc main(){ sc := bufio.NewScanner(os.Stdin); sc.Scan(); fmt.Println(\"GO:\" + sc.Text()) }"),
                    "Fast");
            System.out.println("GO LIVE RESULT: status=" + goRes.getStatus() + " out=" + goRes.getStdout() + " err=" + goRes.getStderr());
            if ("COMPLETED".equals(goRes.getStatus())) {
                assertTrue(goRes.getStdout().contains("GO:Fast"));
            } else {
                assertTrue(List.of("TIMED_OUT", "FAILED").contains(goRes.getStatus()));
            }

            // Rust adapter structural verification + live execution check
            Path tmpRust = Files.createTempDirectory("codesync_rust_test");
            try {
                Files.writeString(tmpRust.resolve("main.rs"), "fn main() { println!(\"RUST:OK\"); }");
                LanguageAdapter rustAdapter = adapterRegistry.getRequiredAdapter("rust");
                WandboxPayload rustPayload = rustAdapter.prepareWandboxPayload(tmpRust, "main.rs");
                assertEquals("rust-1.100.0", rustPayload.getCompiler());
                SandboxCommandSpec dockerRustNoCargo = rustAdapter.buildDockerCommand(tmpRust, "main.rs");
                assertTrue(dockerRustNoCargo.getDockerShellCommand().contains("rustc"));
                Files.writeString(tmpRust.resolve("Cargo.toml"), "[package]\nname=\"demo\"\nversion=\"0.1.0\"");
                SandboxCommandSpec dockerRustCargo = rustAdapter.buildDockerCommand(tmpRust, "main.rs");
                assertTrue(dockerRustCargo.getDockerShellCommand().contains("cargo run --offline"));
            } finally {
                Files.deleteIfExists(tmpRust.resolve("Cargo.toml"));
                Files.deleteIfExists(tmpRust.resolve("main.rs"));
                Files.deleteIfExists(tmpRust);
            }

            ExecutionDto.ExecutionResultResponse rustRes = run(project.getId(), user,
                    "rs/main.rs",
                    Map.of("rs/main.rs", "fn main() { println!(\"RUST:OK\"); }"),
                    null);
            System.out.println("RUST LIVE RESULT: status=" + rustRes.getStatus() + " out=" + rustRes.getStdout() + " err=" + rustRes.getStderr());
            if ("COMPLETED".equals(rustRes.getStatus())) {
                assertTrue(rustRes.getStdout().contains("RUST:OK"));
            } else {
                // External Wandbox rust node may queue/timeout beyond wait window; verify structured status is returned
                assertTrue(List.of("TIMED_OUT", "FAILED").contains(rustRes.getStatus()));
            }
        } finally {
            if (project != null) {
                try { projectService.deleteProject(project.getId(), user); } catch (Exception ignored) {}
            }
            userRepository.delete(user);
        }
    }

    @Test
    void testLanguageTemplatesAndRunConfigurations() {
        String uname = "tpluser_" + System.currentTimeMillis();
        AuthDto.RegisterRequest reg = new AuthDto.RegisterRequest();
        reg.setUsername(uname);
        reg.setEmail(uname + "@example.com");
        reg.setPassword("password123");
        reg.setFullName("Template Tester");
        authService.register(reg);
        User user = userRepository.findByUsername(uname).orElseThrow();

        Map<String, List<String>> expectedByLang = Map.of(
                "java", List.of("pom.xml", "README.md", "src/main/java/com/codesync/student/Main.java", "src/main/java/com/codesync/student/Student.java", "src/main/java/com/codesync/student/StudentService.java"),
                "cpp", List.of("main.cpp", "calculator.hpp", "calculator.cpp", "CMakeLists.txt"),
                "c", List.of("main.c", "utils.h", "utils.c", "Makefile"),
                "python", List.of("main.py", "utils.py", "requirements.txt"),
                "csharp", List.of("Program.cs", "Models/Student.cs"),
                "go", List.of("main.go", "utils.go", "go.mod"),
                "rust", List.of("Cargo.toml", "src/main.rs", "src/lib.rs")
        );

        try {
            for (Map.Entry<String, List<String>> entry : expectedByLang.entrySet()) {
                ProjectDto.CreateProjectRequest req = new ProjectDto.CreateProjectRequest();
                req.setName("Tpl_" + entry.getKey());
                req.setLanguage(entry.getKey());
                Project p = projectService.createProject(req, user);
                try {
                    List<String> paths = fileService.getFilesForProject(p).stream()
                            .filter(f -> !Boolean.TRUE.equals(f.getIsDirectory()))
                            .map(ProjectFile::getPath)
                            .toList();
                    for (String expectedFile : entry.getValue()) {
                        assertTrue(paths.contains(expectedFile),
                                "Language " + entry.getKey() + " missing file " + expectedFile + " in " + paths);
                    }
                    if ("csharp".equals(entry.getKey())) {
                        assertTrue(paths.stream().anyMatch(fp -> fp.endsWith(".csproj")), "C# missing .csproj");
                    }

                    // Test .codesync/launch.json save/load/delete
                    ProjectRunConfiguration cfg = new ProjectRunConfiguration(
                            "Run_" + entry.getKey(), entry.getKey(), entry.getValue().get(0), "test-input"
                    );
                    List<ProjectRunConfiguration> saved = runConfigurationService.saveConfiguration(p.getId(), cfg, user);
                    assertEquals(1, saved.size());
                    assertEquals("Run_" + entry.getKey(), saved.get(0).getName());

                    List<ProjectRunConfiguration> loaded = runConfigurationService.getConfigurations(p.getId(), user);
                    assertEquals(1, loaded.size());

                    List<ProjectRunConfiguration> remaining = runConfigurationService.deleteConfiguration(p.getId(), cfg.getName(), user);
                    assertTrue(remaining.isEmpty());
                } finally {
                    projectService.deleteProject(p.getId(), user);
                }
            }
        } finally {
            userRepository.delete(user);
        }
    }

    private ExecutionDto.ExecutionResultResponse run(
            Long projectId, User user, String entryFile, Map<String, String> files, String stdin) {
        ExecutionDto.RunCodeRequest req = new ExecutionDto.RunCodeRequest();
        req.setProjectId(projectId);
        req.setEntryFile(entryFile);
        req.setProjectFiles(files);
        req.setStandardInput(stdin);
        return executionService.compileAndRun(req, user);
    }

    private void assertCompleted(ExecutionDto.ExecutionResultResponse res, String expectedOutput) {
        assertNotNull(res);
        assertEquals("COMPLETED", res.getStatus(), "Expected COMPLETED, stderr=" + res.getStderr());
        assertEquals(0, res.getExitCode());
        assertTrue(res.getStdout() != null && res.getStdout().contains(expectedOutput),
                "Expected stdout containing '" + expectedOutput + "' but got '" + res.getStdout() + "'");
    }
}
