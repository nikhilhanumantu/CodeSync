/**
 * CodeSync Real-time Collaboration Engine
 * Yjs CRDT Synchronization, Live Remote Cursors, Presence Tracking & Authenticated WebSocket
 */

class CodeSyncCollaboration {
    constructor(roomCode, editor, options = {}) {
        this.roomCode = roomCode;
        this.editor = editor;
        this.options = options;
        this.onRemoteUpdate = options.onRemoteUpdate || null;
        this.onChatMessage = options.onChatMessage || null;
        this.onPresenceChange = options.onPresenceChange || null;
        this.onConnectionStatus = options.onConnectionStatus || null;

        this.socket = null;
        this.user = AuthManager.getUser() || { username: 'Developer', id: Date.now() };
        this.activeFilePath = options.activeFilePath || 'src/main/java/com/codesync/student/Main.java';

        // Collaborator state maps
        this.remoteCursors = new Map(); // userId -> Monaco decoration IDs
        this.remoteSelections = new Map(); // userId -> Monaco decoration IDs
        this.remotePresence = new Map(); // userId -> { username, avatar, color, activeFile, lastSeen, status }
        this.userColors = ['#7138F5', '#10B981', '#38BDF8', '#F59E0B', '#EC4899', '#8B5CF6'];

        // Yjs CRDT State
        this.yjsLoaded = false;
        this.yDocs = new Map(); // filePath -> Y.Doc
        this.yTexts = new Map(); // filePath -> Y.Text
        this.isApplyingRemote = false;

        // Message throttling to prevent UI freezes & echo loops
        this.lastCursorSend = 0;
        this.cursorThrottleTimer = null;
        this.codeThrottleTimer = null;

        // Reconnection backoff
        this.reconnectAttempts = 0;
        this.maxReconnectInterval = 10000;
        this.reconnectTimer = null;

        this.initYjs();
    }

    async initYjs() {
        try {
            if (window.Y) {
                this.yjsLoaded = true;
                return;
            }
            const Y = await import('https://esm.sh/yjs?bundle');
            window.Y = Y;
            this.yjsLoaded = true;
            console.log('[CodeSync Collab] Yjs CRDT engine successfully initialized.');
        } catch (e) {
            console.warn('[CodeSync Collab] Yjs CDN load deferred/fallback mode:', e.message);
            this.yjsLoaded = false;
        }
    }

    getUserColor(userId) {
        if (!userId) return '#7138F5';
        const num = typeof userId === 'number' ? userId : (userId.toString().split('').reduce((acc, c) => acc + c.charCodeAt(0), 0));
        return this.userColors[Math.abs(num) % this.userColors.length];
    }

    connect() {
        if (this.socket && (this.socket.readyState === WebSocket.OPEN || this.socket.readyState === WebSocket.CONNECTING)) {
            return;
        }

        const token = AuthManager.getToken();
        const url = `${WS_BASE_URL}?token=${encodeURIComponent(token || '')}&room=${encodeURIComponent(this.roomCode)}`;
        console.log(`[CodeSync Collab] Connecting to ${url}...`);

        try {
            this.socket = new WebSocket(url);

            this.socket.onopen = () => {
                console.log('[CodeSync Collab] WebSocket connected to room:', this.roomCode);
                this.reconnectAttempts = 0;
                this.updateConnectionStatus(true);
                this.sendJoin();
            };

            this.socket.onmessage = (event) => {
                try {
                    const msg = JSON.parse(event.data);
                    this.handleMessage(msg);
                } catch (e) {
                    console.error('[CodeSync Collab] Message parse error:', e);
                }
            };

            this.socket.onclose = () => {
                this.updateConnectionStatus(false);
                this.scheduleReconnect();
            };

            this.socket.onerror = (err) => {
                console.error('[CodeSync Collab] WebSocket error:', err);
            };

        } catch (e) {
            console.error('[CodeSync Collab] Connection exception:', e);
            this.scheduleReconnect();
        }
    }

