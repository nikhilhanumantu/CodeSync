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
        this.onFileTreeChanged = options.onFileTreeChanged || null;
        this.getFileContent = options.getFileContent || null;

        this.clientTabId = 'tab-' + Math.random().toString(36).slice(2, 10) + '-' + Date.now();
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
        this._remoteApplyDepth = 0;
        this._editorDisposables = [];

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
            if (this.activeFilePath && typeof this.getFileContent === 'function') {
                const seed = this.getFileContent(this.activeFilePath);
                if (typeof seed === 'string') {
                    this.initFileDoc(this.activeFilePath, seed);
                }
            }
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

            this.socket.onclose = (event) => {
                this.updateConnectionStatus(false);
                if (event && (event.code === 1008 || event.code === 1003)) {
                    console.warn('[CodeSync Collab] WebSocket rejected (code ' + event.code + '); not reconnecting.');
                    return;
                }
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
            const payload = data && !data.clientId
                ? { ...data, clientId: this.clientTabId }
                : data;
            this.socket.send(JSON.stringify(payload));
        }
    }

    sendFileTreeChanged(action, filePath, oldPath = null) {
        this.send({
            type: 'FILE_TREE_CHANGED',
            roomCode: this.roomCode,
            filePath: filePath,
            payload: JSON.stringify({ action, filePath, oldPath })
        });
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
        if (this.activeFilePath !== filePath) {
            this.clearRemoteCursors();
        }
        this.activeFilePath = filePath;
        this.send({
            type: 'ACTIVE_FILE_CHANGE',
            roomCode: this.roomCode,
            filePath: filePath,
            senderColor: this.getUserColor(this.user ? this.user.id : 1)
        });
    }

    setActiveFile(filePath, initialContent = '') {
        if (this.activeFilePath !== filePath) {
            this.clearRemoteCursors();
            this.sendActiveFile(filePath);
        }
        this.initFileDoc(filePath, initialContent);
    }

    renameFileDoc(oldPath, newPath, currentContent = '') {
        if (!oldPath || !newPath || oldPath === newPath) return;
        if (this.yDocs.has(oldPath)) {
            this.yDocs.set(newPath, this.yDocs.get(oldPath));
            this.yDocs.delete(oldPath);
        } else if (typeof currentContent === 'string') {
            this.initFileDoc(newPath, currentContent);
        }
        if (this._pendingYjsDeltas && this._pendingYjsDeltas.has(oldPath)) {
            this._pendingYjsDeltas.set(newPath, this._pendingYjsDeltas.get(oldPath));
            this._pendingYjsDeltas.delete(oldPath);
        }
        if (this._latestPendingContent && this._latestPendingContent.has(oldPath)) {
            this._latestPendingContent.set(newPath, this._latestPendingContent.get(oldPath));
            this._latestPendingContent.delete(oldPath);
        }
        if (this.activeFilePath === oldPath) {
            this.clearRemoteCursors();
            this.activeFilePath = newPath;
        }
    }

    attachEditor(editor, handlers = {}) {
        if (this._editorDisposables && this._editorDisposables.length > 0) {
            this._editorDisposables.forEach(d => { try { d.dispose(); } catch (e) {} });
            this._editorDisposables = [];
        }
        this.editor = editor;
        if (!editor) return;

        if (typeof editor.onDidChangeCursorPosition === 'function') {
            this._editorDisposables.push(editor.onDidChangeCursorPosition((e) => {
                if (typeof handlers.onCursorChange === 'function') {
                    handlers.onCursorChange(e);
                }
                if (!this.isApplyingRemote && e && e.position) {
                    const sel = editor.getSelection ? editor.getSelection() : null;
                    const selObj = sel && !sel.isEmpty() ? {
                        startLine: sel.startLineNumber,
                        startCol: sel.startColumn,
                        endLine: sel.endLineNumber,
                        endCol: sel.endColumn
                    } : null;
                    this.sendCursor(e.position.lineNumber, e.position.column, selObj);
                }
            }));
        }

        if (typeof editor.onDidChangeModelContent === 'function') {
            this._editorDisposables.push(editor.onDidChangeModelContent((e) => {
                if (this.isApplyingRemote) {
                    return;
                }
                const currentCode = editor.getValue();
                if (typeof handlers.onContentChange === 'function') {
                    handlers.onContentChange(currentCode, e);
                }
                this.sendCodeUpdate(this.activeFilePath, currentCode, e ? e.changes : null);
            }));
        }

        if (typeof editor.onDidChangeModel === 'function') {
            this._editorDisposables.push(editor.onDidChangeModel(() => {
                this.remoteCursors.clear();
                this.remoteSelections.clear();
            }));
        }
    }

    clearRemoteCursors() {
        if (this.editor && window.monaco) {
            for (const decos of this.remoteCursors.values()) {
                try { this.editor.deltaDecorations(decos, []); } catch (e) {}
            }
            for (const decos of this.remoteSelections.values()) {
                try { this.editor.deltaDecorations(decos, []); } catch (e) {}
            }
        }
        this.remoteCursors.clear();
        this.remoteSelections.clear();
    }

    sendCodeUpdate(filePath, content, changes = null) {
        if (this.isApplyingRemote) {
            return;
        }

        if (this.yjsLoaded && window.Y) {
            try {
                const doc = this._getOrCreateYDoc(filePath, content);
                const yText = doc.getText('monaco');
                doc.transact(() => {
                    if (Array.isArray(changes) && changes.length > 0 && typeof yText.toString === 'function') {
                        // Apply Monaco's incremental deltas in order
                        let appliedAll = true;
                        for (const change of changes) {
                            const start = change.rangeOffset;
                            const delLen = change.rangeLength || 0;
                            if (start < 0 || start + delLen > yText.length) {
                                appliedAll = false;
                                break;
                            }
                            if (delLen > 0) {
                                yText.delete(start, delLen);
                            }
                            if (change.text) {
                                yText.insert(start, change.text);
                            }
                        }
                        if (!appliedAll || yText.toString() !== content) {
                            this._applyMinimalDiffToYText(yText, content);
                        }
                    } else if (yText.toString() !== content) {
                        this._applyMinimalDiffToYText(yText, content);
                    }
                }, 'local');
            } catch (e) {
                console.warn('[CodeSync Collab] Yjs incremental encoding error:', e);
            }
        }

        this._latestPendingContent = this._latestPendingContent || new Map();
        this._latestPendingContent.set(filePath, content);

        clearTimeout(this.codeThrottleTimer);
        this.codeThrottleTimer = setTimeout(() => {
            this._flushCodeUpdate(filePath);
        }, 60);
    }

    initFileDoc(filePath, initialContent = '') {
        if (!filePath || !this.yjsLoaded || !window.Y) return;
        if (!this.yDocs.has(filePath)) {
            this._getOrCreateYDoc(filePath, initialContent);
        }
    }

    _getOrCreateYDoc(filePath, seedContent = null) {
        let doc = this.yDocs.get(filePath);
        if (!doc) {
            if (seedContent === null && typeof this.getFileContent === 'function') {
                const known = this.getFileContent(filePath);
                if (typeof known === 'string') {
                    seedContent = known;
                }
            }
            doc = new window.Y.Doc();
            this._pendingYjsDeltas = this._pendingYjsDeltas || new Map();
            this._pendingYjsDeltas.set(filePath, []);

            // Deterministic initial seed across peers using shared clientID=1
            if (typeof seedContent === 'string' && seedContent.length > 0) {
                const initDoc = new window.Y.Doc();
                initDoc.clientID = 1;
                initDoc.getText('monaco').insert(0, seedContent);
                window.Y.applyUpdate(doc, window.Y.encodeStateAsUpdate(initDoc), 'init');
            }

            doc.on('update', (update, origin) => {
                if (origin === 'local') {
                    const queue = this._pendingYjsDeltas.get(filePath) || [];
                    queue.push(update);
                    this._pendingYjsDeltas.set(filePath, queue);
                }
            });

            this.yDocs.set(filePath, doc);
        }
        return doc;
    }

    _applyMinimalDiffToYText(yText, targetText) {
        const currentText = yText.toString();
        if (currentText === targetText) return;

        let prefix = 0;
        const minLen = Math.min(currentText.length, targetText.length);
        while (prefix < minLen && currentText.charCodeAt(prefix) === targetText.charCodeAt(prefix)) {
            prefix++;
        }

        let oldSuffix = currentText.length;
        let newSuffix = targetText.length;
        while (oldSuffix > prefix && newSuffix > prefix &&
               currentText.charCodeAt(oldSuffix - 1) === targetText.charCodeAt(newSuffix - 1)) {
            oldSuffix--;
            newSuffix--;
        }

        const deleteLen = oldSuffix - prefix;
        if (deleteLen > 0) {
            yText.delete(prefix, deleteLen);
        }
        const insertText = targetText.slice(prefix, newSuffix);
        if (insertText.length > 0) {
            yText.insert(prefix, insertText);
        }
    }

    _flushCodeUpdate(filePath) {
        if (this.isApplyingRemote) {
            return;
        }
        const content = this._latestPendingContent ? this._latestPendingContent.get(filePath) : null;
        let yjsPayload = null;
        let isYjs = false;

        if (this.yjsLoaded && window.Y && this._pendingYjsDeltas) {
            const deltas = this._pendingYjsDeltas.get(filePath);
            if (deltas && deltas.length > 0) {
                try {
                    const mergedDelta = deltas.length === 1 ? deltas[0] : window.Y.mergeUpdates(deltas);
                    yjsPayload = this.uint8ToBase64(mergedDelta);
                    isYjs = true;
                    this._pendingYjsDeltas.set(filePath, []);
                } catch (e) {
                    console.warn('[CodeSync Collab] Yjs delta merge error:', e);
                }
            }
        }

        if (!isYjs && content === null) {
            return;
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

    _isSelfMessage(msg) {
        if (msg && msg.clientId) {
            return msg.clientId === this.clientTabId;
        }
        return !!(this.user && (msg.senderUserId == this.user.id || (msg.senderUsername && msg.senderUsername === this.user.username)));
    }

    _pushStateForLateJoiner() {
        const targetPath = this.activeFilePath;
        if (!targetPath) return;
        let content = null;
        if (this.editor && this.editor.getModel()) {
            content = this.editor.getValue();
        } else if (typeof this.getFileContent === 'function') {
            content = this.getFileContent(targetPath);
        }
        if (typeof content !== 'string') return;
        let yjsPayload = null;
        let isYjs = false;
        if (this.yjsLoaded && window.Y) {
            try {
                const doc = this._getOrCreateYDoc(targetPath, content);
                yjsPayload = this.uint8ToBase64(window.Y.encodeStateAsUpdate(doc));
                isYjs = true;
            } catch (e) {}
        }
        this.send({
            type: 'SYNC_UPDATE',
            roomCode: this.roomCode,
            filePath: targetPath,
            payload: content,
            yjsUpdate: yjsPayload,
            isYjs: isYjs
        });
    }

    handleMessage(msg) {
        if (this._isSelfMessage(msg)) {
            return;
        }
        switch (msg.type) {
            case 'USER_JOINED':
                console.log(`[CodeSync Collab] User joined: ${msg.senderUsername}`);
                this.updatePresence(msg, 'ACTIVE', true);
                if (this.onPresenceChange) this.onPresenceChange(msg, 'JOINED');
                // Share active Yjs/buffer state if peer just arrived (not for synthetic initial peer list missing clientId)
                if (msg.clientId) {
                    clearTimeout(this._lateJoinSyncTimer);
                    this._lateJoinSyncTimer = setTimeout(() => this._pushStateForLateJoiner(), 180);
                }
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

            case 'FILE_TREE_CHANGED':
                if (this.onFileTreeChanged) {
                    this.onFileTreeChanged(msg);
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

    _beginRemoteApply() {
        this._remoteApplyDepth = (this._remoteApplyDepth || 0) + 1;
        this.isApplyingRemote = true;
    }

    _endRemoteApply() {
        this._remoteApplyDepth = Math.max(0, (this._remoteApplyDepth || 1) - 1);
        this.isApplyingRemote = this._remoteApplyDepth > 0;
    }

    applyRemoteUpdate(msg) {
        const filePath = msg.filePath;
        let nextContent = msg.payload;

        this._beginRemoteApply();
        try {
            let yjsDeltaOps = null;

            if (this.yjsLoaded && window.Y && msg.yjsUpdate) {
                try {
                    const seed = (filePath === this.activeFilePath && this.editor)
                        ? this.editor.getValue()
                        : null;
                    const doc = this._getOrCreateYDoc(filePath, seed);
                    const yText = doc.getText('monaco');

                    const observer = (event) => {
                        yjsDeltaOps = event.delta;
                    };
                    yText.observe(observer);
                    try {
                        const update = this.base64ToUint8(msg.yjsUpdate);
                        window.Y.applyUpdate(doc, update, 'remote');
                    } finally {
                        yText.unobserve(observer);
                    }

                    // Always derive merged text from Y.Doc when Yjs CRDT is active
                    nextContent = yText.toString();
                } catch (e) {
                    console.warn('[CodeSync Collab] Yjs remote update application error:', e);
                }
            }

            if (filePath === this.activeFilePath && this.editor && window.monaco && typeof nextContent === 'string') {
                const model = this.editor.getModel();
                if (model) {
                    const currentVal = this.editor.getValue();
                    if (currentVal !== nextContent) {
                        const edits = this._computeIncrementalMonacoEdits(model, currentVal, nextContent, yjsDeltaOps);
                        if (edits.length > 0) {
                            this.editor.executeEdits('collab-remote', edits);
                        }
                    }
                }
            }

            if (this.onRemoteUpdate && typeof nextContent === 'string') {
                this.onRemoteUpdate(filePath, nextContent, msg.senderUsername);
            }
        } finally {
            this._endRemoteApply();
        }
    }

    _computeIncrementalMonacoEdits(model, currentVal, nextContent, yjsDeltaOps) {
        if (Array.isArray(yjsDeltaOps) && yjsDeltaOps.length > 0) {
            const edits = [];
            let offset = 0;
            let simulatedLength = currentVal.length;
            let validOffsets = true;

            for (const op of yjsDeltaOps) {
                if (typeof op.retain === 'number') {
                    offset += op.retain;
                } else if (typeof op.delete === 'number') {
                    if (offset + op.delete > simulatedLength) {
                        validOffsets = false;
                        break;
                    }
                    const startPos = model.getPositionAt(offset);
                    const endPos = model.getPositionAt(offset + op.delete);
                    edits.push({
                        range: new monaco.Range(startPos.lineNumber, startPos.column, endPos.lineNumber, endPos.column),
                        text: '',
                        forceMoveMarkers: true
                    });
                    simulatedLength -= op.delete;
                } else if (typeof op.insert === 'string') {
                    if (offset > simulatedLength) {
                        validOffsets = false;
                        break;
                    }
                    const pos = model.getPositionAt(offset);
                    edits.push({
                        range: new monaco.Range(pos.lineNumber, pos.column, pos.lineNumber, pos.column),
                        text: op.insert,
                        forceMoveMarkers: true
                    });
                    offset += op.insert.length;
                    simulatedLength += op.insert.length;
                }
            }

            if (validOffsets && edits.length > 0) {
                return edits;
            }
        }

        // Minimal prefix/suffix range diff fallback (never replaces full range unless needed)
        let prefix = 0;
        const minLen = Math.min(currentVal.length, nextContent.length);
        while (prefix < minLen && currentVal.charCodeAt(prefix) === nextContent.charCodeAt(prefix)) {
            prefix++;
        }
        let oldSuffix = currentVal.length;
        let newSuffix = nextContent.length;
        while (oldSuffix > prefix && newSuffix > prefix &&
               currentVal.charCodeAt(oldSuffix - 1) === nextContent.charCodeAt(newSuffix - 1)) {
            oldSuffix--;
            newSuffix--;
        }

        const startPos = model.getPositionAt(prefix);
        const endPos = model.getPositionAt(oldSuffix);
        return [{
            range: new monaco.Range(startPos.lineNumber, startPos.column, endPos.lineNumber, endPos.column),
            text: nextContent.slice(prefix, newSuffix),
            forceMoveMarkers: true
        }];
    }

    renderRemoteCursor(msg) {
        const peerKey = msg.senderUserId || msg.clientId;
        if (!peerKey || this._isSelfMessage(msg)) return;
        const userId = peerKey;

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

            // If remote user has text selected (or clear selection highlight if cleared)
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
            } else if (this.remoteSelections.has(userId)) {
                this.editor.deltaDecorations(this.remoteSelections.get(userId), []);
                this.remoteSelections.delete(userId);
            }
        }
    }

    ensureCursorStyle(userId, color, username) {
        const safeUserId = String(userId || '0').replace(/[^A-Za-z0-9_-]/g, '');
        const safeColor = /^#[0-9A-Fa-f]{6}$/.test(color) ? color : '#7138F5';
        const safeUsername = String(username || 'Collaborator')
            .replace(/\\/g, '\\\\')
            .replace(/'/g, "\\'")
            .replace(/[\r\n\u2028\u2029]/g, ' ')
            .replace(/</g, '\\3C ');

        const styleId = `cursor-style-${safeUserId}`;
        if (!document.getElementById(styleId)) {
            const style = document.createElement('style');
            style.id = styleId;
            style.textContent = `
                .remote-caret-${safeUserId} {
                    background-color: ${safeColor} !important;
                    width: 2px !important;
                    position: relative;
                }
                .remote-caret-${safeUserId}::after {
                    content: '${safeUsername}';
                    position: absolute;
                    top: -16px;
                    left: 0;
                    background-color: ${safeColor};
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
                .remote-selection-${safeUserId} {
                    background-color: ${safeColor}26 !important;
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
        if (this._editorDisposables && this._editorDisposables.length > 0) {
            this._editorDisposables.forEach(d => { try { d.dispose(); } catch (e) {} });
            this._editorDisposables = [];
        }
        if (this.socket) {
            this.send({ type: 'LEAVE_ROOM', roomCode: this.roomCode });
            this.socket.close();
        }
    }
}

window.CodeSyncCollaboration = CodeSyncCollaboration;
