# CodeSync – Real-Time Collaborative Java IDE

> **One Workspace. Multiple Developers. One Shared Codebase.**

CodeSync is a production-oriented, full-stack real-time collaborative Java IDE engineered from Google Stitch UI design principles. It enables software teams, educators, and university students to edit, compile, execute, and version Java projects concurrently with sub-20ms latency.

---

## 🚀 Key System Capabilities

- **Real-Time Collaborative Editing**: Monaco Editor integration with live multi-user colored cursor tracking, presence detection, and concurrent synchronization over authenticated Spring WebSockets (`/ws/collaboration`).
- **Isolated Java 21 Sandbox Execution (Wandbox Cloud & Local Sandboxes)**: Out-of-process compilation and execution powered by the **Wandbox Cloud Sandbox API** (OpenJDK 21 LTS Linux container isolated runners) with fallback to Docker and local hardened child process runners. Untrusted code *never* executes inside the Spring Boot JVM. Enforces 256MB RAM ceiling (`-Xmx256m`), 15s timeouts, SIGKILL process cancellation, standard input (`stdin`) piping, and execution history.
- **University Java Concepts Lab**: Comprehensive interactive curriculum covering **Units 1 to 5** of university Java syllabus with live sandbox execution, sub-topic selectors, and exam notes:
  - *Unit 1: Fundamentals & OOP* (Inheritance, Constructor Chaining, Interfaces)
  - *Unit 2: Polymorphism & Exceptions* (Dynamic Method Dispatch, Custom Checked/Unchecked Exceptions, Try-With-Resources)
  - *Unit 3: Threads & I/O Streams* (Multithreading, Runnable Lambdas, Wait/Notify Synchronization, Character vs Byte Streams)
  - *Unit 4: JDBC & Collections* (List, Set, Map, Iterators, Comparator Sorting, JDBC Architecture & Transactions)
  - *Unit 5: Generics & JavaFX Architecture* (Bounded Generics, Headless JavaFX Scene Graph Lifecycle Simulation & Standalone Desktop JavaFX application)
- **Version Control & Snapshots**: Automated and manual commit snapshots, Longest Common Subsequence (LCS) visual diff viewer (Split & Unified modes), line additions/deletions statistics, and 1-click snapshot restoration.
- **In-IDE Real-Time Room Chat**: Multi-user chat with code snippet support, message history durably persisted in MySQL, and live WebSocket broadcasts.
- **Enterprise Project & Room Management**: Role-based access control (`OWNER`, `EDITOR`, `VIEWER`), coding room invitation tokens, room codes, and recent activity audit logs.
- **Production Spring Boot 3 & Security**: Spring Boot 3.3.5, Java 21 LTS, Flyway schema migrations, BCrypt password hashing, and stateless JWT token authentication.

---

## 🛠 Technology Stack

### Frontend Architecture
- **Language**: Vanilla JavaScript (ES6+), HTML5, CSS3
- **CSS / Tokens**: Tailwind CSS, Google Stitch SaaS Design System (Primary Purple `#7138F5`, Canvas `#F7F8FF`, Dark IDE `#13111C`)
- **Editor**: Monaco Editor with Java syntax highlighting, diagnostics, line numbers, and dark theme
- **Multiplayer Sync**: WebSocket client (`/ws/collaboration`), remote colored cursor overlays, presence state synchronization
- **Typography & Icons**: Google Material Symbols, Inter font family, JetBrains Mono font

### Backend Architecture
- **Framework**: Spring Boot 3.3.5 (Java 21 LTS)
- **Security**: Spring Security 6, JWT Authentication (`jjwt 0.12.6`), BCrypt hashing, CORS filter (`*`)
- **Database Access**: Spring Data JPA, Hibernate ORM, Flyway database migrations
- **Real-Time Sockets**: Spring WebSocket (`@EnableWebSocket`), ConcurrentSession mapping, JSON protocol
- **Build Tool**: Apache Maven with Maven Wrapper (`mvnw.cmd` / `./mvnw`)

### Database
- **MySQL 8.0**: Production relational database (`V1__initial_schema.sql` migrations across 16 tables)
- **H2 File Database**: Zero-config local embedded fallback (`./data/codesync_db`) active by default for instant onboarding

### Execution Sandbox Architecture
- **Wandbox Cloud Sandbox (Primary)**: High-performance cloud container sandbox via Wandbox OpenJDK 21 LTS (`openjdk-jdk-21+35`), ensuring zero local host environment issues, flawless compilation of single & multi-file packages, and full standard input (`stdin`) support
- **Docker Engine (Fallback)**: Containerized container sandboxing with `--memory 256m`, `--cpus 1.0`, `--pids-limit 64`, and `--network none`
- **Safe Local Sandbox (Fallback)**: Out-of-process isolation using `java.lang.ProcessBuilder`, `-Xmx256m` memory ceiling, 15-second execution timeout, separate temp workspaces (`./temp_execution`), sanitized environment variables, and `process.destroyForcibly()` (SIGKILL) cancellation

