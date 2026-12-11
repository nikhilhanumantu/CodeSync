/**
 * CodeSync Client API Client & Auth Manager
 */
window.escapeHtml = window.escapeHtml || function(str) {
    return String(str ?? '').replace(/[&<>"']/g, function(m) {
        return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[m];
    });
};

const isLocalEnv = window.location.origin.includes('localhost') || 
                   window.location.origin.includes('127.0.0.1') || 
                   window.location.protocol === 'file:' || 
                   !window.location.origin || 
                   window.location.origin === 'null';

const API_BASE_URL = isLocalEnv
    ? (window.location.port === '8080' ? '' : 'http://localhost:8080')
    : '';

const WS_BASE_URL = isLocalEnv
    ? 'ws://localhost:8080/ws/collaboration'
    : ((window.location.protocol === 'https:' ? 'wss://' : 'ws://') + window.location.host + '/ws/collaboration');

const AuthManager = {
    // Isolated per-tab session storage: ensures each tab runs independently without sharing or overriding other tabs
    storage: window.sessionStorage,

    getToken() {
        return this.storage.getItem('codesync_token');
    },
    setToken(token) {
        if (!token) {
            this.storage.removeItem('codesync_token');
        } else {
            this.storage.setItem('codesync_token', token);
        }
    },
    getRefreshToken() {
        return this.storage.getItem('codesync_refresh_token');
    },
    setRefreshToken(token) {
        if (!token) {
            this.storage.removeItem('codesync_refresh_token');
        } else {
            this.storage.setItem('codesync_refresh_token', token);
        }
    },
    getUser() {
        const u = this.storage.getItem('codesync_user');
        if (!u) return null;
        try {
            const user = JSON.parse(u);
            if (!user.avatarUrl || user.avatarUrl.includes('dicebear') || user.avatarUrl.includes('googleusercontent') || user.avatarUrl.includes('unsplash')) {
                user.avatarUrl = 'assets/default-avatar.svg';
            }
            return user;
        } catch (e) {
            return null;
        }
    },
    setUser(user) {
        if (!user) {
            this.storage.removeItem('codesync_user');
        } else {
            this.storage.setItem('codesync_user', JSON.stringify(user));
        }
    },
    logout() {
        const curFile = window.location.pathname.split('/').pop() || '';
        const isAuthPage = /^(login|register|forgot-password)\.html$/i.test(curFile);
        const returnTo = (!isAuthPage && curFile) ? (curFile + window.location.search) : '';
        this.storage.removeItem('codesync_token');
        this.storage.removeItem('codesync_refresh_token');
        this.storage.removeItem('codesync_user');
        window.location.href = returnTo ? `login.html?redirect=${encodeURIComponent(returnTo)}` : 'login.html';
    },
    parseJwtPayload(token) {
        if (!token || typeof token !== 'string') return null;
        const parts = token.split('.');
        if (parts.length !== 3) return null;
        try {
            const b64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
            const padded = b64 + '==='.slice((b64.length + 3) % 4);
            return JSON.parse(atob(padded));
        } catch (e) {
            return null;
        }
    },
    isValidAccessTokenStructure(token) {
        const payload = this.parseJwtPayload(token);
        if (!payload || payload.tokenType !== 'ACCESS') {
            return false;
        }
        if (typeof payload.exp === 'number' && payload.exp * 1000 <= Date.now() + 5000) {
            return false;
        }
        return true;
    },
    async ensureValidSession() {
        const token = this.getToken();
        if (!token) {
            this.logout();
            return false;
        }
        if (this.isValidAccessTokenStructure(token)) {
            return true;
        }
        const refreshed = await attemptTokenRefresh();
        if (refreshed && this.isValidAccessTokenStructure(this.getToken())) {
            return true;
        }
        this.logout();
        return false;
    },
    isAuthenticated() {
        return !!this.getToken();
    },
    requireAuth() {
        if (!this.isAuthenticated()) {
            this.logout();
        }
    }
};

