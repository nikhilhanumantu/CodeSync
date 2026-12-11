# CodeSync – Real-Time Collaborative Multi-Language Cloud IDE

> **One Workspace. Multiple Developers. Seven Languages.**

CodeSync is a full-stack, real-time collaborative cloud IDE built with Spring Boot 3.3.5, MongoDB, WebSockets, and Monaco Editor. It lets engineering teams and students write, run, diff, and discuss projects across **Java, C++, C, Python, C#, Go, and Rust** with live multi-cursor collaboration, isolated sandbox execution, direct developer messaging, and animated mascot-driven authentication workflows.

---

## Key Capabilities

- **7-Language Polyglot IDE & VS Code-Style Explorer**: Full support for **Java 21**, **C++20**, **C17**, **Python 3**, **C# (.NET)**, **Go**, and **Rust** with per-file `ITextModel` tabs, language-specific PNG file icons, extension-based language auto-detection (including `.h` header disambiguation), and inline VS Code-style file/folder creation inside `editor.html`.
- **Isolated Multi-Sandbox Execution Engine**:
  - **Wandbox Cloud Sandbox (Primary)**: Multi-file compilation and execution across all 7 languages via modular `LanguageAdapter` implementations (`com.codesync.execution.adapter.*`) with `stdin` piping and structured stdout/stderr reporting.
  - **Docker Engine (Fallback)**: Hardened container sandboxing with `--network none`, `--memory 256m`, `--cpus 1.0`, `--pids-limit 64`, non-root execution, and validated entrypoint classes.
  - **Safe Local Sandbox (Fallback)**: Out-of-process execution via `ProcessBuilder` with cleared environment variables, concurrent async stream draining (preventing pipe deadlocks), `-Xmx256m` memory caps, timeout enforcement, and `destroyForcibly()` (`SIGKILL`) cancellation.
  - **Mixed-Language Workspaces & Run Configurations**: Save and select per-workspace run targets in `.codesync/launch.json`, run asynchronously (`/api/execution/run-async`), and abort active jobs via `/api/execution/{id}/cancel`.
- **Real-Time Collaborative Editing**: Incremental Yjs CRDT synchronization (`collab.js`) over authenticated WebSockets (`/ws/collaboration`), sanitized remote cursor styles, live member presence badges, and in-room team chat.
- **Direct Developer Chat (`/chat.html`)**: Real-time 1-on-1 developer messaging by `@username` search, unread message counters, read receipts, code-snippet sharing, and live WebSocket delivery (`/ws/direct-chat`).
- **Animated Authentication & Email OTP Reset**: Custom interactive mascot experience (`login.html`, `register.html`, `forgot-password.html` with `auth-mascot.js`), plus Gmail SMTP HTML OTP verification codes and timestamped password-update security alerts (`EmailService`).
- **Version Control & LCS Line Diff**: Manual & restore commit snapshots, `O(m*n)` Longest Common Subsequence diff comparison (`Split` / `Unified` modes), accurate `+added / -deleted` line counts, and 1-click snapshot restoration (`version-history.html`).
- **Live Workspace Analytics & RBAC**: MongoDB-backed dashboard (`dashboard.html`) displaying real project counts, total files and storage size, per-project language badges, room participant counts, online collaborator metrics, execution pass/fail statistics, and Role-Based Access Control (`OWNER`, `EDITOR`, `VIEWER`).

---

## Technology Stack

### Frontend
- **Core**: Vanilla JavaScript (ES6+), HTML5, CSS3, self-hosted `Inter` / `JetBrains Mono` / `Material Symbols` fonts
- **Styling**: Tailwind CSS + CodeSync Design System (`#7138F5` accent, `#F7F8FF` light dashboard, `#13111C` dark IDE)
- **Editor & CRDT**: Monaco Editor (independent per-file `ITextModel`s & undo stacks) + Yjs incremental state updates
- **Real-Time Transport**: Browser WebSocket clients for `/ws/collaboration` and `/ws/direct-chat`

### Backend & Database
- **Framework**: Spring Boot 3.3.5 (Java 21+)
- **Database**: MongoDB / MongoDB Atlas (`spring-boot-starter-data-mongodb`) with numeric sequence generation (`MongoEntityCallbackConfig` & `DatabaseSequence`)
- **Security**: Spring Security 6, `jjwt 0.12.6` with strict `ACCESS` / `REFRESH` token type separation, BCrypt hashing, path-traversal protection (`resolveSafePath`), and configurable CORS origins
- **Email**: Spring Mail (`spring-boot-starter-mail`) using Google SMTP (`STARTTLS` on port `587`)
- **Build Tool**: Apache Maven + wrapper (`mvnw.cmd` / `./mvnw`)