    scheduleReconnect() {
        clearTimeout(this.reconnectTimer);
        const delay = Math.min(1000 * Math.pow(1.5, this.reconnectAttempts), this.maxReconnectInterval);
        this.reconnectAttempts++;
        console.warn(`[CodeSync Collab] Disconnected. Reconnecting in ${(delay / 1000).toFixed(1)}s (attempt ${this.reconnectAttempts})...`);
        this.reconnectTimer = setTimeout(() => this.connect(), delay);
    }

    send(data) {
        if (this.socket && this.socket.readyState === WebSocket.OPEN) {
            this.socket.send(JSON.stringify(data));
        }
    }

    sendJoin() {
        this.send({
            type: 'JOIN_ROOM',
            roomCode: this.roomCode,
            senderColor: this.getUserColor(this.user ? this.user.id : 1),
            filePath: this.activeFilePath
        });
    }

    sendCursor(line, col, selection = null) {
        const now = Date.now();
        if (this.lastCursorSend && (now - this.lastCursorSend < 50)) {
            clearTimeout(this.cursorThrottleTimer);
            this.cursorThrottleTimer = setTimeout(() => {
                this.sendCursor(line, col, selection);
            }, 50);
            return;
        }
        this.lastCursorSend = now;
        this.send({
            type: 'CURSOR_UPDATE',
            roomCode: this.roomCode,
            filePath: this.activeFilePath,
            cursorLine: line,
            cursorCol: col,
            senderColor: this.getUserColor(this.user ? this.user.id : 1),
            payload: selection ? JSON.stringify(selection) : null
        });
    }

    sendActiveFile(filePath) {
        this.activeFilePath = filePath;
        this.send({
            type: 'ACTIVE_FILE_CHANGE',
            roomCode: this.roomCode,
            filePath: filePath,
            senderColor: this.getUserColor(this.user ? this.user.id : 1)
        });
    }

    sendCodeUpdate(filePath, content) {
        if (this.isApplyingRemote) {
            return;
        }
        clearTimeout(this.codeThrottleTimer);
        this.codeThrottleTimer = setTimeout(() => {
            this._executeSendCodeUpdate(filePath, content);
        }, 60);
    }

    _executeSendCodeUpdate(filePath, content) {
        if (this.isApplyingRemote) {
            return;
        }
        let yjsPayload = null;
        let isYjs = false;

        if (this.yjsLoaded && window.Y) {
            try {
                let doc = this.yDocs.get(filePath);
                if (!doc) {
                    doc = new window.Y.Doc();
                    this.yDocs.set(filePath, doc);
                }
                const yText = doc.getText('monaco');
                if (yText.toString() !== content) {
                    doc.transact(() => {
                        yText.delete(0, yText.length);
                        yText.insert(0, content);
                    }, 'local');
                    const update = window.Y.encodeStateAsUpdate(doc);
                    yjsPayload = this.uint8ToBase64(update);
                    isYjs = true;
                }
            } catch (e) {
                console.warn('[CodeSync Collab] Yjs update encoding error:', e);
            }
        }

        this.send({
            type: 'SYNC_UPDATE',
            roomCode: this.roomCode,
            filePath: filePath,
            payload: content,
            yjsUpdate: yjsPayload,
            isYjs: isYjs
        });
    }

    sendChat(text) {
        this.send({
            type: 'CHAT_MESSAGE',
            roomCode: this.roomCode,
            payload: text,
            senderColor: this.getUserColor(this.user ? this.user.id : 1)
        });
    }