// Migrate active session to sessionStorage for the current tab, then purge legacy shared localStorage
try {
    if (!sessionStorage.getItem('codesync_token') && localStorage.getItem('codesync_token')) {
        sessionStorage.setItem('codesync_token', localStorage.getItem('codesync_token'));
        if (localStorage.getItem('codesync_user')) {
            sessionStorage.setItem('codesync_user', localStorage.getItem('codesync_user'));
        }
        if (localStorage.getItem('codesync_refresh_token')) {
            sessionStorage.setItem('codesync_refresh_token', localStorage.getItem('codesync_refresh_token'));
        }
    }
    // Clean up shared localStorage so newly opened tabs always start fresh and independent
    localStorage.removeItem('codesync_token');
    localStorage.removeItem('codesync_refresh_token');
    localStorage.removeItem('codesync_user');
} catch (e) {}

let refreshInFlight = null;

async function attemptTokenRefresh() {
    const refreshToken = AuthManager.getRefreshToken();
    if (!refreshToken) {
        return false;
    }
    if (!refreshInFlight) {
        refreshInFlight = (async () => {
            try {
                const res = await fetch(`${API_BASE_URL}/api/auth/refresh`, {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({ refreshToken })
                });
                if (!res.ok) return false;
                const payload = await res.json();
                const authData = payload?.data || payload;
                const nextToken = authData?.token || authData?.accessToken;
                if (payload?.success !== false && nextToken) {
                    AuthManager.setToken(nextToken);
                    if (authData.refreshToken) {
                        AuthManager.setRefreshToken(authData.refreshToken);
                    }
                    if (authData.user) {
                        AuthManager.setUser(authData.user);
                    }
                    return true;
                }
                return false;
            } catch (e) {
                return false;
            } finally {
                refreshInFlight = null;
            }
        })();
    }
    return refreshInFlight;
}

async function apiRequest(endpoint, options = {}, _retried = false) {
    const token = AuthManager.getToken();
    const headers = {
        'Content-Type': 'application/json',
        ...(options.headers || {})
    };

    if (token) {
        headers['Authorization'] = `Bearer ${token}`;
    }

    try {
        const response = await fetch(`${API_BASE_URL}${endpoint}`, {
            ...options,
            headers
        });

        const isAuthRejected =
            response.status === 401 ||
            (response.status === 403 && /^\/api\/(languages|auth\/me|dashboard|projects|rooms)(\?|$)/.test(endpoint));

        if (isAuthRejected && !endpoint.includes('/api/auth/login') && !endpoint.includes('/api/auth/register') && !endpoint.includes('/api/auth/refresh')) {
            if (!_retried) {
                const refreshed = await attemptTokenRefresh();
                if (refreshed) {
                    return apiRequest(endpoint, options, true);
                }
            }
            // Unauthorized/rejected session - clear stale token and send to login
            AuthManager.logout();
            return null;
        }

        const rawBody = await response.text();
        if (!rawBody) {
            return response.ok ? { success: true, data: null } : { success: false, message: `HTTP ${response.status}` };
        }
        try {
            return JSON.parse(rawBody);
        } catch {
            return { success: false, message: rawBody.trim() || `HTTP ${response.status}` };
        }
    } catch (err) {
        console.error(`API Error on ${endpoint}:`, err);
        return { success: false, message: err.message };
    }
}