---

## Project Directory Structure

```text
CodeSync/
├── frontend/                         # Web pages, styles, fonts, and client JS
│   ├── index.html                    # Entry router
│   ├── landing.html                  # Product overview page
│   ├── login.html                    # Animated mascot login page
│   ├── register.html                 # Animated mascot registration page
│   ├── forgot-password.html          # Animated 3-step SMTP OTP password reset
│   ├── dashboard.html                # Real-time workspace analytics & KPIs
│   ├── editor.html                   # 7-language Monaco IDE, Explorer, Run Configs & Room Chat
│   ├── chat.html                     # Direct developer chat by @username
│   ├── projects.html                 # Project creation (7 language templates) & gallery
│   ├── projectmanagement.html        # Project configuration & member RBAC management
│   ├── shared-projects.html          # Shared workspaces view
│   ├── rooms.html                    # Coding room creation, codes & invite links
│   ├── version-history.html          # LCS Split/Unified visual diff & snapshot rollback
│   ├── profile.html                  # Developer profile & account settings
│   ├── notifications.html            # Notifications & workspace invites
│   ├── assets/
│   │   ├── codesync-logo.svg         # Brand logo
│   │   ├── default-avatar.svg        # Default profile avatar
│   │   ├── lang/                     # 7 language icons (java, cpp, c, python, csharp, go, rust)
│   │   └── mascot-*.png              # Auth & OTP mascot artwork frames
│   ├── css/                          # auth-experience.css, auth-tailwind.css, fonts.css
│   ├── fonts/                        # Self-hosted Inter, JetBrains Mono & Material Symbols woff2
│   └── js/                           # api.js (auto-refresh REST client), collab.js, auth-mascot.js
│
├── backend/                          # Spring Boot 3.3.5 Backend
│   ├── pom.xml                       # Dependencies (Spring Web, Security, MongoDB, Mail, WebSocket, JJWT)
│   └── src/
│       ├── main/java/com/codesync/
│       │   ├── CodeSyncApplication.java
│       │   ├── config/               # Security, Web, WebSocket & MongoDB sequence config
│       │   ├── controller/           # Auth, Chat, Dashboard, DirectChat, Execution, File, Language, Notification, Project, Room, Version
│       │   ├── dto/                  # Request/Response DTOs & ProjectRunConfiguration
│       │   ├── exception/            # GlobalExceptionHandler
│       │   ├── execution/            # Wandbox/Docker/Local engines & 7-language adapters
│       │   ├── language/             # LanguageRegistry, LanguageDefinition & LanguageDetector
│       │   ├── model/                # MongoDB documents (User, Project, ProjectFile, DirectMessage, etc.)
│       │   ├── repository/           # Spring Data MongoDB repositories
│       │   ├── security/             # JwtTokenProvider, JwtAuthenticationFilter, CustomUserDetailsService
│       │   ├── service/              # Core services (Execution, Email, DirectChat, Dashboard, Version, etc.)
│       │   └── websocket/            # CollaborationWebSocketHandler & DirectChatWebSocketHandler
│       ├── main/resources/
│       │   ├── application.yml       # Core configuration (loads optional application-secrets.yml)
│       │   └── application-mongodb.yml
│       └── test/java/com/codesync/   # JUnit 5 & MockMvc integration tests
│
├── project_report/                   # Academic project documentation
├── design/                           # Stitch UI reference screens & design notes
└── scripts/                          # End-to-end multi-language & integration verification scripts
```

---

## Quick Start & Configuration

### 1. Prerequisites
- **Java**: OpenJDK 21 LTS (or newer JDK 21+)
- **MongoDB**: Local MongoDB (`mongodb://localhost:27017/codesync_db`) or MongoDB Atlas connection string
- **Optional**: Gmail App Password for `/forgot-password` OTP email delivery; Internet access for Wandbox Cloud compilation

### 2. Configure Secrets Locally
`application.yml` reads `MONGODB_URI`, `MAIL_USERNAME`, and `MAIL_PASSWORD` from environment variables or an optional gitignored `backend/src/main/resources/application-secrets.yml` file:

```yaml
spring:
  data:
    mongodb:
      uri: mongodb+srv://<user>:<password>@<cluster>/codesync_db?retryWrites=true&w=majority
  mail:
    username: your-email@gmail.com
    password: your-16-char-app-password
```