    handleMessage(msg) {
        if (this.user && (msg.senderUserId == this.user.id || (msg.senderUsername && msg.senderUsername === this.user.username))) {
            return;
        }
        switch (msg.type) {
            case 'USER_JOINED':
                console.log(`[CodeSync Collab] User joined: ${msg.senderUsername}`);
                this.updatePresence(msg, 'ACTIVE', true);
                if (this.onPresenceChange) this.onPresenceChange(msg, 'JOINED');
                break;

            case 'USER_LEFT':
                console.log(`[CodeSync Collab] User left: ${msg.senderUsername}`);
                this.removeCursor(msg.senderUserId);
                if (this.remotePresence.has(msg.senderUserId)) {
                    this.remotePresence.delete(msg.senderUserId);
                }
                if (this.onPresenceChange) this.onPresenceChange(msg, 'LEFT');
                break;

            case 'CURSOR_UPDATE':
                this.updatePresence(msg, 'ACTIVE', false);
                if (msg.filePath === this.activeFilePath) {
                    this.renderRemoteCursor(msg);
                } else {
                    this.removeCursor(msg.senderUserId);
                }
                break;

            case 'ACTIVE_FILE_CHANGE':
                this.updatePresence(msg, 'ACTIVE', true);
                if (msg.filePath !== this.activeFilePath) {
                    this.removeCursor(msg.senderUserId);
                }
                if (this.onPresenceChange) this.onPresenceChange(msg, 'FILE_CHANGED');
                break;

            case 'SYNC_UPDATE':
                this.applyRemoteUpdate(msg);
                break;

            case 'CHAT_MESSAGE':
                if (this.onChatMessage) {
                    this.onChatMessage(msg);
                }
                break;

            default:
                break;
        }
    }

    updatePresence(msg, status = 'ACTIVE', notify = false) {
        const userId = msg.senderUserId;
        if (!userId || (this.user && (userId == this.user.id || (msg.senderUsername && msg.senderUsername === this.user.username)))) return;

        const prev = this.remotePresence.get(userId);
        const info = {
            userId: userId,
            username: msg.senderUsername || (prev ? prev.username : 'Collaborator'),
            avatar: msg.senderAvatar || (prev ? prev.avatar : 'assets/default-avatar.svg'),
            color: msg.senderColor || (prev ? prev.color : this.getUserColor(userId)),
            activeFile: msg.filePath || (prev ? prev.activeFile : 'src/main/java/com/codesync/student/Main.java'),
            status: status,
            lastSeen: Date.now()
        };

        const fileChanged = prev && prev.activeFile !== info.activeFile;
        this.remotePresence.set(userId, info);

        // Only trigger UI re-renders on join, leave, or actual file change, NEVER on rapid cursor moves!
        if (notify || !prev || fileChanged) {
            if (this.onPresenceChange) {
                this.onPresenceChange(info, fileChanged ? 'FILE_CHANGED' : 'UPDATE');
            }
        }
    }

    applyRemoteUpdate(msg) {
        const filePath = msg.filePath;
        const rawContent = msg.payload;

        this.isApplyingRemote = true;
        try {
            if (this.yjsLoaded && window.Y && msg.yjsUpdate) {
                try {
                    let doc = this.yDocs.get(filePath);
                    if (!doc) {
                        doc = new window.Y.Doc();
                        this.yDocs.set(filePath, doc);
                    }
                    const update = this.base64ToUint8(msg.yjsUpdate);
                    window.Y.applyUpdate(doc, update, 'remote');
                } catch (e) {
                    console.warn('[CodeSync Collab] Yjs remote update application error:', e);
                }
            }

            if (this.onRemoteUpdate) {
                this.onRemoteUpdate(filePath, rawContent, msg.senderUsername);
            }
        } finally {
            setTimeout(() => {
                this.isApplyingRemote = false;
            }, 60);
        }
    }