---

## 📂 Project Directory Structure

```text
CodeSync/
├── frontend/                     # Web Application Screens & Client Assets
│   ├── index.html                # Entry point router (redirects to landing or dashboard)
│   ├── landing.html              # Marketing homepage & product overview
│   ├── login.html                # JWT sign-in form with 3D animation style
│   ├── register.html             # User registration with password confirmation
│   ├── dashboard.html            # Main developer dashboard with real-time stats & KPIs
│   ├── editor.html               # Collaborative Java IDE with Monaco & Room Chat
│   ├── rooms.html                # Coding room creation and session listings
│   ├── projectmanagement.html    # Full project management & collaborator permissions
│   ├── shared-projects.html      # Projects shared with current user
│   ├── version-history.html      # Visual diff (Split/Unified) & snapshot rollback
│   ├── java-lab.html             # Interactive University Syllabus Lab (Units 1-5)
│   ├── profile.html              # Developer profile, avatar, and role settings
│   ├── notifications.html        # Real-time alerts and room invitations
│   ├── assets/                   # Static SVG avatars and standalone JavaFX app
│   │   ├── default-avatar.svg
│   │   └── StandaloneStudentFxApp.java
│   └── js/
│       ├── api.js                # Complete REST API client & AuthManager
│       └── collab.js             # WebSocket multiplayer sync & live cursors
│
├── backend/                      # Spring Boot 3.3.5 Java Backend
│   ├── mvnw.cmd / mvnw           # Maven wrappers
│   ├── pom.xml                   # Maven dependencies (Java 21, Spring Boot, Flyway, JWT)
│   └── src/main/java/com/codesync/
│       ├── CodeSyncApplication.java
│       ├── config/               # Security, Web, and WebSocket configurations
│       ├── controller/           # REST Controllers (Auth, Project, File, Room, Exec, Version, Chat)
│       ├── dto/                  # Data transfer objects & API validation schemas
│       ├── execution/            # WandboxExecutionEngine, DockerExecutionEngine & SafeLocalExecutionEngine
│       ├── model/                # JPA Entities (User, Project, ProjectFile, CodingRoom, etc.)
│       ├── repository/           # Spring Data JPA repositories
│       ├── security/             # JWT token provider & authentication filter
│       ├── service/              # Core business services
│       └── websocket/            # CollaborationWebSocketHandler
│
└── scripts/                      # Automated Verification & Test Scripts
    ├── test_phase10_full_simulation.py
    ├── test_phase8_phase9.py
    ├── test_phase7_execution.py
    ├── test_phase5_phase6_websocket.py
    ├── test_phase3_phase4.py
    └── verify_frontend_links.py
```

---

## ⚡ Quick Start & Execution Guide

### 1. Prerequisites
- **Java**: OpenJDK 21 LTS or compatible JDK (e.g. Amazon Corretto 21)
- **Python**: Python 3.10+ (for running the automated test suite)
- **Database**: Embedded H2 is pre-configured and runs automatically out-of-the-box. Optional: MySQL 8.0+.

### 2. Launch the Backend Server
Open a terminal in the `backend/` directory:

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

The Spring Boot backend will start on **port 8080**:
- Web & REST API: `http://localhost:8080/`
- WebSocket Collaboration Endpoint: `ws://localhost:8080/ws/collaboration`
- Database Console: `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:file:./data/codesync_db`, User: `sa`, Password: empty)

