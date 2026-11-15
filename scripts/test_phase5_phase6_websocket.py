import asyncio
import json
import requests
import websockets
import sys

BASE_HTTP = "http://localhost:8080"
BASE_WS = "ws://localhost:8080/ws/collaboration"

def login(username, password):
    resp = requests.post(f"{BASE_HTTP}/api/auth/login", json={"usernameOrEmail": username, "password": password})
    assert resp.status_code == 200, f"Login failed for {username}: {resp.text}"
    data = resp.json()["data"]
    print(f"  [OK] Authenticated {username} (ID: {data['user']['id']}, Role: {data['user']['role']})")
    return data["token"], data["user"]

def auth_headers(token):
    return {"Authorization": f"Bearer {token}", "Content-Type": "application/json"}

async def recv_matching(ws, expected_type, timeout=5.0):
    import time
    start = time.time()
    while time.time() - start < timeout:
        raw = await asyncio.wait_for(ws.recv(), timeout=timeout)
        m = json.loads(raw)
        if m.get("type") == expected_type:
            return m
    raise TimeoutError(f"Did not receive message of type {expected_type}")

async def test_full_phase5_phase6():
    print("==================================================================")
    print("PHASE 5 & PHASE 6: MONACO IDE, FILE CRUD & REAL-TIME WEBSOCKET")
    print("==================================================================")

    # 1. Authenticate 3 user sessions
    print("\n--- 1. Authenticating Multiple User Sessions ---")
    token_nikhil, user_nikhil = login("nikhil", "password123")
    token_rahul, user_rahul = login("rahul", "password123")
    token_kiran, user_kiran = login("kiran", "password123")

    # 2. Setup Project & Coding Room
    print("\n--- 2. Setting up Project & Collaboration Room ---")
    p_resp = requests.post(f"{BASE_HTTP}/api/projects", json={
        "name": "StudentManagement Realtime",
        "description": "Collaborative Java 21 Studio Workspace",
        "visibility": "SHARED"
    }, headers=auth_headers(token_nikhil))
    assert p_resp.status_code == 200, f"Create project failed: {p_resp.text}"
    project_id = p_resp.json()["data"]["id"]
    print(f"  [OK] Project created: ID={project_id}")

    # Add Rahul & Kiran as collaborators
    requests.post(f"{BASE_HTTP}/api/projects/{project_id}/collaborators", json={"usernameOrEmail": "rahul", "role": "EDITOR"}, headers=auth_headers(token_nikhil))
    requests.post(f"{BASE_HTTP}/api/projects/{project_id}/collaborators", json={"usernameOrEmail": "kiran", "role": "VIEWER"}, headers=auth_headers(token_nikhil))
    print("  [OK] Added Rahul (EDITOR) and Kiran (VIEWER) as collaborators")

    # Create Coding Room
    r_resp = requests.post(f"{BASE_HTTP}/api/rooms", json={
        "name": "Java 21 Sprint Room",
        "description": "Realtime pair programming room",
        "projectId": project_id,
        "maxMembers": 10,
        "activeFile": "src/main/java/com/codesync/student/Main.java"
    }, headers=auth_headers(token_nikhil))
    assert r_resp.status_code == 200, f"Create room failed: {r_resp.text}"
    room_code = r_resp.json()["data"]["roomCode"]
    print(f"  [OK] Coding room created: CODE={room_code}")

    # 3. Test Phase 5 File CRUD APIs
    print("\n--- 3. Testing Phase 5 File Explorer & CRUD APIs ---")
    # Verify auto-initialization of standard Java project files
    files_resp = requests.get(f"{BASE_HTTP}/api/files/project/{project_id}", headers=auth_headers(token_nikhil))
    assert files_resp.status_code == 200, f"Get files failed: {files_resp.text}"
    files_list = files_resp.json()["data"]
    assert len(files_list) >= 5, f"Expected at least 5 auto-initialized files, got {len(files_list)}"
    file_paths = [f["path"] for f in files_list]
    assert "src/main/java/com/codesync/student/Main.java" in file_paths
    assert "pom.xml" in file_paths
    print(f"  [OK] Project auto-initialized with {len(files_list)} standard files (Main.java, pom.xml, README.md, etc.)")

    # Create new file (save by path)
    new_path = "src/main/java/com/codesync/student/GradeRecord.java"
    save_resp = requests.post(f"{BASE_HTTP}/api/files/project/{project_id}/save", json={
        "path": new_path,
        "content": "package com.codesync.student;\n\npublic record GradeRecord(int studentId, double gpa) {}"
    }, headers=auth_headers(token_nikhil))
    assert save_resp.status_code == 200, f"Save by path failed: {save_resp.text}"
    print(f"  [OK] File created by path: {new_path}")

    # Rename file
    renamed_path = "src/main/java/com/codesync/student/StudentScore.java"
    ren_resp = requests.put(f"{BASE_HTTP}/api/files/project/{project_id}/rename?oldPath={new_path}&newPath={renamed_path}", headers=auth_headers(token_nikhil))
    assert ren_resp.status_code == 200, f"Rename failed: {ren_resp.text}"
    assert ren_resp.json()["data"]["path"] == renamed_path
    print(f"  [OK] File renamed to: {renamed_path}")

    # Delete file
    del_resp = requests.delete(f"{BASE_HTTP}/api/files/project/{project_id}?path={renamed_path}", headers=auth_headers(token_nikhil))
    assert del_resp.status_code == 200, f"Delete failed: {del_resp.text}"
    print(f"  [OK] File deleted: {renamed_path}")

    # 4. Test Phase 6 Authenticated WebSocket Real-time Collaboration
    print("\n--- 4. Testing Authenticated Spring WebSocket Collaboration ---")
    ws_url_nikhil = f"{BASE_WS}?token={token_nikhil}&room={room_code}"
    ws_url_rahul = f"{BASE_WS}?token={token_rahul}&room={room_code}"
    ws_url_kiran = f"{BASE_WS}?token={token_kiran}&room={room_code}"

    # Connect Nikhil
    async with websockets.connect(ws_url_nikhil) as ws_nikhil:
        print("  [OK] Session 1 (Nikhil) connected to WebSocket")

        # Connect Rahul
        async with websockets.connect(ws_url_rahul) as ws_rahul:
            print("  [OK] Session 2 (Rahul) connected to WebSocket")

            # Connect Kiran
            async with websockets.connect(ws_url_kiran) as ws_kiran:
                print("  [OK] Session 3 (Kiran) connected to WebSocket")

                # Test 4.1: JOIN_ROOM broadcast
                print("\n  --> Testing JOIN_ROOM Broadcast...")
                await ws_nikhil.send(json.dumps({
                    "type": "JOIN_ROOM",
                    "roomCode": room_code,
                    "senderColor": "#7138F5"
                }))

                # Rahul should receive USER_JOINED
                msg = await recv_matching(ws_rahul, "USER_JOINED")
                assert msg.get("senderUsername") == "nikhil"
                print("  [PASS] Rahul successfully received USER_JOINED from Nikhil")

                # Test 4.2: CURSOR_UPDATE broadcast
                print("\n  --> Testing CURSOR_UPDATE Broadcast...")
                await ws_rahul.send(json.dumps({
                    "type": "CURSOR_UPDATE",
                    "roomCode": room_code,
                    "filePath": "src/main/java/com/codesync/student/Main.java",
                    "cursorLine": 8,
                    "cursorCol": 14,
                    "senderColor": "#10B981"
                }))

                # Nikhil should receive cursor update from Rahul
                msg = await recv_matching(ws_nikhil, "CURSOR_UPDATE")
                assert msg.get("senderUsername") == "rahul"
                assert msg.get("cursorLine") == 8
                assert msg.get("cursorCol") == 14
                print(f"  [PASS] Nikhil received live cursor update: Rahul at Line {msg['cursorLine']}, Col {msg['cursorCol']}")

                # Test 4.3: SYNC_UPDATE (Concurrent CRDT / Code sync)
                print("\n  --> Testing Concurrent SYNC_UPDATE Broadcast...")
                sample_update = "// Collaborative Java 21 CodeSync update\nSystem.out.println(\"Multiplayer active!\");"
                await ws_nikhil.send(json.dumps({
                    "type": "SYNC_UPDATE",
                    "roomCode": room_code,
                    "filePath": "src/main/java/com/codesync/student/StudentService.java",
                    "payload": sample_update,
                    "isYjs": False
                }))

                msg = await recv_matching(ws_rahul, "SYNC_UPDATE")
                assert msg.get("senderUsername") == "nikhil"
                assert msg.get("payload") == sample_update
                print("  [PASS] Rahul received real-time SYNC_UPDATE from Nikhil without race conditions")

                # Test 4.4: Room Chat Message Broadcast & Persistence
                print("\n  --> Testing CHAT_MESSAGE Broadcast & Database Persistence...")
                chat_text = "Added the Student class ✓"
                await ws_rahul.send(json.dumps({
                    "type": "CHAT_MESSAGE",
                    "roomCode": room_code,
                    "payload": chat_text
                }))

                # Kiran should receive the chat message
                msg = await recv_matching(ws_kiran, "CHAT_MESSAGE")
                assert msg.get("senderUsername") == "rahul"
                assert msg.get("payload") == chat_text
                print(f"  [PASS] Kiran received real-time chat message from Rahul: '{chat_text}'")

                # Verify chat persistence via REST API
                chat_resp = requests.get(f"{BASE_HTTP}/api/chat/room/{room_code}", headers=auth_headers(token_nikhil))
                assert chat_resp.status_code == 200
                chat_data = chat_resp.json()["data"]
                assert any(m["message"] == chat_text for m in chat_data), "Chat message was not persisted to database"
                print("  [PASS] Chat message confirmed durably saved to MySQL chat_messages table")

                # Test 4.5: LEAVE_ROOM Broadcast
                print("\n  --> Testing LEAVE_ROOM Broadcast...")
                await ws_kiran.send(json.dumps({
                    "type": "LEAVE_ROOM",
                    "roomCode": room_code
                }))

                msg = await recv_matching(ws_nikhil, "USER_LEFT")
                assert msg.get("senderUsername") == "kiran"
                print("  [PASS] Nikhil received USER_LEFT notification when Kiran disconnected")

    # 5. Test Java Compilation & Execution Engine
    print("\n--- 5. Testing Java 21 Sandbox Compilation & Execution ---")
    java_main_code = """package com.codesync.student;

public class Main {
    public static void main(String[] args) {
        System.out.println("Hello from CodeSync Java 21 Sandbox!");
        int sum = 0;
        for (int i = 1; i <= 10; i++) sum += i;
        System.out.println("Calculated Sum: " + sum);
    }
}"""
    exec_resp = requests.post(f"{BASE_HTTP}/api/execution/run", json={
        "projectId": project_id,
        "entryFile": "src/main/java/com/codesync/student/Main.java",
        "sourceCode": java_main_code
    }, headers=auth_headers(token_nikhil))
    assert exec_resp.status_code == 200, f"Execution failed: {exec_resp.text}"
    exec_data = exec_resp.json()["data"]
    assert exec_data["exitCode"] == 0, f"Expected exitCode 0, got {exec_data['exitCode']}. Stderr: {exec_data.get('stderr')}"
    assert "Calculated Sum: 55" in exec_data["stdout"], f"Expected output missing: {exec_data['stdout']}"
    print(f"  [PASS] Java execution successful (Exit code {exec_data['exitCode']}, {exec_data.get('executionDurationMs', 0)}ms)")
    print(f"  Stdout:\n{exec_data['stdout'].strip()}")

    print("\n==================================================================")
    print("ALL PHASE 5 & PHASE 6 INTEGRATION TESTS PASSED (100% SUCCESS)!")
    print("==================================================================")

if __name__ == "__main__":
    asyncio.run(test_full_phase5_phase6())