    renderRemoteCursor(msg) {
        const userId = msg.senderUserId;
        if (!userId || (this.user && (userId == this.user.id || (msg.senderUsername && msg.senderUsername === this.user.username)))) return;

        const color = msg.senderColor || this.getUserColor(userId);
        const username = msg.senderUsername || 'Collaborator';
        const line = msg.cursorLine || 1;
        const col = msg.cursorCol || 1;

        if (this.editor && window.monaco) {
            // Apply cursor CSS rule dynamically if needed
            this.ensureCursorStyle(userId, color, username);

            const oldDecos = this.remoteCursors.get(userId) || [];
            const newDecos = this.editor.deltaDecorations(oldDecos, [
                {
                    range: new monaco.Range(line, col, line, col),
                    options: {
                        className: `remote-caret-${userId}`,
                        hoverMessage: { value: `**${username}** is editing here` },
                        overviewRuler: {
                            color: color,
                            position: monaco.editor.OverviewRulerLane.Right
                        }
                    }
                }
            ]);
            this.remoteCursors.set(userId, newDecos);

            // If remote user has text selected
            if (msg.payload && msg.payload.startsWith('{')) {
                try {
                    const sel = JSON.parse(msg.payload);
                    if (sel.startLine && sel.endLine) {
                        const oldSelDecos = this.remoteSelections.get(userId) || [];
                        const newSelDecos = this.editor.deltaDecorations(oldSelDecos, [
                            {
                                range: new monaco.Range(sel.startLine, sel.startCol, sel.endLine, sel.endCol),
                                options: {
                                    className: `remote-selection-${userId}`
                                }
                            }
                        ]);
                        this.remoteSelections.set(userId, newSelDecos);
                    }
                } catch (e) {}
            }
        }
    }

    ensureCursorStyle(userId, color, username) {
        const styleId = `cursor-style-${userId}`;
        if (!document.getElementById(styleId)) {
            const style = document.createElement('style');
            style.id = styleId;
            style.innerHTML = `
                .remote-caret-${userId} {
                    background-color: ${color} !important;
                    width: 2px !important;
                    position: relative;
                }
                .remote-caret-${userId}::after {
                    content: '${username}';
                    position: absolute;
                    top: -16px;
                    left: 0;
                    background-color: ${color};
                    color: #FFFFFF;
                    font-size: 10px;
                    font-weight: 700;
                    font-family: 'Inter', sans-serif;
                    padding: 1px 4px;
                    border-radius: 3px;
                    white-space: nowrap;
                    pointer-events: none;
                    z-index: 100;
                    box-shadow: 0 2px 4px rgba(0,0,0,0.3);
                }
                .remote-selection-${userId} {
                    background-color: ${color}26 !important;
                    border-radius: 2px;
                }
            `;
            document.head.appendChild(style);
        }
    }

    removeCursor(userId) {
        if (this.editor && window.monaco) {
            if (this.remoteCursors.has(userId)) {
                this.editor.deltaDecorations(this.remoteCursors.get(userId), []);
                this.remoteCursors.delete(userId);
            }
            if (this.remoteSelections.has(userId)) {
                this.editor.deltaDecorations(this.remoteSelections.get(userId), []);
                this.remoteSelections.delete(userId);
            }
        }
    }

    updateConnectionStatus(isConnected) {
        const badge = document.getElementById('connection-status-badge');
        if (badge) {
            if (isConnected) {
                badge.className = 'flex items-center gap-1.5 text-emerald-400 bg-emerald-500/10 px-2 py-0.5 rounded-full font-semibold';
                badge.innerHTML = '<span class="h-1.5 w-1.5 rounded-full bg-emerald-400 animate-pulse"></span><span>Live Connected</span>';
            } else {
                badge.className = 'flex items-center gap-1.5 text-amber-400 bg-amber-500/10 px-2 py-0.5 rounded-full font-semibold';
                badge.innerHTML = '<span class="h-1.5 w-1.5 rounded-full bg-amber-400"></span><span>Reconnecting...</span>';
            }
        }
        if (this.onConnectionStatus) {
            this.onConnectionStatus(isConnected);
        }
    }

    uint8ToBase64(bytes) {
        let binary = '';
        const len = bytes.byteLength;
        for (let i = 0; i < len; i++) {
            binary += String.fromCharCode(bytes[i]);
        }
        return window.btoa(binary);
    }

    base64ToUint8(base64) {
        const binaryString = window.atob(base64);
        const len = binaryString.length;
        const bytes = new Uint8Array(len);
        for (let i = 0; i < len; i++) {
            bytes[i] = binaryString.charCodeAt(i);
        }
        return bytes;
    }

    disconnect() {
        if (this.socket) {
            this.send({ type: 'LEAVE_ROOM', roomCode: this.roomCode });
            this.socket.close();
        }
    }
}

window.CodeSyncCollaboration = CodeSyncCollaboration;