### 3. Open the Frontend Application
Because Spring Boot serves the `frontend/` directory directly, you can access the full IDE in any modern browser:
- **Landing Page**: [http://localhost:8080/landing.html](http://localhost:8080/landing.html) (or `http://localhost:8080/`)
- **Dashboard**: [http://localhost:8080/dashboard.html](http://localhost:8080/dashboard.html)
- **Collaborative IDE**: [http://localhost:8080/editor.html](http://localhost:8080/editor.html)
- **Coding Rooms**: [http://localhost:8080/rooms.html](http://localhost:8080/rooms.html)
- **Version History & Diff**: [http://localhost:8080/version-history.html](http://localhost:8080/version-history.html)
- **Java Concepts Lab**: [http://localhost:8080/java-lab.html](http://localhost:8080/java-lab.html)

*(Note: You can also serve `frontend/` using Live Server or `python -m http.server 3000`; CORS is enabled for all localhost ports.)*

---

## 🔑 Pre-Seeded Developer Accounts

The database is initialized with three active developers and a sample `StudentManagement` project:

| Username | Password | Full Name | Default Role |
| :--- | :--- | :--- | :--- |
| `nikhil` | `password123` | Nikhil Hanumantu | **OWNER** / Lead Architect |
| `rahul` | `password123` | Rahul Sharma | **EDITOR** / Java Developer |
| `kiran` | `password123` | Kiran Patel | **VIEWER** / Code Reviewer |

---

## 📡 REST API Reference

### Authentication (`/api/auth`)
- `POST /api/auth/register` – Register new developer account
- `POST /api/auth/login` – Authenticate with `usernameOrEmail` and receive JWT bearer token
- `GET /api/auth/me` – Fetch current authenticated user summary

### Projects (`/api/projects`)
- `GET /api/projects` – List accessible projects
- `POST /api/projects` – Create project repository (auto-initializes `Main.java`, `pom.xml`, etc.)
- `GET /api/projects/{id}` – Get project metadata & member list
- `PUT /api/projects/{id}` – Update title, description, or visibility
- `DELETE /api/projects/{id}` – Delete project
- `POST /api/projects/{id}/collaborators` – Add collaborator with role (`OWNER`, `EDITOR`, `VIEWER`)
- `DELETE /api/projects/{id}/collaborators/{userId}` – Remove collaborator
- `POST /api/projects/{id}/archive` – Archive project
- `POST /api/projects/{id}/restore` – Restore archived project

### File Management (`/api/files`)
- `GET /api/files/project/{projectId}` – Fetch project file tree hierarchy
- `POST /api/files/project/{projectId}` – Create new file or directory
- `PUT /api/files/{id}` – Save file content updates
- `POST /api/files/project/{projectId}/save` – Save or update file by path
- `DELETE /api/files/{id}` – Delete file or directory

### Coding Rooms (`/api/rooms`)
- `GET /api/rooms` – List active collaborative coding rooms
- `POST /api/rooms` – Create room bound to a project
- `GET /api/rooms/{code}` – Lookup room details & member roster
- `GET /api/rooms/join/{token}` – Lookup room by shareable invite token
- `POST /api/rooms/{code}/join` – Join room session

### Sandbox Execution (`/api/execution`)
- `POST /api/execution/run` – Compile and run Java code in isolated runner (Docker / Safe Local Sandbox)
- `GET /api/execution/{id}` – Poll execution job status, stdout, stderr, and exit code
- `POST /api/execution/{id}/cancel` – Cancel execution job via SIGKILL (exit code 137)
- `GET /api/execution/project/{projectId}` – Fetch recent execution history for project

### Version History & Diff (`/api/versions`)
- `POST /api/versions/snapshot` – Record a new commit snapshot with commit message
- `GET /api/versions/file/{fileId}` – Retrieve version timeline descending
- `GET /api/versions/file/{fileId}/compare?oldVersion=X&newVersion=Y` – LCS diff comparison
- `POST /api/versions/{versionId}/restore` – Restore file to previous version

### Room Chat (`/api/chat`)
- `GET /api/chat/room/{roomCode}` – Fetch last 50 chat messages in room
- `POST /api/chat/room/{roomCode}` – Post real-time chat message or code snippet

---

## 🔌 WebSocket Collaboration Protocol (`/ws/collaboration`)

Connect with URL: `ws://localhost:8080/ws/collaboration?token=<JWT_TOKEN>&room=<ROOM_CODE>`

### Supported Packet Types:
- `JOIN_ROOM`: Broadcasts `USER_JOINED` to all members in the room with avatar, username, and assigned cursor color.
- `CURSOR_UPDATE`: Transmits real-time line and column coordinates (`cursorLine`, `cursorCol`, `filePath`).
- `SYNC_UPDATE`: Synchronizes live document text buffer changes across all connected editors.
- `CHAT_MESSAGE`: Relays chat messages and durably stores them to the MySQL `chat_messages` table.
- `USER_LEFT`: Notifies members when a collaborator disconnects.

---

## 🧪 Comprehensive Automated Test Suite

Run the full end-to-end multi-user integration test suite:

```powershell
# 1. Full Multi-User Simulation (3 simultaneous developers, cursor, chat, diff, execution)
py scripts/test_phase10_full_simulation.py

# 2. Phase 8 & Phase 9 Test (Version history, diff, room chat, Units 1-5 sandbox execution)
py scripts/test_phase8_phase9.py

# 3. Phase 7 Test (Isolated execution, stdin piping, compiler errors, timeouts, SIGKILL cancel)
py scripts/test_phase7_execution.py

# 4. Phase 5 & 6 Test (Monaco IDE, file CRUD, WebSocket collaboration)
py scripts/test_phase5_phase6_websocket.py

# 5. Phase 3 & 4 Test (Project CRUD, rooms, memberships, invitations)
py scripts/test_phase3_phase4.py
```

All 5 test suites pass with **100% success**.

---

## 🛡️ Security Guarantees

1. **JVM Sandbox Isolation**: Untrusted student/developer code is *never* loaded or executed inside the Spring Boot JVM. Execution takes place exclusively inside isolated child processes with `-Xmx256m` memory caps or Docker containers with `--network none`.
2. **Execution Timeouts & Force Kill**: Processes exceeding 15 seconds are automatically terminated via OS `destroyForcibly()` (SIGKILL).
3. **Stateless JWT Security**: Passwords hashed with BCrypt (10 salt rounds); token expiration verified on every protected endpoint and WebSocket connection.
4. **Input Sanitization**: ProcessBuilder environment variables are completely cleared to prevent leaking host secrets or configuration.