const CodeSyncAPI = {
    // Auth
    async login(usernameOrEmail, password) {
        return apiRequest('/api/auth/login', {
            method: 'POST',
            body: JSON.stringify({ usernameOrEmail, password })
        });
    },
    async register(username, email, password, fullName, role = 'EDITOR') {
        return apiRequest('/api/auth/register', {
            method: 'POST',
            body: JSON.stringify({ username, email, password, fullName, role })
        });
    },
    async getMe() {
        return apiRequest('/api/auth/me');
    },
    async forgotPassword(email) {
        return apiRequest('/api/auth/forgot-password', {
            method: 'POST',
            body: JSON.stringify({ email })
        });
    },
    async verifyOtp(email, otp) {
        return apiRequest('/api/auth/verify-otp', {
            method: 'POST',
            body: JSON.stringify({ email, otp })
        });
    },
    async resetPassword(email, otp, newPassword, confirmPassword) {
        return apiRequest('/api/auth/reset-password', {
            method: 'POST',
            body: JSON.stringify({ email, otp, newPassword, confirmPassword })
        });
    },

    // Dashboard & Languages
    async getDashboard() {
        return apiRequest('/api/dashboard');
    },
    async getLanguages() {
        return apiRequest('/api/languages');
    },

    // Projects
    async getProjects() {
        return apiRequest('/api/projects');
    },
    async getSharedProjects() {
        return apiRequest('/api/projects/shared');
    },
    async getProject(id) {
        return apiRequest(`/api/projects/${id}`);
    },
    async createProject(name, description, visibility = 'PRIVATE', language = 'java') {
        return apiRequest('/api/projects', {
            method: 'POST',
            body: JSON.stringify({ name, description, visibility, language })
        });
    },
    async updateProject(id, data) {
        return apiRequest(`/api/projects/${id}`, {
            method: 'PUT',
            body: JSON.stringify(data)
        });
    },
    async archiveProject(id, archive = true) {
        return apiRequest(`/api/projects/${id}/archive?archive=${archive}`, {
            method: 'PUT'
        });
    },
    async deleteProject(id) {
        return apiRequest(`/api/projects/${id}`, { method: 'DELETE' });
    },
    async addCollaborator(projectId, usernameOrEmail, role = 'EDITOR') {
        return apiRequest(`/api/projects/${projectId}/collaborators`, {
            method: 'POST',
            body: JSON.stringify({ usernameOrEmail, role })
        });
    },
    async updateCollaboratorRole(projectId, userId, role = 'EDITOR') {
        return apiRequest(`/api/projects/${projectId}/collaborators/${userId}`, {
            method: 'PUT',
            body: JSON.stringify({ role })
        });
    },
    async removeCollaborator(projectId, userId) {
        return apiRequest(`/api/projects/${projectId}/collaborators/${userId}`, {
            method: 'DELETE'
        });
    },

    // Coding Rooms
    async getRooms() {
        return apiRequest('/api/rooms');
    },
    async ensureProjectRoom(projectId) {
        return apiRequest(`/api/rooms/project/${projectId}/ensure`, { method: 'POST' });
    },
    async getRoom(code) {
        return apiRequest(`/api/rooms/${code}`);
    },
    async getRoomByInvite(token) {
        return apiRequest(`/api/rooms/invite/${token}`);
    },
    async joinRoomByInvite(token) {
        return apiRequest(`/api/rooms/invite/${token}/join`, { method: 'POST' });
    },
    async createRoom(name, description, projectId, maxMembers = 10, activeFile = 'src/main/java/com/codesync/student/Main.java') {
        return apiRequest('/api/rooms', {
            method: 'POST',
            body: JSON.stringify({ name, description, projectId, maxMembers, activeFile })
        });
    },
    async joinRoom(code) {
        return apiRequest(`/api/rooms/${code}/join`, { method: 'POST' });
    },
    async revokeRoomInvite(code) {
        return apiRequest(`/api/rooms/${code}/revoke-invite`, { method: 'POST' });
    },
    async updateRoomMemberRole(code, userId, role = 'EDITOR') {
        return apiRequest(`/api/rooms/${code}/members/${userId}/role`, {
            method: 'PUT',
            body: JSON.stringify({ role })
        });
    },
    async leaveRoom(code) {
        return apiRequest(`/api/rooms/${code}/leave`, { method: 'POST' });
    },

    // Project Files
    async getFiles(projectId) {
        return apiRequest(`/api/files/project/${projectId}`);
    },
    async getFileTree(projectId) {
        return apiRequest(`/api/files/tree/${projectId}`);
    },
    async getFile(id) {
        return apiRequest(`/api/files/${id}`);
    },
    async createFile(projectId, path, name, isDirectory = false, content = '', language = 'java') {
        return apiRequest(`/api/files/project/${projectId}`, {
            method: 'POST',
            body: JSON.stringify({ path, name, isDirectory, content, language })
        });
    },
    async saveFileByPath(projectId, path, content) {
        return apiRequest(`/api/files/project/${projectId}/save`, {
            method: 'POST',
            body: JSON.stringify({ path, content })
        });
    },
    async renameFile(projectId, oldPath, newPath) {
        return apiRequest(`/api/files/project/${projectId}/rename?oldPath=${encodeURIComponent(oldPath)}&newPath=${encodeURIComponent(newPath)}`, {
            method: 'PUT'
        });
    },
    async updateFile(id, content) {
        return apiRequest(`/api/files/${id}`, {
            method: 'PUT',
            body: JSON.stringify({ content })
        });
    },
    async deleteFile(projectId, path) {
        return apiRequest(`/api/files/project/${projectId}?path=${encodeURIComponent(path)}`, {
            method: 'DELETE'
        });
    },

    // Execution
    async startAsyncExecution(projectId, entryFile = 'src/main/java/com/codesync/student/Main.java', sourceCode = null, projectFiles = null, standardInput = null, language = null) {
        return apiRequest('/api/execution/run-async', {
            method: 'POST',
            body: JSON.stringify({ projectId, entryFile, language, sourceCode, projectFiles, standardInput })
        });
    },
    async runCodeAsync(projectId, entryFile = 'src/main/java/com/codesync/student/Main.java', sourceCode = null, projectFiles = null, standardInput = null, language = null) {
        return this.startAsyncExecution(projectId, entryFile, sourceCode, projectFiles, standardInput, language);
    },
    async runCode(projectId, entryFile = 'src/main/java/com/codesync/student/Main.java', sourceCode = null, projectFiles = null, standardInput = null, language = null) {
        try {
            const res = await apiRequest('/api/execution/run', {
                method: 'POST',
                body: JSON.stringify({ projectId, entryFile, language, sourceCode, projectFiles, standardInput })
            });
            if (res && res.success && res.data) {
                return res;
            }
            console.warn('Backend execution returned non-success or unavailable. Falling back to direct Wandbox execution...', res);
            return await this.runCodeWandbox(entryFile, sourceCode, projectFiles, standardInput, language);
        } catch (err) {
            console.warn('Backend execution error, falling back to direct Wandbox execution:', err);
            return await this.runCodeWandbox(entryFile, sourceCode, projectFiles, standardInput, language);
        }
    },

    _detectWandboxLanguage(entryFile, files, explicitLanguage = null) {
        const lower = (entryFile || '').toLowerCase();
        if (lower.endsWith('.java')) return 'java';
        if (lower.endsWith('.cpp') || lower.endsWith('.cc') || lower.endsWith('.cxx') || lower.endsWith('.hpp')) return 'cpp';
        if (lower.endsWith('.c')) return 'c';
        if (lower.endsWith('.py')) return 'python';
        if (lower.endsWith('.cs')) return 'csharp';
        if (lower.endsWith('.go')) return 'go';
        if (lower.endsWith('.rs')) return 'rust';
        if (lower.endsWith('.h')) {
            const paths = Object.keys(files || {}).map(p => p.toLowerCase());
            if (paths.some(p => p.endsWith('.cpp') || p.endsWith('.cc') || p.endsWith('.cxx') || p.endsWith('.hpp'))) {
                return 'cpp';
            }
            if (paths.some(p => p.endsWith('.c'))) {
                return 'c';
            }
        }
        return explicitLanguage || 'java';
    },

    async runCodeWandbox(entryFile = 'src/main/java/com/codesync/student/Main.java', sourceCode = null, projectFiles = null, standardInput = null, language = null) {
        const startTime = Date.now();
        try {
            const files = {};
            if (projectFiles && typeof projectFiles === 'object') {
                Object.assign(files, projectFiles);
            }
            if (entryFile && sourceCode !== null && sourceCode !== undefined) {
                files[entryFile] = sourceCode;
            } else if (!sourceCode && !Object.keys(files).length) {
                files['src/main/java/com/codesync/student/Main.java'] = 'public class Main { public static void main(String[] args) { System.out.println("Hello CodeSync"); } }';
            }

            const detectedLang = this._detectWandboxLanguage(entryFile, files, language);
            const compilerMap = {
                java: { compiler: 'openjdk-jdk-21+35', label: 'OpenJDK 21 LTS' },
                cpp: { compiler: 'gcc-13.2.0', label: 'GCC 13.2 (C++20)', rawOpts: '-std=c++20\n-O2' },
                c: { compiler: 'gcc-13.2.0-c', label: 'GCC 13.2 (C17)', rawOpts: '-std=c17\n-O2' },
                python: { compiler: 'cpython-3.12.16', label: 'CPython 3.12' },
                csharp: { compiler: 'mono-6.12.0.199', label: 'Mono C# 6.12' },
                go: { compiler: 'go-1.24.13', label: 'Go 1.24' },
                rust: { compiler: 'rust-1.100.0', label: 'Rust 1.100' }
            };
            const langCfg = compilerMap[detectedLang] || compilerMap.java;
            const payload = {
                compiler: langCfg.compiler,
                save: false
            };

            if (detectedLang === 'java') {
                const codes = [];
                let targetMainClass = 'Main';
                let foundMain = false;

                for (const [filePath, content] of Object.entries(files)) {
                    if (!filePath.endsWith('.java') || typeof content !== 'string') continue;

                    let pkg = '';
                    for (let line of content.split('\n')) {
                        line = line.trim();
                        if (line.startsWith('package ') && line.endsWith(';')) {
                            pkg = line.substring(8, line.length - 1).trim();
                            break;
                        }
                    }
                    const parts = filePath.replace(/\\/g, '/').split('/');
                    const fileName = parts[parts.length - 1];
                    const simpleClass = fileName.replace('.java', '');
                    const fullClass = pkg ? `${pkg}.${simpleClass}` : simpleClass;
                    const relWandboxPath = pkg ? `${pkg.replace(/\./g, '/')}/${fileName}` : fileName;

                    if (/\b(?:public\s+static|static\s+public)\s+void\s+main\s*\(/.test(content)) {
                        if (filePath === entryFile || !foundMain) {
                            targetMainClass = fullClass;
                            foundMain = true;
                        }
                    }

                    let adjustedCode = content;
                    if (pkg && !/\bpublic\s+(?:final\s+|abstract\s+)?class\s+/.test(content)) {
                        adjustedCode = content.replace(new RegExp('\\bclass\\s+' + simpleClass + '\\b'), 'public class ' + simpleClass);
                    }
                    codes.push({ file: relWandboxPath, code: adjustedCode });
                }

                payload.code = `class prog {\n    public static void main(String[] args) throws Throwable {\n        ${targetMainClass}.main(args);\n    }\n}`;
                payload.codes = codes;
            } else {
                const extGroups = {
                    cpp: ['.cpp', '.cc', '.cxx', '.hpp', '.h'],
                    c: ['.c', '.h'],
                    python: ['.py'],
                    csharp: ['.cs'],
                    go: ['.go'],
                    rust: ['.rs']
                };
                const allowedExts = extGroups[detectedLang] || [];
                const normEntry = (entryFile || '').replace(/\\/g, '/');
                const entryContent = files[entryFile] !== undefined ? files[entryFile] : (sourceCode || '');
                payload.code = entryContent;

                const extraCodes = [];
                for (const [filePath, content] of Object.entries(files)) {
                    const normPath = filePath.replace(/\\/g, '/');
                    if (normPath === normEntry || typeof content !== 'string') continue;
                    const lowerPath = normPath.toLowerCase();
                    if (allowedExts.some(ext => lowerPath.endsWith(ext))) {
                        const fileName = normPath.split('/').pop();
                        extraCodes.push({ file: fileName, code: content });
                    }
                }
                if (extraCodes.length > 0) {
                    payload.codes = extraCodes;
                }
                if (langCfg.rawOpts) {
                    payload['compiler-option-raw'] = langCfg.rawOpts;
                }
            }

            if (standardInput) {
                payload.stdin = standardInput;
            }

            const response = await fetch('https://wandbox.org/api/compile.json', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(payload)
            });

            const data = await response.json();
            const durationMs = Date.now() - startTime;

            const exitCode = data.status !== undefined && data.status !== null && data.status !== ''
                ? parseInt(data.status, 10)
                : (data.signal ? 137 : 0);

            const stdout = data.program_output || (data.status === '0' ? data.program_message : '') || '';
            let stderr = '';
            if (data.compiler_error) {
                stderr += data.compiler_error;
            } else if (data.compiler_message && exitCode !== 0 && !stdout) {
                stderr += data.compiler_message;
            }
            if (data.program_error) {
                stderr += (stderr ? '\n' : '') + data.program_error;
            }

            const cleanStderr = stderr.replace(/^\s+at prog\.main\(prog\.java:\d+\)\r?\n?/gm, '').trim();
            const status = exitCode === 0 && !data.signal ? 'COMPLETED' : (data.signal ? 'TIMED_OUT' : 'FAILED');

            return {
                success: true,
                data: {
                    jobId: Date.now(),
                    language: detectedLang,
                    status: status,
                    exitCode: exitCode,
                    stdout: stdout,
                    stderr: cleanStderr,
                    executionDurationMs: durationMs,
                    runnerType: 'WANDBOX',
                    securityNotice: `Executed via Wandbox Isolated Cloud Sandbox (${langCfg.label}, Linux Container)`
                }
            };
        } catch (err) {
            return {
                success: false,
                data: {
                    jobId: Date.now(),
                    status: 'FAILED',
                    exitCode: 1,
                    stdout: '',
                    stderr: 'Wandbox execution error: ' + err.message,
                    executionDurationMs: Date.now() - startTime,
                    runnerType: 'WANDBOX',
                    securityNotice: 'Wandbox Connection Exception'
                },
                message: err.message
            };
        }
    },
    async cancelExecution(jobId) {
        return apiRequest(`/api/execution/${jobId}/cancel`, {
            method: 'POST'
        });
    },
    async getExecutionHistory(projectId) {
        return apiRequest(`/api/execution/project/${projectId}`);
    },
    async getJob(jobId) {
        return apiRequest(`/api/execution/${jobId}`);
    },
    async getRunConfigs(projectId) {
        return apiRequest(`/api/execution/configs/${projectId}`);
    },
    async saveRunConfig(projectId, config) {
        return apiRequest(`/api/execution/configs/${projectId}`, {
            method: 'POST',
            body: JSON.stringify(config)
        });
    },
    async deleteRunConfig(projectId, name) {
        return apiRequest(`/api/execution/configs/${projectId}?name=${encodeURIComponent(name)}`, {
            method: 'DELETE'
        });
    },

    // Version History
    async createSnapshot(fileId, commitMessage, content = null) {
        return apiRequest('/api/versions/snapshot', {
            method: 'POST',
            body: JSON.stringify({ fileId, commitMessage, content })
        });
    },
    async getVersions(fileId) {
        return apiRequest(`/api/versions/file/${fileId}`);
    },
    async restoreVersion(versionId) {
        return apiRequest(`/api/versions/${versionId}/restore`, { method: 'POST' });
    },
    async compareVersions(fileId, oldVersion, newVersion) {
        return apiRequest(`/api/versions/file/${fileId}/compare?oldVersion=${oldVersion}&newVersion=${newVersion}`);
    },

    // Chat
    async getChatMessages(roomCode) {
        return apiRequest(`/api/chat/room/${roomCode}`);
    },
    async sendChatMessage(roomCode, message, messageType = 'TEXT', codeSnippet = null) {
        return apiRequest(`/api/chat/room/${roomCode}`, {
            method: 'POST',
            body: JSON.stringify({ message, messageType, codeSnippet })
        });
    },

    // Direct Chat (Telegram-style 1-to-1 Messaging & Username Search)
    async searchChatUsers(query = '') {
        return apiRequest(`/api/direct-chat/users?query=${encodeURIComponent(query)}`);
    },
    async getDirectConversations() {
        return apiRequest('/api/direct-chat/conversations');
    },
    async getDirectMessages(peerUsername) {
        return apiRequest(`/api/direct-chat/messages/${encodeURIComponent(peerUsername)}`);
    },
    async sendDirectMessage(receiverId, receiverUsername, content, messageType = 'TEXT', codeLanguage = null) {
        return apiRequest('/api/direct-chat/messages', {
            method: 'POST',
            body: JSON.stringify({ receiverId, receiverUsername, content, messageType, codeLanguage })
        });
    },
    async markDirectChatRead(peerId) {
        return apiRequest(`/api/direct-chat/messages/${peerId}/read`, {
            method: 'POST'
        });
    },

    // Notifications
    async getNotifications() {
        return apiRequest('/api/notifications');
    },
    async markNotificationRead(id) {
        return apiRequest(`/api/notifications/${id}/read`, { method: 'PUT' });
    },
    async markAllNotificationsRead() {
        return apiRequest('/api/notifications/read-all', { method: 'PUT' });
    }
};

window.AuthManager = AuthManager;
window.CodeSyncAPI = CodeSyncAPI;
window.WS_BASE_URL = WS_BASE_URL;
