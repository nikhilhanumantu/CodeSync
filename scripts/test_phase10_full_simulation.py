import requests
import json
import time
import websocket

BASE_URL = "http://localhost:8080"

def test_full_simulation():
    print("=========================================================================")
    print("  PHASE 10: END-TO-END MULTI-USER COLLABORATION & INTEGRATION TEST")
    print("=========================================================================\n")

    # 1. Authenticate 3 users
    users = {}
    for uname, pwd in [("nikhil", "password123"), ("rahul", "password123"), ("kiran", "password123")]:
        r = requests.post(f"{BASE_URL}/api/auth/login", json={"usernameOrEmail": uname, "password": pwd})
        assert r.status_code == 200, f"Failed to login {uname}: {r.text}"
        token = r.json()["data"]["token"]
        user_info = r.json()["data"]["user"]
        users[uname] = {
            "token": token,
            "user": user_info,
            "headers": {"Authorization": f"Bearer {token}", "Content-Type": "application/json"}
        }
        print(f"✓ Authenticated '{uname}' (ID: {user_info['id']}, Role: {user_info['role']})")

    # 2. Project Creation by Nikhil
    p_resp = requests.post(f"{BASE_URL}/api/projects", headers=users["nikhil"]["headers"], json={
        "name": "CodeSync-Phase10-Enterprise",
        "description": "Production collaborative Java 21 project",
        "visibility": "SHARED"
    })
    assert p_resp.status_code == 200, f"Failed to create project: {p_resp.text}"
    project = p_resp.json()["data"]
    project_id = project["id"]
    print(f"\n✓ 1. Project created: '{project['name']}' (ID: {project_id})")

    # 3. Add Rahul as EDITOR and Kiran as VIEWER
    add_rahul = requests.post(f"{BASE_URL}/api/projects/{project_id}/collaborators", headers=users["nikhil"]["headers"], json={
        "usernameOrEmail": "rahul",
        "role": "EDITOR"
    })
    assert add_rahul.status_code == 200, f"Add rahul failed: {add_rahul.status_code} - {add_rahul.text}"
    add_kiran = requests.post(f"{BASE_URL}/api/projects/{project_id}/collaborators", headers=users["nikhil"]["headers"], json={
        "usernameOrEmail": "kiran",
        "role": "VIEWER"
    })
    assert add_kiran.status_code == 200, f"Add kiran failed: {add_kiran.status_code} - {add_kiran.text}"
    print("✓ 2. Added Rahul (EDITOR) and Kiran (VIEWER) as collaborators")

    # 4. Create Coding Room
    room_resp = requests.post(f"{BASE_URL}/api/rooms", headers=users["nikhil"]["headers"], json={
        "projectId": project_id,
        "name": "Phase 10 Sprint Room",
        "description": "Multi-session testing room"
    })
    assert room_resp.status_code == 200
    room = room_resp.json()["data"]
    room_code = room["roomCode"]
    invite_token = room["inviteToken"]
    print(f"✓ 3. Coding room created: RoomCode='{room_code}', InviteToken='{invite_token[:12]}...'")

    # 5. Connect all 3 users to WebSocket room
    ws_nikhil = websocket.create_connection(f"ws://localhost:8080/ws/collaboration?token={users['nikhil']['token']}&room={room_code}", timeout=5)
    ws_rahul = websocket.create_connection(f"ws://localhost:8080/ws/collaboration?token={users['rahul']['token']}&room={room_code}", timeout=5)
    ws_kiran = websocket.create_connection(f"ws://localhost:8080/ws/collaboration?token={users['kiran']['token']}&room={room_code}", timeout=5)
    print("✓ 4. All 3 WebSocket developer sessions connected to room in parallel")

    time.sleep(0.3)

    # 6. Live Cursor Updates
    ws_rahul.send(json.dumps({
        "type": "CURSOR_UPDATE",
        "roomCode": room_code,
        "filePath": "src/main/java/com/codesync/student/Main.java",
        "cursorLine": 12,
        "cursorCol": 18
    }))
    print("✓ 5. Rahul broadcast live cursor position: Ln 12, Col 18")

    ws_kiran.send(json.dumps({
        "type": "CURSOR_UPDATE",
        "roomCode": room_code,
        "filePath": "src/main/java/com/codesync/student/Main.java",
        "cursorLine": 5,
        "cursorCol": 2
    }))
    print("✓ 6. Kiran broadcast live cursor position: Ln 5, Col 2")

    # 7. Real-Time Document Synchronization
    updated_code = """package com.codesync.student;

public class Main {
    public static void main(String[] args) {
        System.out.println("=== CodeSync Phase 10 Production Suite ===");
        System.out.println("Active Collaborators: Nikhil, Rahul, Kiran");
        Student student = new Student(101, "Nikhil Hanumantu", "Computer Science", 3.92);
        System.out.println("Student Verified: " + student.getName() + " | GPA: " + student.getGpa() + " | Dept: " + student.getDepartment());
    }
}
"""
    ws_rahul.send(json.dumps({
        "type": "SYNC_UPDATE",
        "roomCode": room_code,
        "filePath": "src/main/java/com/codesync/student/Main.java",
        "payload": updated_code
    }))
    print("✓ 7. Rahul broadcast SYNC_UPDATE with updated Student class implementation")

    # 8. Real-Time Room Chat
    ws_kiran.send(json.dumps({
        "type": "CHAT_MESSAGE",
        "roomCode": room_code,
        "payload": "Reviewed the new student validation logic, looks great for deployment! 🚀"
    }))
    print("✓ 8. Kiran sent real-time chat message via WebSocket")

    time.sleep(0.5)

    # Verify chat was persisted in database
    chat_resp = requests.get(f"{BASE_URL}/api/chat/room/{room_code}", headers=users["nikhil"]["headers"])
    assert chat_resp.status_code == 200
    chat_msgs = chat_resp.json()["data"]
    assert any("Reviewed the new student validation logic" in m["message"] for m in chat_msgs)
    print(f"✓ 9. Verified Kiran's chat message is durably stored in MySQL ({len(chat_msgs)} messages in room)")

    # 9. Document Snapshot Creation
    files_resp = requests.get(f"{BASE_URL}/api/files/project/{project_id}", headers=users["nikhil"]["headers"])
    files = files_resp.json()["data"]
    main_file = next(f for f in files if f["name"] == "Main.java")
    file_id = main_file["id"]

    snap_resp = requests.post(f"{BASE_URL}/api/versions/snapshot", headers=users["nikhil"]["headers"], json={
        "fileId": file_id,
        "commitMessage": "Phase 10: Validated multi-session collaborative student suite",
        "content": updated_code
    })
    assert snap_resp.status_code == 200
    snap = snap_resp.json()["data"]
    print(f"✓ 10. Created Version Snapshot: v{snap['versionNumber']} - '{snap['commitMessage']}'")

    # 10. Isolated Java 21 Sandbox Execution
    run_resp = requests.post(f"{BASE_URL}/api/execution/run", headers=users["nikhil"]["headers"], json={
        "projectId": project_id,
        "entryFile": "src/main/java/com/codesync/student/Main.java",
        "sourceCode": updated_code
    })
    assert run_resp.status_code == 200, f"Execution failed: {run_resp.text}"
    exec_data = run_resp.json()["data"]
    if exec_data["status"] != "COMPLETED" or exec_data["exitCode"] != 0:
        print("Execution failed data:", exec_data)
    assert exec_data["status"] == "COMPLETED" and exec_data["exitCode"] == 0
    print(f"✓ 11. Java 21 Sandbox execution COMPLETED (Exit Code 0, Duration {exec_data['executionDurationMs']}ms)")
    print("      Execution Output:")
    for line in exec_data["stdout"].strip().splitlines():
        print(f"        {line}")

    # 11. Clean up WebSocket connections
    ws_nikhil.close()
    ws_rahul.close()
    ws_kiran.close()
    print("✓ 12. Multi-user WebSocket sessions closed cleanly")

    print("\n=========================================================================")
    print("  PHASE 10 MULTI-USER COLLABORATION TEST PASSED (100% SUCCESS)!")
    print("=========================================================================\n")

if __name__ == "__main__":
    test_full_simulation()
