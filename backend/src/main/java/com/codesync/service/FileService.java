package com.codesync.service;

import com.codesync.dto.FileDto;
import com.codesync.model.Project;
import com.codesync.model.ProjectFile;
import com.codesync.repository.ProjectFileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
public class FileService {

    private final ProjectFileRepository fileRepository;

    public FileService(ProjectFileRepository fileRepository) {
        this.fileRepository = fileRepository;
    }

    @Transactional
    public List<ProjectFile> getFilesForProject(Project project) {
        List<ProjectFile> files = fileRepository.findByProjectOrderByIsDirectoryDescPathAsc(project);
        if (files.isEmpty()) {
            initializeStandardJavaProject(project);
            files = fileRepository.findByProjectOrderByIsDirectoryDescPathAsc(project);
        }
        return files;
    }

    @Transactional(readOnly = true)
    public ProjectFile getFileByPath(Project project, String path) {
        return fileRepository.findByProjectAndPath(project, path)
                .orElseThrow(() -> new NoSuchElementException("File not found at path: " + path));
    }

    @Transactional(readOnly = true)
    public ProjectFile getFileById(Long id) {
        return fileRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("File not found with id: " + id));
    }

    @Transactional
    public ProjectFile saveOrUpdateFile(Project project, String path, String content) {
        Optional<ProjectFile> existing = fileRepository.findByProjectAndPath(project, path);
        if (existing.isPresent()) {
            ProjectFile file = existing.get();
            file.setContent(content);
            file.setSizeBytes((long) (content != null ? content.getBytes().length : 0));
            return fileRepository.save(file);
        } else {
            String fileName = path.contains("/") ? path.substring(path.lastIndexOf('/') + 1) : path;
            String lang = determineLanguage(fileName);
            ProjectFile newFile = new ProjectFile(project, fileName, path, false, content, lang);
            newFile.setSizeBytes((long) (content != null ? content.getBytes().length : 0));
            return fileRepository.save(newFile);
        }
    }

    @Transactional
    public ProjectFile renameFile(Project project, String oldPath, String newPath) {
        ProjectFile file = fileRepository.findByProjectAndPath(project, oldPath)
                .orElseThrow(() -> new NoSuchElementException("File not found at path: " + oldPath));
        if (fileRepository.existsByProjectAndPath(project, newPath)) {
            throw new IllegalArgumentException("File or folder already exists at: " + newPath);
        }
        String newName = newPath.contains("/") ? newPath.substring(newPath.lastIndexOf('/') + 1) : newPath;
        file.setName(newName);
        file.setPath(newPath);
        file.setLanguage(determineLanguage(newName));
        ProjectFile saved = fileRepository.save(file);

        // Also rename child paths if this is a directory
        List<ProjectFile> all = fileRepository.findByProject(project);
        for (ProjectFile child : all) {
            if (!child.getId().equals(file.getId()) && child.getPath().startsWith(oldPath + "/")) {
                String subPath = child.getPath().substring(oldPath.length());
                String childNewPath = newPath + subPath;
                String childNewName = childNewPath.contains("/") ?
                        childNewPath.substring(childNewPath.lastIndexOf('/') + 1) : childNewPath;
                child.setPath(childNewPath);
                child.setName(childNewName);
                fileRepository.save(child);
            }
        }
        return saved;
    }

    @Transactional
    public ProjectFile createFile(Project project, FileDto.CreateFileRequest request) {
        if (fileRepository.existsByProjectAndPath(project, request.getPath())) {
            throw new IllegalArgumentException("File or folder already exists at path: " + request.getPath());
        }
        String fileName = request.getName();
        if (fileName == null || fileName.isBlank()) {
            fileName = request.getPath().contains("/") ? 
                    request.getPath().substring(request.getPath().lastIndexOf('/') + 1) : request.getPath();
        }
        String lang = request.getLanguage();
        if (lang == null || lang.isBlank()) {
            lang = determineLanguage(fileName);
        }

        ProjectFile file = new ProjectFile(
                project,
                fileName,
                request.getPath(),
                request.getIsDirectory(),
                request.getContent(),
                lang
        );
        return fileRepository.save(file);
    }

    @Transactional
    public void deleteFile(Project project, String path) {
        List<ProjectFile> all = fileRepository.findByProject(project);
        for (ProjectFile f : all) {
            if (f.getPath().equals(path) || f.getPath().startsWith(path + "/")) {
                fileRepository.delete(f);
            }
        }
    }

    @Transactional
    public List<FileDto.FileNode> getFileTree(Project project) {
        List<ProjectFile> files = getFilesForProject(project);
        Map<String, FileDto.FileNode> nodeMap = new LinkedHashMap<>();

        // Root virtual containers
        for (ProjectFile f : files) {
            String[] parts = f.getPath().split("/");
            StringBuilder curPath = new StringBuilder();
            for (int i = 0; i < parts.length; i++) {
                String part = parts[i];
                boolean isLast = (i == parts.length - 1);
                if (curPath.length() > 0) curPath.append("/");
                curPath.append(part);
                String pathStr = curPath.toString();

                if (!nodeMap.containsKey(pathStr)) {
                    boolean isDir = !isLast || Boolean.TRUE.equals(f.getIsDirectory());
                    String lang = isDir ? null : f.getLanguage();
                    FileDto.FileNode node = new FileDto.FileNode(part, pathStr, isDir, lang, new ArrayList<>());
                    nodeMap.put(pathStr, node);
                }
            }
        }

        List<FileDto.FileNode> roots = new ArrayList<>();
        for (Map.Entry<String, FileDto.FileNode> entry : nodeMap.entrySet()) {
            String path = entry.getKey();
            FileDto.FileNode node = entry.getValue();
            if (!path.contains("/")) {
                roots.add(node);
            } else {
                String parentPath = path.substring(0, path.lastIndexOf('/'));
                FileDto.FileNode parentNode = nodeMap.get(parentPath);
                if (parentNode != null && !parentNode.getChildren().contains(node)) {
                    parentNode.getChildren().add(node);
                }
            }
        }
        return roots;
    }

    @Transactional
    public void initializeStandardJavaProject(Project project) {
        // Create directory structure and starter Java files
        saveOrUpdateFile(project, "pom.xml", """
            <?xml version="1.0" encoding="UTF-8"?>
            <project xmlns="http://maven.apache.org/POM/4.0.0"
                     xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                     xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
                <modelVersion>4.0.0</modelVersion>
                <groupId>com.codesync.student</groupId>
                <artifactId>StudentManagement</artifactId>
                <version>1.0.0</version>
                <properties>
                    <maven.compiler.source>21</maven.compiler.source>
                    <maven.compiler.target>21</maven.compiler.target>
                    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
                </properties>
            </project>
            """);

        saveOrUpdateFile(project, "README.md", """
            # StudentManagement – CodeSync Java Project
            
            A real-time collaborative Java 21 project built on CodeSync IDE.
            
            ## Features
            - Java 21 Object-Oriented design
            - Student Record Management system
            - Live multi-user collaboration & code compilation
            """);

        saveOrUpdateFile(project, "src/main/java/com/codesync/student/Main.java", """
            package com.codesync.student;

            import java.util.List;

            public class Main {
                public static void main(String[] args) {
                    System.out.println("==========================================");
                    System.out.println(" Welcome to CodeSync Collaborative Java IDE");
                    System.out.println(" Project: StudentManagement (Java 21 LTS)");
                    System.out.println("==========================================\\n");

                    StudentService service = new StudentService();
                    service.addStudent(new Student(101, "Nikhil Hanumantu", "Computer Science", 3.92));
                    service.addStudent(new Student(102, "Rahul Sharma", "Information Technology", 3.85));
                    service.addStudent(new Student(103, "Kiran Patel", "Software Engineering", 3.96));

                    List<Student> students = service.getAllStudents();
                    System.out.println("Enrolled Students (" + students.size() + "):");
                    for (Student s : students) {
                        System.out.println("  • [" + s.getId() + "] " + s.getName() + " | Dept: " + s.getDepartment() + " | GPA: " + s.getGpa());
                    }

                    System.out.println("\\nTop Performing Student: " + service.getTopStudent().getName());
                    System.out.println("\\nCompilation & Execution Successful!");
                }
            }
            """);

        saveOrUpdateFile(project, "src/main/java/com/codesync/student/Student.java", """
            package com.codesync.student;

            public class Student {
                private int id;
                private String name;
                private String department;
                private double gpa;

                public Student(int id, String name, String department, double gpa) {
                    this.id = id;
                    this.name = name;
                    this.department = department;
                    this.gpa = gpa;
                }

                public int getId() { return id; }
                public String getName() { return name; }
                public String getDepartment() { return department; }
                public double getGpa() { return gpa; }

                @Override
                public String toString() {
                    return "Student{id=" + id + ", name='" + name + "', dept='" + department + "', gpa=" + gpa + "}";
                }
            }
            """);

        saveOrUpdateFile(project, "src/main/java/com/codesync/student/StudentService.java", """
            package com.codesync.student;

            import java.util.ArrayList;
            import java.util.Comparator;
            import java.util.List;

            public class StudentService {
                private final List<Student> students = new ArrayList<>();

                public void addStudent(Student s) {
                    students.add(s);
                }

                public List<Student> getAllStudents() {
                    return new ArrayList<>(students);
                }

                public Student getTopStudent() {
                    return students.stream()
                            .max(Comparator.comparingDouble(Student::getGpa))
                            .orElse(null);
                }
            }
            """);
    }

    private String determineLanguage(String fileName) {
        if (fileName.endsWith(".java")) return "java";
        if (fileName.endsWith(".xml")) return "xml";
        if (fileName.endsWith(".json")) return "json";
        if (fileName.endsWith(".md")) return "markdown";
        if (fileName.endsWith(".html")) return "html";
        if (fileName.endsWith(".css")) return "css";
        if (fileName.endsWith(".js")) return "javascript";
        return "plaintext";
    }
}
