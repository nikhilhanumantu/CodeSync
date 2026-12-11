package com.codesync.service;

import com.codesync.dto.FileDto;
import com.codesync.language.LanguageRegistry;
import com.codesync.model.Project;
import com.codesync.model.ProjectFile;
import com.codesync.repository.ProjectFileRepository;
import com.codesync.util.MongoDocUtils;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class FileService {

    private final ProjectFileRepository fileRepository;
    private final LanguageRegistry languageRegistry;
    private final MongoTemplate mongoTemplate;

    public FileService(ProjectFileRepository fileRepository,
                       LanguageRegistry languageRegistry,
                       MongoTemplate mongoTemplate) {
        this.fileRepository = fileRepository;
        this.languageRegistry = languageRegistry;
        this.mongoTemplate = mongoTemplate;
    }

    public List<ProjectFile> getFilesForProject(Project project) {
        List<ProjectFile> files = fetchProjectFilesRaw(project);
        if (files.isEmpty()) {
            initializeStandardJavaProject(project);
            files = fetchProjectFilesRaw(project);
        }
        return files;
    }

    public Set<String> getFilePathsForProject(Project project) {
        if (project == null || project.getId() == null) {
            return Set.of();
        }
        Query q = new Query(Criteria.where("project").is(project.getId()));
        q.fields().include("path");
        Set<String> paths = new LinkedHashSet<>();
        for (Document doc : mongoTemplate.find(q, Document.class, "project_files")) {
            String p = doc.getString("path");
            if (p != null) {
                paths.add(p);
            }
        }
        return paths;
    }

    private List<ProjectFile> fetchProjectFilesRaw(Project project) {
        if (project == null || project.getId() == null) {
            return List.of();
        }
        Query q = new Query(Criteria.where("project").is(project.getId()))
                .with(Sort.by(Sort.Order.desc("is_directory"), Sort.Order.asc("path")));
        List<Document> docs = mongoTemplate.find(q, Document.class, "project_files");
        if (docs.isEmpty()) {
            return List.of();
        }
        List<ProjectFile> files = new ArrayList<>(docs.size());
        for (Document doc : docs) {
            ProjectFile pf = new ProjectFile();
            pf.setId(MongoDocUtils.toLong(doc.get("_id")));
            pf.setProject(project);
            pf.setName(doc.getString("name"));
            pf.setPath(doc.getString("path"));
            pf.setIsDirectory(MongoDocUtils.toBoolean(doc.get("is_directory"), false));
            pf.setContent(doc.getString("content") != null ? doc.getString("content") : "");
            pf.setLanguage(doc.getString("language") != null ? doc.getString("language") : "java");
            Long size = MongoDocUtils.toLong(doc.get("size_bytes"));
            pf.setSizeBytes(size != null ? size : 0L);
            pf.setCreatedAt(MongoDocUtils.toLocalDateTime(doc.get("created_at")));
            pf.setUpdatedAt(MongoDocUtils.toLocalDateTime(doc.get("updated_at")));
            files.add(pf);
        }
        return files;
    }

    public ProjectFile getFileByPath(Project project, String path) {
        return fileRepository.findByProjectAndPath(project, path)
                .orElseThrow(() -> new NoSuchElementException("File not found at path: " + path));
    }

    public ProjectFile getFileById(Long id) {
        return fileRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("File not found with id: " + id));
    }

    public ProjectFile saveFile(ProjectFile file) {
        return fileRepository.save(file);
    }

    public ProjectFile saveOrUpdateFile(Project project, String path, String content) {
        String cleanPath = validateRelativePath(path);
        Optional<ProjectFile> existing = fileRepository.findByProjectAndPath(project, cleanPath);
        if (existing.isPresent()) {
            ProjectFile file = existing.get();
            file.setContent(content);
            file.setSizeBytes((long) (content != null ? content.getBytes().length : 0));
            return fileRepository.save(file);
        } else {
            String fileName = cleanPath.contains("/") ? cleanPath.substring(cleanPath.lastIndexOf('/') + 1) : cleanPath;
            String lang = determineLanguage(fileName);
            ProjectFile newFile = new ProjectFile(project, fileName, cleanPath, false, content, lang);
            newFile.setSizeBytes((long) (content != null ? content.getBytes().length : 0));
            return fileRepository.save(newFile);
        }
    }

    public ProjectFile renameFile(Project project, String oldPath, String newPath) {
        String cleanOldPath = validateRelativePath(oldPath);
        String cleanNewPath = validateRelativePath(newPath);
        ProjectFile file = fileRepository.findByProjectAndPath(project, cleanOldPath)
                .orElseThrow(() -> new NoSuchElementException("File not found at path: " + cleanOldPath));
        if (fileRepository.existsByProjectAndPath(project, cleanNewPath)) {
            throw new IllegalArgumentException("File or folder already exists at: " + cleanNewPath);
        }
        String newName = cleanNewPath.contains("/") ? cleanNewPath.substring(cleanNewPath.lastIndexOf('/') + 1) : cleanNewPath;
        file.setName(newName);
        file.setPath(cleanNewPath);
        file.setLanguage(determineLanguage(newName));
        ProjectFile saved = fileRepository.save(file);

        // Also rename child paths if this is a directory
        List<ProjectFile> all = fileRepository.findByProject(project);
        for (ProjectFile child : all) {
            if (!child.getId().equals(file.getId()) && child.getPath().startsWith(cleanOldPath + "/")) {
                String subPath = child.getPath().substring(cleanOldPath.length());
                String childNewPath = cleanNewPath + subPath;
                String childNewName = childNewPath.contains("/") ?
                        childNewPath.substring(childNewPath.lastIndexOf('/') + 1) : childNewPath;
                child.setPath(childNewPath);
                child.setName(childNewName);
                fileRepository.save(child);
            }
        }
        return saved;
    }

    public ProjectFile createFile(Project project, FileDto.CreateFileRequest request) {
        String cleanPath = validateRelativePath(request.getPath());
        request.setPath(cleanPath);
        if (fileRepository.existsByProjectAndPath(project, cleanPath)) {
            throw new IllegalArgumentException("File or folder already exists at path: " + cleanPath);
        }
        String fileName = request.getName();
        if (fileName == null || fileName.isBlank()) {
            fileName = cleanPath.contains("/") ?
                    cleanPath.substring(cleanPath.lastIndexOf('/') + 1) : cleanPath;
        }
        String lang = request.getLanguage();
        if (lang == null || lang.isBlank()) {
            lang = determineLanguage(fileName);
        }

        ProjectFile file = new ProjectFile(
                project,
                fileName,
                cleanPath,
                request.getIsDirectory(),
                request.getContent(),
                lang
        );
        return fileRepository.save(file);
    }

    public void deleteFile(Project project, String path) {
        String cleanPath = validateRelativePath(path);
        List<ProjectFile> all = fileRepository.findByProject(project);
        for (ProjectFile f : all) {
            if (f.getPath().equals(cleanPath) || f.getPath().startsWith(cleanPath + "/")) {
                fileRepository.delete(f);
            }
        }
    }

    /**
     * Normalizes and validates a project-relative POSIX file path, blocking traversal or OS-specific prefixes.
     */
    public String validateRelativePath(String path) {
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("File path cannot be blank");
        }
        if (path.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("File path contains illegal null byte");
        }
        String trimmed = path.trim();
        if (trimmed.contains("\\")) {
            throw new IllegalArgumentException("Backslashes are not allowed in project paths: " + path);
        }
        if (trimmed.length() >= 2 && Character.isLetter(trimmed.charAt(0)) && trimmed.charAt(1) == ':') {
            throw new IllegalArgumentException("Drive prefixes are not allowed in project paths: " + path);
        }
        if (trimmed.startsWith("/")) {
            throw new IllegalArgumentException("Absolute paths are not allowed: " + path);
        }
        String[] rawSegments = trimmed.split("/", -1);
        List<String> cleanSegments = new ArrayList<>();
        for (String seg : rawSegments) {
            if (seg.isEmpty() || ".".equals(seg) || "..".equals(seg)) {
                throw new IllegalArgumentException("Invalid path segment in project path: " + path);
            }
            cleanSegments.add(seg);
        }
        return String.join("/", cleanSegments);
    }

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

    public void initializeProjectTemplate(Project project, String languageId) {
        String resolved = languageRegistry.findById(languageId).map(d -> d.getId()).orElse("java");
        String safeSlug = sanitizeSlug(project.getName(), "codesync_app");

        switch (resolved) {
            case "cpp" -> {
                saveOrUpdateFile(project, "main.cpp", """
                    #include <iostream>
                    #include "calculator.hpp"

                    int main() {
                        std::cout << "Hello from CodeSync C++20!" << std::endl;
                        std::cout << "2 + 3 = " << codesync::Calculator::add(2, 3) << std::endl;
                        std::cout << "4 * 5 = " << codesync::Calculator::multiply(4, 5) << std::endl;
                        return 0;
                    }
                    """);
                saveOrUpdateFile(project, "calculator.hpp", """
                    #pragma once

                    namespace codesync {
                        struct Calculator {
                            static int add(int a, int b);
                            static int multiply(int a, int b);
                        };
                    }
                    """);
                saveOrUpdateFile(project, "calculator.cpp", """
                    #include "calculator.hpp"

                    namespace codesync {
                        int Calculator::add(int a, int b) {
                            return a + b;
                        }

                        int Calculator::multiply(int a, int b) {
                            return a * b;
                        }
                    }
                    """);
                saveOrUpdateFile(project, "CMakeLists.txt", """
                    cmake_minimum_required(VERSION 3.20)
                    project(%s LANGUAGES CXX)

                    set(CMAKE_CXX_STANDARD 20)
                    set(CMAKE_CXX_STANDARD_REQUIRED ON)

                    add_executable(%s main.cpp calculator.cpp)
                    """.formatted(safeSlug, safeSlug));
            }
            case "c" -> {
                saveOrUpdateFile(project, "main.c", """
                    #include <stdio.h>
                    #include "utils.h"

                    int main(void) {
                        int values[] = {10, 20, 30, 40};
                        print_banner("CodeSync C17 Workspace");
                        printf("Sum = %d\\n", sum_array(values, 4));
                        return 0;
                    }
                    """);
                saveOrUpdateFile(project, "utils.h", """
                    #ifndef UTILS_H
                    #define UTILS_H

                    void print_banner(const char *title);
                    int sum_array(const int *arr, int length);

                    #endif
                    """);
                saveOrUpdateFile(project, "utils.c", """
                    #include <stdio.h>
                    #include "utils.h"

                    void print_banner(const char *title) {
                        printf("Hello from %s!\\n", title);
                    }

                    int sum_array(const int *arr, int length) {
                        int total = 0;
                        for (int i = 0; i < length; i++) {
                            total += arr[i];
                        }
                        return total;
                    }
                    """);
                saveOrUpdateFile(project, "Makefile", """
                    CC = gcc
                    CFLAGS = -std=c17 -O2 -Wall -Wextra

                    all: app

                    app: main.c utils.c utils.h
                    \t$(CC) $(CFLAGS) main.c utils.c -o app

                    clean:
                    \trm -f app
                    """);
            }
            case "python" -> {
                saveOrUpdateFile(project, "main.py", """
                    from utils import format_greeting, summarize_numbers


                    def main():
                        print(format_greeting("CodeSync Python 3"))
                        scores = [92, 88, 95]
                        total, avg = summarize_numbers(scores)
                        print(f"Total: {total}, Average: {avg:.2f}")


                    if __name__ == "__main__":
                        main()
                    """);
                saveOrUpdateFile(project, "utils.py", """
                    def format_greeting(target: str) -> str:
                        return f"Hello from {target}!"


                    def summarize_numbers(values):
                        total = sum(values)
                        avg = total / len(values) if values else 0.0
                        return total, avg
                    """);
                saveOrUpdateFile(project, "requirements.txt", """
                    # Python standard library only (zero external runtime dependencies)
                    """);
            }
            case "csharp" -> {
                saveOrUpdateFile(project, "Program.cs", """
                    using System;
                    using CodeSyncApp.Models;

                    public class Program {
                        public static void Main(string[] args) {
                            var student = new Student(101, "Nikhil", 3.92);
                            Console.WriteLine("Hello from CodeSync C#!");
                            Console.WriteLine(student.Describe());
                        }
                    }
                    """);
                saveOrUpdateFile(project, "Models/Student.cs", """
                    namespace CodeSyncApp.Models {
                        public class Student {
                            public int Id { get; }
                            public string Name { get; }
                            public double Gpa { get; }

                            public Student(int id, string name, double gpa) {
                                Id = id;
                                Name = name;
                                Gpa = gpa;
                            }

                            public string Describe() {
                                return $"Student #{Id}: {Name} (GPA {Gpa:F2})";
                            }
                        }
                    }
                    """);
                saveOrUpdateFile(project, safeSlug + ".csproj", """
                    <Project Sdk="Microsoft.NET.Sdk">
                      <PropertyGroup>
                        <OutputType>Exe</OutputType>
                        <TargetFramework>net8.0</TargetFramework>
                        <ImplicitUsings>disable</ImplicitUsings>
                        <Nullable>enable</Nullable>
                      </PropertyGroup>
                    </Project>
                    """);
            }
            case "go" -> {
                saveOrUpdateFile(project, "main.go", """
                    package main

                    import "fmt"

                    func main() {
                    	fmt.Println(FormatBanner("CodeSync Go"))
                    	fmt.Printf("3 + 7 = %d\\n", AddIntegers(3, 7))
                    }
                    """);
                saveOrUpdateFile(project, "utils.go", """
                    package main

                    import "fmt"

                    func FormatBanner(name string) string {
                    	return fmt.Sprintf("Hello from %s!", name)
                    }

                    func AddIntegers(a int, b int) int {
                    	return a + b
                    }
                    """);
                saveOrUpdateFile(project, "go.mod", """
                    module %s

                    go 1.22
                    """.formatted(safeSlug.toLowerCase(Locale.ROOT)));
            }
            case "rust" -> {
                saveOrUpdateFile(project, "Cargo.toml", """
                    [package]
                    name = "%s"
                    version = "0.1.0"
                    edition = "2021"

                    [dependencies]
                    """.formatted(safeSlug.toLowerCase(Locale.ROOT)));
                saveOrUpdateFile(project, "src/main.rs", """
                    #[path = "lib.rs"]
                    mod helpers;

                    fn main() {
                        println!("{}", helpers::greet("CodeSync Rust"));
                        println!("6 + 8 = {}", helpers::add(6, 8));
                    }
                    """);
                saveOrUpdateFile(project, "src/lib.rs", """
                    pub fn greet(name: &str) -> String {
                        format!("Hello from {}!", name)
                    }

                    pub fn add(a: i32, b: i32) -> i32 {
                        a + b
                    }
                    """);
            }
            default -> initializeStandardJavaProject(project);
        }
    }

    private String sanitizeSlug(String rawName, String fallback) {
        if (rawName == null || rawName.isBlank()) {
            return fallback;
        }
        String cleaned = rawName.trim().replaceAll("[^A-Za-z0-9_-]", "_");
        if (cleaned.isEmpty() || !Character.isLetterOrDigit(cleaned.charAt(0))) {
            cleaned = "app_" + cleaned;
        }
        return cleaned;
    }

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

    public String determineLanguage(String fileName) {
        return languageRegistry.resolveMonacoLanguage(fileName);
    }
}
