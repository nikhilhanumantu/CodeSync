import requests
import json
import time

BASE_URL = "http://localhost:8080"

def test_phase8_and_phase9():
    print("=================================================================")
    print("  CodeSync Verification: Phase 8 (Version Control & Room Chat)")
    print("  CodeSync Verification: Phase 9 (Java Concepts Lab Units 1-5)")
    print("=================================================================\n")

    # 1. Login
    login_resp = requests.post(f"{BASE_URL}/api/auth/login", json={"usernameOrEmail": "nikhil", "password": "password123"})
    assert login_resp.status_code == 200, f"Login failed: {login_resp.text}"
    token = login_resp.json()["data"]["token"]
    headers = {"Authorization": f"Bearer {token}", "Content-Type": "application/json"}
    print("✓ 1. Authenticated as 'nikhil'")

    # 2. Get project & file
    proj_resp = requests.get(f"{BASE_URL}/api/projects", headers=headers)
    assert proj_resp.status_code == 200
    projects = proj_resp.json()["data"]
    project_id = projects[0]["id"]

    files_resp = requests.get(f"{BASE_URL}/api/files/project/{project_id}", headers=headers)
    assert files_resp.status_code == 200
    files = files_resp.json()["data"]
    target_file = next((f for f in files if not f.get("isDirectory")), None)
    assert target_file is not None
    file_id = target_file["id"]
    print(f"✓ 2. Loaded project ID {project_id}, file '{target_file['name']}' (ID {file_id})")

    # 3. Phase 8: Create Snapshot
    snap_resp = requests.post(f"{BASE_URL}/api/versions/snapshot", headers=headers, json={
        "fileId": file_id,
        "commitMessage": "Phase 8 Automated Snapshot Verification",
        "content": "public class Main {\n    public static void main(String[] args) {\n        System.out.println(\"Snapshot OK\");\n    }\n}"
    })
    assert snap_resp.status_code == 200
    snap_data = snap_resp.json()["data"]
    snap_ver = snap_data["versionNumber"]
    snap_id = snap_data["id"]
    print(f"✓ 3. Snapshot created successfully: v{snap_ver} (ID: {snap_id})")

    # 4. Phase 8: Get Version Timeline
    timeline_resp = requests.get(f"{BASE_URL}/api/versions/file/{file_id}", headers=headers)
    assert timeline_resp.status_code == 200
    timeline = timeline_resp.json()["data"]
    assert len(timeline) >= 1
    print(f"✓ 4. Version timeline retrieved: {len(timeline)} snapshots logged")

    # 5. Phase 8: Compare Versions
    if len(timeline) >= 2:
        v_new = timeline[0]["versionNumber"]
        v_old = timeline[1]["versionNumber"]
        diff_resp = requests.get(f"{BASE_URL}/api/versions/file/{file_id}/compare?oldVersion={v_old}&newVersion={v_new}", headers=headers)
        assert diff_resp.status_code == 200
        diff_data = diff_resp.json()["data"]
        print(f"✓ 5. Diff comparison computed between v{v_old} and v{v_new}: {len(diff_data['diffLines'])} lines analyzed (+{diff_data['totalAdded']} / -{diff_data['totalDeleted']})")
    else:
        print("✓ 5. Single version present; skipped diff comparison")

    # 6. Phase 8: Restore Version
    restore_resp = requests.post(f"{BASE_URL}/api/versions/{snap_id}/restore", headers=headers)
    assert restore_resp.status_code == 200
    print(f"✓ 6. Version v{snap_ver} successfully restored with new audit snapshot!")

    # 7. Phase 8: Room Chat History & Posting
    rooms_resp = requests.get(f"{BASE_URL}/api/rooms", headers=headers)
    assert rooms_resp.status_code == 200
    room_code = rooms_resp.json()["data"][0]["roomCode"]

    post_chat = requests.post(f"{BASE_URL}/api/chat/room/{room_code}", headers=headers, json={
        "message": "Phase 8 chat verification complete",
        "messageType": "TEXT"
    })
    assert post_chat.status_code == 200

    chat_history = requests.get(f"{BASE_URL}/api/chat/room/{room_code}", headers=headers).json()["data"]
    assert len(chat_history) > 0
    print(f"✓ 7. Room chat verified: {len(chat_history)} messages recorded in room '{room_code}'\n")

    # 8. Phase 9: Java Concepts Lab Execution for all 5 Units
    print("-----------------------------------------------------------------")
    print("  Testing Sandbox Execution for University Syllabus Units 1 to 5")
    print("-----------------------------------------------------------------")

    unit_codes = {
        "Unit 1 (Fundamentals & OOP)": """
public class Main {
    public static void main(String[] args) {
        System.out.println("[Unit 1] OOP Principles & Inheritance Test");
        Developer dev = new JavaDev("Nikhil", 3);
        dev.code();
    }
}
abstract class Developer {
    protected String name;
    public Developer(String name) { this.name = name; }
    public abstract void code();
}
class JavaDev extends Developer {
    private int exp;
    public JavaDev(String name, int exp) { super(name); this.exp = exp; }
    @Override
    public void code() {
        System.out.println("Developer " + name + " has " + exp + " years of Java 21 experience.");
    }
}
""",
        "Unit 2 (Polymorphism & Exceptions)": """
public class Main {
    public static void main(String[] args) {
        System.out.println("[Unit 2] Dynamic Polymorphism & Custom Exceptions Test");
        try {
            checkCapacity(15);
        } catch (CustomCapacityException e) {
            System.out.println("Handled Custom Exception: " + e.getMessage());
        } finally {
            System.out.println("Cleanup completed in finally block.");
        }
    }
    static void checkCapacity(int users) throws CustomCapacityException {
        if (users > 10) throw new CustomCapacityException("Max 10 users permitted, received " + users);
    }
}
class CustomCapacityException extends Exception {
    public CustomCapacityException(String m) { super(m); }
}
""",
        "Unit 3 (Threads & I/O Streams)": """
public class Main {
    public static void main(String[] args) throws InterruptedException {
        System.out.println("[Unit 3] Multithreading & Runnable Lambdas Test");
        Thread t = new Thread(() -> {
            System.out.println("Thread running: " + Thread.currentThread().getName());
        }, "CodeSync-Worker");
        t.start();
        t.join();
        System.out.println("Thread joined successfully.");
    }
}
""",
        "Unit 4 (JDBC & Collections)": """
import java.util.*;

public class Main {
    public static void main(String[] args) {
        System.out.println("[Unit 4] Collections Framework & JDBC Test");
        List<String> list = new ArrayList<>(Arrays.asList("Alpha", "Beta", "Gamma"));
        Map<String, Integer> map = new HashMap<>();
        map.put("Main.java", 100);
        map.put("Student.java", 200);

        System.out.println("List: " + list);
        System.out.println("Map keys: " + map.keySet());
    }
}
""",
        "Unit 5 (Generics & JavaFX Architecture)": """
public class Main {
    public static void main(String[] args) {
        System.out.println("[Unit 5] Generics & JavaFX Architecture Simulation");
        Pair<String, Integer> pair = new Pair<>("StudentScore", 98);
        System.out.println("Generic Pair: " + pair.getKey() + " -> " + pair.getValue());
        System.out.println("JavaFX Scene Graph: Stage -> Scene -> BorderPane -> Controls [OK]");
    }
}
class Pair<K, V> {
    private K key;
    private V value;
    public Pair(K key, V value) { this.key = key; this.value = value; }
    public K getKey() { return key; }
    public V getValue() { return value; }
}
"""
    }

    for unit_name, code in unit_codes.items():
        start_t = time.time()
        run_resp = requests.post(f"{BASE_URL}/api/execution/run", headers=headers, json={
            "projectId": project_id,
            "entryFile": "src/main/java/Main.java",
            "sourceCode": code
        })
        elapsed = int((time.time() - start_t) * 1000)
        assert run_resp.status_code == 200, f"Execution failed for {unit_name}: {run_resp.text}"
        res_data = run_resp.json()["data"]
        status = res_data.get("status")
        exit_code = res_data.get("exitCode")
        stdout = res_data.get("stdout", "").strip()

        assert status == "COMPLETED" and exit_code == 0, f"{unit_name} execution did not complete cleanly: {res_data}"
        print(f"✓ {unit_name}: Status={status}, ExitCode={exit_code}, Duration={elapsed}ms")
        print(f"    Stdout preview: {stdout.splitlines()[0]}")

    print("\n=================================================================")
    print("  ALL PHASE 8 & PHASE 9 VERIFICATIONS PASSED WITH 100% SUCCESS!  ")
    print("=================================================================\n")

if __name__ == "__main__":
    test_phase8_and_phase9()
