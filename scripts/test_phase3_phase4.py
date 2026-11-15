import time
import requests
import sys

BASE_URL = "http://localhost:8080"

def wait_for_server(timeout=30):
    print("Waiting for Spring Boot backend to become ready on http://localhost:8080...")
    start = time.time()
    while time.time() - start < timeout:
        try:
            r = requests.get(f"{BASE_URL}/api/dashboard", timeout=2)
            # If we get 401 Unauthorized or 200, server is up and listening!
            if r.status_code in [200, 401, 403]:
                print(f"Backend is READY! (status {r.status_code})")
                return True
        except Exception:
            pass
        time.sleep(1)
    print("Timed out waiting for server.")
    return False

def login(username, password):
    resp = requests.post(f"{BASE_URL}/api/auth/login", json={"usernameOrEmail": username, "password": password})
    assert resp.status_code == 200, f"Login failed for {username}: {resp.text}"
    data = resp.json()["data"]
    token = data["token"]
    user = data["user"]
    print(f"Authenticated as {username} (ID: {user['id']}, Role: {user['role']})")
    return token, user

def auth_headers(token):
    return {"Authorization": f"Bearer {token}", "Content-Type": "application/json"}

def test_phase3_and_phase4():
    if not wait_for_server():
        sys.exit(1)

    print("\n==========================================")
    print("PHASE 3: PROJECT MANAGEMENT & DASHBOARD TEST")
    print("==========================================")

    # 1. Login with 3 accounts
    token_nikhil, user_nikhil = login("nikhil", "password123")
    token_rahul, user_rahul = login("rahul", "password123")
    token_kiran, user_kiran = login("kiran", "password123")

    # 2. Check Dashboard initial metrics
    dash_resp = requests.get(f"{BASE_URL}/api/dashboard", headers=auth_headers(token_nikhil))
    assert dash_resp.status_code == 200, f"Dashboard failed: {dash_resp.text}"
    dash_data = dash_resp.json()["data"]
    print(f"Initial Dashboard Stats: totalProjects={dash_data['totalProjects']}, activeRooms={dash_data['activeRooms']}, totalCollaborators={dash_data['totalCollaborators']}")
    assert "recentProjects" in dash_data
    assert "recentActivities" in dash_data

    # 3. Create Project as Nikhil
    create_proj_payload = {
        "name": "Phase3MultiplayerProject",
        "description": "Collaborative real-time Java test workspace",
        "visibility": "SHARED"
    }
    proj_resp = requests.post(f"{BASE_URL}/api/projects", json=create_proj_payload, headers=auth_headers(token_nikhil))
    assert proj_resp.status_code == 200, f"Create project failed: {proj_resp.text}"
    proj = proj_resp.json()["data"]
    proj_id = proj["id"]
    print(f"Created project: ID={proj_id}, Name={proj['name']}, Visibility={proj['visibility']}")

    # 4. Update Project Details
    update_payload = {
        "name": "Phase3MultiplayerProject-Updated",
        "description": "Updated collaborative real-time Java workspace",
        "visibility": "SHARED"
    }
    update_resp = requests.put(f"{BASE_URL}/api/projects/{proj_id}", json=update_payload, headers=auth_headers(token_nikhil))
    assert update_resp.status_code == 200, f"Update project failed: {update_resp.text}"
    updated_proj = update_resp.json()["data"]
    assert updated_proj["name"] == "Phase3MultiplayerProject-Updated"
    print(f"Updated project name to: {updated_proj['name']}")

    # 5. Add Collaborator (Rahul as EDITOR)
    add_collab_resp = requests.post(
        f"{BASE_URL}/api/projects/{proj_id}/collaborators",
        json={"usernameOrEmail": "rahul", "role": "EDITOR"},
        headers=auth_headers(token_nikhil)
    )
    assert add_collab_resp.status_code == 200, f"Add collaborator Rahul failed: {add_collab_resp.text}"
    print("Added Rahul as EDITOR")

    # 6. Add Collaborator (Kiran as VIEWER)
    add_collab_resp2 = requests.post(
        f"{BASE_URL}/api/projects/{proj_id}/collaborators",
        json={"usernameOrEmail": "kiran", "role": "VIEWER"},
        headers=auth_headers(token_nikhil)
    )
    assert add_collab_resp2.status_code == 200, f"Add collaborator Kiran failed: {add_collab_resp2.text}"
    print("Added Kiran as VIEWER")

    # 7. Verify Collaborators in Project Details
    get_proj_resp = requests.get(f"{BASE_URL}/api/projects/{proj_id}", headers=auth_headers(token_nikhil))
    assert get_proj_resp.status_code == 200
    p_data = get_proj_resp.json()["data"]
    collabs = p_data["activeCollaborators"]
    collab_names = [c["username"] for c in collabs]
    assert "nikhil" in collab_names and "rahul" in collab_names and "kiran" in collab_names
    print(f"Verified {len(collabs)} collaborators on project: {collab_names}")

    # 8. Update Collaborator Role (Kiran changed from VIEWER to EDITOR)
    role_change_resp = requests.put(
        f"{BASE_URL}/api/projects/{proj_id}/collaborators/{user_kiran['id']}",
        json={"role": "EDITOR"},
        headers=auth_headers(token_nikhil)
    )
    assert role_change_resp.status_code == 200, f"Role update failed: {role_change_resp.text}"
    print(f"Updated Kiran's role to EDITOR")

    # 9. Verify Shared Projects Endpoint as Rahul & Kiran
    shared_rahul_resp = requests.get(f"{BASE_URL}/api/projects/shared", headers=auth_headers(token_rahul))
    assert shared_rahul_resp.status_code == 200
    shared_rahul_ids = [p["id"] for p in shared_rahul_resp.json()["data"]]
    assert proj_id in shared_rahul_ids, f"Project {proj_id} not found in Rahul's shared list"
    print(f"Verified project appears in Rahul's Shared with Me list")

    # 10. Archive and Unarchive Project
    archive_resp = requests.put(f"{BASE_URL}/api/projects/{proj_id}/archive?archive=true", headers=auth_headers(token_nikhil))
    assert archive_resp.status_code == 200
    assert archive_resp.json()["data"]["isArchived"] is True
    print(f"Archived project successfully")

    unarchive_resp = requests.put(f"{BASE_URL}/api/projects/{proj_id}/archive?archive=false", headers=auth_headers(token_nikhil))
    assert unarchive_resp.status_code == 200
    assert unarchive_resp.json()["data"]["isArchived"] is False
    print(f"Restored/Unarchived project successfully")

    # 11. Verify Activity Feed on Dashboard
    dash_after = requests.get(f"{BASE_URL}/api/dashboard", headers=auth_headers(token_nikhil)).json()["data"]
    actions = [a["action"] for a in dash_after["recentActivities"]]
    print(f"Recent Dashboard Activities captured: {actions[:6]}")
    assert any("PROJECT" in a or "COLLABORATOR" in a or "ROLE" in a for a in actions), "Activities were not logged"

    print("\n==========================================")
    print("PHASE 4: CODING ROOMS & MULTI-USER REAL-TIME TEST")
    print("==========================================")

    # 12. Create Coding Room as Nikhil
    create_room_payload = {
        "name": "Phase4LiveRoom",
        "description": "Multi-user coding room for sprint testing",
        "projectId": proj_id,
        "maxMembers": 8,
        "activeFile": "src/main/java/com/codesync/student/Main.java"
    }
    room_resp = requests.post(f"{BASE_URL}/api/rooms", json=create_room_payload, headers=auth_headers(token_nikhil))
    assert room_resp.status_code == 200, f"Create room failed: {room_resp.text}"
    room = room_resp.json()["data"]
    room_code = room["roomCode"]
    invite_token = room["inviteToken"]
    print(f"Created Coding Room: Code={room_code}, InviteToken={invite_token}, Host={room['hostUser']['username']}")
    assert room["onlineMembersCount"] == 1

    # 13. Preview Room by Invite Token
    preview_resp = requests.get(f"{BASE_URL}/api/rooms/invite/{invite_token}", headers=auth_headers(token_rahul))
    assert preview_resp.status_code == 200
    assert preview_resp.json()["data"]["roomCode"] == room_code
    print(f"Verified room lookup via invite token")

    # 14. Rahul joins via Invite Token
    join_invite_resp = requests.post(f"{BASE_URL}/api/rooms/invite/{invite_token}/join", headers=auth_headers(token_rahul))
    assert join_invite_resp.status_code == 200, f"Rahul join by invite failed: {join_invite_resp.text}"
    print("Rahul joined coding room via invite token")

    # 15. Kiran joins via Room Code
    join_code_resp = requests.post(f"{BASE_URL}/api/rooms/{room_code}/join", headers=auth_headers(token_kiran))
    assert join_code_resp.status_code == 200, f"Kiran join by code failed: {join_code_resp.text}"
    print("Kiran joined coding room via room code")

    # 16. Verify 3 Online Members in Room
    get_room_resp = requests.get(f"{BASE_URL}/api/rooms/{room_code}", headers=auth_headers(token_nikhil))
    assert get_room_resp.status_code == 200
    room_details = get_room_resp.json()["data"]
    assert room_details["onlineMembersCount"] == 3, f"Expected 3 members, got {room_details['onlineMembersCount']}"
    members = room_details["members"]
    member_usernames = [m["username"] for m in members]
    print(f"Online members ({room_details['onlineMembersCount']}): {member_usernames}")

    # 17. Rahul updates cursor position
    cursor_resp1 = requests.post(
        f"{BASE_URL}/api/rooms/{room_code}/cursor",
        json={"line": 14, "col": 12},
        headers=auth_headers(token_rahul)
    )
    assert cursor_resp1.status_code == 200
    print("Rahul sent cursor update (Ln 14, Col 12)")

    # 18. Kiran updates cursor position
    cursor_resp2 = requests.post(
        f"{BASE_URL}/api/rooms/{room_code}/cursor",
        json={"line": 28, "col": 5},
        headers=auth_headers(token_kiran)
    )
    assert cursor_resp2.status_code == 200
    print("Kiran sent cursor update (Ln 28, Col 5)")

    # 19. Host updates member room role (Kiran set to VIEWER)
    room_role_resp = requests.put(
        f"{BASE_URL}/api/rooms/{room_code}/members/{user_kiran['id']}/role",
        json={"role": "VIEWER"},
        headers=auth_headers(token_nikhil)
    )
    assert room_role_resp.status_code == 200
    print("Host set Kiran's room role to VIEWER")

    # 20. Host revokes/regenerates invite token
    revoke_resp = requests.post(f"{BASE_URL}/api/rooms/{room_code}/revoke-invite", headers=auth_headers(token_nikhil))
    assert revoke_resp.status_code == 200
    new_token = revoke_resp.json()["data"]["inviteToken"]
    assert new_token != invite_token, "Invite token was not regenerated"
    print(f"Regenerated invite token: {new_token}")

    # 21. Kiran leaves the room
    leave_resp = requests.post(f"{BASE_URL}/api/rooms/{room_code}/leave", headers=auth_headers(token_kiran))
    assert leave_resp.status_code == 200
    get_room_after_leave = requests.get(f"{BASE_URL}/api/rooms/{room_code}", headers=auth_headers(token_nikhil)).json()["data"]
    assert get_room_after_leave["onlineMembersCount"] == 2
    print(f"Kiran left room. Online count now: {get_room_after_leave['onlineMembersCount']}")

    # 22. Clean up: Delete project (cascades to coding rooms)
    del_resp = requests.delete(f"{BASE_URL}/api/projects/{proj_id}", headers=auth_headers(token_nikhil))
    assert del_resp.status_code == 200
    print(f"Cleaned up test project {proj_id}")

    print("\n==========================================")
    print("ALL TESTS PASSED SUCCESSFULLY! (PHASE 3 & PHASE 4 VERIFIED)")
    print("==========================================")

if __name__ == "__main__":
    test_phase3_and_phase4()
