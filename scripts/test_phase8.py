import requests
import json
import time
import websocket

BASE_URL = "http://localhost:8080"

def test_phase8():
    print("=== Testing Phase 8: Real-Time Chat, Snapshots, Version Timeline, Diff & Restore ===")
    
    # 1. Login
    login_resp = requests.post(f"{BASE_URL}/api/auth/login", json={"usernameOrEmail": "nikhil", "password": "password123"})
    assert login_resp.status_code == 200, f"Login failed: {login_resp.text}"
    token = login_resp.json()["data"]["token"]
    headers = {"Authorization": f"Bearer {token}", "Content-Type": "application/json"}
    print("1. Authenticated successfully as 'nikhil'")

    # 2. Get projects and find a file
    proj_resp = requests.get(f"{BASE_URL}/api/projects", headers=headers)
    assert proj_resp.status_code == 200, f"Failed to get projects: {proj_resp.text}"
    projects = proj_resp.json()["data"]
    project_id = projects[0]["id"]
    print(f"2. Using Project ID: {project_id}")

    files_resp = requests.get(f"{BASE_URL}/api/files/project/{project_id}", headers=headers)
    assert files_resp.status_code == 200, f"Failed to get files: {files_resp.text}"
    files = files_resp.json()["data"]
    target_file = next((f for f in files if not f.get("isDirectory")), None)
    assert target_file is not None, "No non-directory file found"
    file_id = target_file["id"]
    file_path = target_file["path"]
    print(f"3. Using File: '{target_file['name']}' (ID: {file_id}, Path: {file_path})")

    # 3. Create Snapshots
    content_v1 = "public class Student {\n    private String name;\n    public Student(String name) { this.name = name; }\n}"
    snap1_resp = requests.post(f"{BASE_URL}/api/versions/snapshot", headers=headers, json={
        "fileId": file_id,
        "commitMessage": "Initial student class structure",
        "content": content_v1
    })
    assert snap1_resp.status_code == 200, f"Snapshot 1 failed: {snap1_resp.text}"
    snap1 = snap1_resp.json()["data"]
    v1_num = snap1["versionNumber"]
    v1_id = snap1["id"]
    print(f"4. Created Snapshot v{v1_num} (ID: {v1_id}): '{snap1['commitMessage']}'")

    content_v2 = "public class Student {\n    private String name;\n    private int age;\n    public Student(String name, int age) {\n        this.name = name;\n        this.age = age;\n    }\n    public String getName() { return name; }\n}"
    snap2_resp = requests.post(f"{BASE_URL}/api/versions/snapshot", headers=headers, json={
        "fileId": file_id,
        "commitMessage": "Added age field and getName getter",
        "content": content_v2
    })
    assert snap2_resp.status_code == 200, f"Snapshot 2 failed: {snap2_resp.text}"
    snap2 = snap2_resp.json()["data"]
    v2_num = snap2["versionNumber"]
    v2_id = snap2["id"]
    print(f"5. Created Snapshot v{v2_num} (ID: {v2_id}): '{snap2['commitMessage']}'")

    # 4. Get Version Timeline
    timeline_resp = requests.get(f"{BASE_URL}/api/versions/file/{file_id}", headers=headers)
    assert timeline_resp.status_code == 200, f"Get timeline failed: {timeline_resp.text}"
    timeline = timeline_resp.json()["data"]
    assert len(timeline) >= 2, f"Expected at least 2 versions, got {len(timeline)}"
    print(f"6. Retrieved Version Timeline: {len(timeline)} versions found")
    print(f"   Latest: v{timeline[0]['versionNumber']} - '{timeline[0]['commitMessage']}' by {timeline[0]['author']['username']}")

    # 5. Compare Versions (v1 vs v2)
    diff_resp = requests.get(f"{BASE_URL}/api/versions/file/{file_id}/compare?oldVersion={v1_num}&newVersion={v2_num}", headers=headers)
    assert diff_resp.status_code == 200, f"Compare failed: {diff_resp.text}"
    diff_data = diff_resp.json()["data"]
    diff_lines = diff_data["diffLines"]
    print(f"7. Diff Comparison (v{v1_num} -> v{v2_num}):")
    print(f"   Total Added: {diff_data['totalAdded']}, Total Deleted: {diff_data['totalDeleted']}, Diff Lines: {len(diff_lines)}")
    has_added = any(dl["type"] == "ADDED" for dl in diff_lines)
    assert has_added, "Diff comparison should have ADDED lines"
    print("   Sample diff line:", diff_lines[0])

    # 6. Restore Version (Restore to v1)
    restore_resp = requests.post(f"{BASE_URL}/api/versions/{v1_id}/restore", headers=headers)
    assert restore_resp.status_code == 200, f"Restore failed: {restore_resp.text}"
    restored_file = restore_resp.json()["data"]
    assert restored_file["content"] == content_v1, "File content should match v1 content"
    print(f"8. Restored file to v{v1_num}! Verified content matches initial snapshot.")

    # Check that a new restore snapshot was logged
    timeline_after = requests.get(f"{BASE_URL}/api/versions/file/{file_id}", headers=headers).json()["data"]
    assert len(timeline_after) == len(timeline) + 1, "A new restore snapshot should have been recorded"
    print(f"   Restore snapshot recorded: v{timeline_after[0]['versionNumber']} - '{timeline_after[0]['commitMessage']}'")

    # 7. Test Real-Time Room Chat REST API
    # Create or get room
    rooms_resp = requests.get(f"{BASE_URL}/api/rooms", headers=headers)
    assert rooms_resp.status_code == 200, f"Get rooms failed: {rooms_resp.text}"
    rooms = rooms_resp.json()["data"]
    room_code = rooms[0]["roomCode"] if rooms else None
    if not room_code:
        create_room_resp = requests.post(f"{BASE_URL}/api/rooms", headers=headers, json={
            "projectId": project_id,
            "name": "Phase 8 Chat Test Room"
        })
        assert create_room_resp.status_code == 200
        room_code = create_room_resp.json()["data"]["roomCode"]
    print(f"9. Using Room Code: {room_code}")

    post_chat_resp = requests.post(f"{BASE_URL}/api/chat/room/{room_code}", headers=headers, json={
        "message": "Hello from Phase 8 automated test!",
        "messageType": "TEXT"
    })
    assert post_chat_resp.status_code == 200, f"Post chat failed: {post_chat_resp.text}"
    chat_msg = post_chat_resp.json()["data"]
    print(f"10. Posted Chat Message: '{chat_msg['message']}' by {chat_msg['user']['username']}")

    get_chat_resp = requests.get(f"{BASE_URL}/api/chat/room/{room_code}", headers=headers)
    assert get_chat_resp.status_code == 200, f"Get chat failed: {get_chat_resp.text}"
    chat_history = get_chat_resp.json()["data"]
    assert len(chat_history) > 0, "Chat history should contain messages"
    assert any(m["message"] == "Hello from Phase 8 automated test!" for m in chat_history)
    print(f"11. Retrieved Chat History: {len(chat_history)} messages in room {room_code}")

    # 8. Test WebSocket Chat Message
    ws_url = f"ws://localhost:8080/ws/collaboration?token={token}&room={room_code}"
    ws = websocket.create_connection(ws_url, timeout=5)
    ws_chat_payload = {
        "type": "CHAT_MESSAGE",
        "roomCode": room_code,
        "payload": "Real-time WebSocket chat test message!"
    }
    ws.send(json.dumps(ws_chat_payload))
    print("12. Sent CHAT_MESSAGE over WebSocket")
    time.sleep(0.5)
    ws.close()

    # Verify WS message was persisted in DB
    verify_chat_resp = requests.get(f"{BASE_URL}/api/chat/room/{room_code}", headers=headers)
    assert verify_chat_resp.status_code == 200
    all_msgs = [m["message"] for m in verify_chat_resp.json()["data"]]
    assert "Real-time WebSocket chat test message!" in all_msgs, "WebSocket message should be persisted"
    print("13. Verified WebSocket chat message was successfully persisted in MySQL chat log!")

    print("\n>>> ALL PHASE 8 TESTS PASSED SUCCESSFULLY! <<<\n")

if __name__ == "__main__":
    test_phase8()