*(Never commit `application-secrets.yml` or `.env` files — both are ignored by `.gitignore`.)*

### 3. Run Tests & Start the Server
From the repository root:

```powershell
# Run JUnit 5 + MockMvc test suite
cd backend
.\mvnw.cmd test

# Package executable JAR and launch from repository root
.\mvnw.cmd package -DskipTests
cd ..
java -jar backend/target/codesync-backend-1.0.0-SNAPSHOT.jar
```

The server starts on **`http://localhost:8080`** and serves both REST/WebSocket APIs and the `frontend/` web app.

---

## Pre-Seeded Demo Accounts

When starting on an empty database, `CodeSyncApplication` seeds demo accounts and an initial `StudentManagement` workspace:

| Username | Password | Role |
| :--- | :--- | :--- |
| `nikhil` | `password123` | `OWNER` |
| `rahul` | `password123` | `EDITOR` |
| `kiran` | `password123` | `VIEWER` |

---

## REST & WebSocket Endpoints

### Authentication (`/api/auth`)
- `POST /api/auth/register` – Register a new developer account (assigned `Role.EDITOR`)
- `POST /api/auth/login` – Authenticate and obtain short-lived `ACCESS` + `REFRESH` JWT tokens
- `POST /api/auth/refresh` – Exchange a valid `REFRESH` token for a fresh token pair
- `GET /api/auth/me` – Fetch current authenticated user profile
- `POST /api/auth/forgot-password` – Email a 6-digit OTP reset code via SMTP
- `POST /api/auth/verify-otp` – Verify OTP validity before reset
- `POST /api/auth/reset-password` – Reset password and dispatch confirmation email

### Workspaces, Files & Versions (`/api/projects`, `/api/files`, `/api/versions`, `/api/languages`)
- `GET /api/languages` – List supported languages, extensions, Monaco IDs, and sandbox mappings
- `GET/POST/PUT/DELETE /api/projects` – Manage projects (with starter templates for all 7 languages) & collaborators
- `GET/POST/PUT/DELETE /api/files/...` – Manage project file trees, save updates, and rename paths
- `POST /api/versions/snapshot`, `GET /api/versions/file/{fileId}`, `GET /api/versions/file/{fileId}/compare`, `POST /api/versions/{versionId}/restore` – Snapshots, LCS diffs, and rollback

### Sandbox Execution (`/api/execution`)
- `POST /api/execution/run` – Synchronous multi-file compile & run (auto-detects language from `entryFile` or explicit `language`)
- `POST /api/execution/run-async` – Start asynchronous execution and receive `jobId` immediately
- `GET /api/execution/{id}` & `GET /api/execution/project/{projectId}` – Poll job status or inspect project execution history
- `POST /api/execution/{id}/cancel` – Abort active execution job
- `GET/POST/DELETE /api/execution/configs/{projectId}` – Load, save, or delete `.codesync/launch.json` run configurations

### Rooms, Direct Messaging & Dashboard (`/api/rooms`, `/api/chat`, `/api/direct-chat`, `/api/dashboard`, `/api/notifications`)
- `GET /api/dashboard` – Real-time workspace KPIs, file/storage stats, room online counts, and recent accessible activity
- `GET/POST /api/rooms/...` – Create rooms, look up by code/invite token, and join coding sessions
- `GET/POST /api/chat/room/{roomCode}` – Room chat history and posting
- `GET /api/direct-chat/users`, `GET /api/direct-chat/conversations`, `GET /api/direct-chat/messages/{peerUsername}`, `POST /api/direct-chat/messages`, `POST /api/direct-chat/messages/{peerId}/read` – Direct 1-on-1 developer messaging

### WebSockets
- `ws://localhost:8080/ws/collaboration?token=<ACCESS_JWT>&room=<ROOM_CODE>` – Authenticated room editing (`JOIN_ROOM`, `CURSOR_UPDATE`, `SYNC_UPDATE`, `CHAT_MESSAGE`, `USER_LEFT`)
- `ws://localhost:8080/ws/direct-chat?token=<ACCESS_JWT>` – Real-time direct chat events

---

## Automated Tests

- **Backend JUnit 5 Suite** (`backend/src/test/java/com/codesync/`):
  - `AuthServiceTest`
  - `ForgotPasswordAndMailTest`
  - `DirectChatTest`
  - `MultiLanguageExecutionTest`
  - `SecurityHardeningAndVersioningTest`
  - `ExecutionServiceTest`
- **Multi-Language End-to-End Verification Script**:
  ```powershell
  py scripts/test_multilanguage_ide.py
  ```
