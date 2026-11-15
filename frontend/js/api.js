/**
 * CodeSync Client API Client & Auth Manager
 */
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
    getToken() {
        return localStorage.getItem('codesync_token');
    },
    setToken(token) {
        localStorage.setItem('codesync_token', token);
    },
    getRefreshToken() {
        return localStorage.getItem('codesync_refresh_token');
    },
    getUser() {
        const u = localStorage.getItem('codesync_user');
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
        localStorage.setItem('codesync_user', JSON.stringify(user));
    },
    logout() {
        localStorage.removeItem('codesync_token');
        localStorage.removeItem('codesync_refresh_token');
        localStorage.removeItem('codesync_user');
        window.location.href = 'login.html';
    },
    isAuthenticated() {
        return !!this.getToken();
    },
    requireAuth() {
        if (!this.isAuthenticated()) {
            window.location.href = 'login.html';
        }
    }
};

async function apiRequest(endpoint, options = {}) {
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

        if (response.status === 401) {
            // Unauthorized - clear token and send to login
            AuthManager.logout();
            return null;
        }

        const data = await response.json();
        return data;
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

    // Dashboard
    async getDashboard() {
        return apiRequest('/api/dashboard');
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
    async createProject(name, description, visibility = 'PRIVATE') {
        return apiRequest('/api/projects', {
            method: 'POST',
            body: JSON.stringify({ name, description, visibility })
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
    async runCode(projectId, entryFile = 'src/main/java/com/codesync/student/Main.java', sourceCode = null, projectFiles = null, standardInput = null) {
        return apiRequest('/api/execution/run', {
            method: 'POST',
            body: JSON.stringify({ projectId, entryFile, sourceCode, projectFiles, standardInput })
        });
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
