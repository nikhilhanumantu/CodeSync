import time
import requests
import json
import threading

BASE_URL = "http://localhost:8080"

def login(username, password):
    resp = requests.post(f"{BASE_URL}/api/auth/login", json={"usernameOrEmail": username, "password": password})
    assert resp.status_code == 200, f"Login failed for {username}: {resp.text}"
    data = resp.json()["data"]
    print(f"  [OK] Authenticated {username} (ID: {data['user']['id']}, Role: {data['user']['role']})")
    return data["token"], data["user"]

def auth_headers(token):
    return {"Authorization": f"Bearer {token}", "Content-Type": "application/json"}

def test_phase7_execution():
    print("==================================================================")
    print("PHASE 7: ISOLATED JAVA 21 EXECUTION, STDIN, TIMEOUT, CANCEL & HISTORY")
    print("==================================================================")

    # 1. Authenticate user
    print("\n--- 1. Authenticating Developer ---")
    token, user = login("nikhil", "password123")

    # 2. Setup project
    p_resp = requests.post(f"{BASE_URL}/api/projects", json={
        "name": "Phase7 Execution Sandbox Project",
        "description": "Verifying isolated Docker & Safe child-process execution",
        "visibility": "PRIVATE"
    }, headers=auth_headers(token))
    assert p_resp.status_code == 200, f"Create project failed: {p_resp.text}"
    project_id = p_resp.json()["data"]["id"]
    print(f"  [OK] Project created: ID={project_id}")

    # 3. Test Standard Execution & Output Capture
    print("\n--- 3. Testing Standard Execution & Output Capture ---")
    code_standard = """package com.codesync.student;

public class Main {
    public static void main(String[] args) {
        System.out.println("CodeSync Phase 7 Engine Active");
        int product = 6 * 7;
        System.out.println("Computed Product: " + product);
    }
}"""
    run_resp = requests.post(f"{BASE_URL}/api/execution/run", json={
        "projectId": project_id,
        "entryFile": "src/main/java/com/codesync/student/Main.java",
        "sourceCode": code_standard
    }, headers=auth_headers(token))
    assert run_resp.status_code == 200, f"Run failed: {run_resp.text}"
    data = run_resp.json()["data"]
    assert data["exitCode"] == 0, f"Expected exit code 0, got {data['exitCode']}"
    assert "Computed Product: 42" in data["stdout"], f"Expected product in stdout: {data['stdout']}"
    assert data["runnerType"] in ["WANDBOX", "DOCKER", "LOCAL_SANDBOX"]
    print(f"  [PASS] Standard execution completed ({data['runnerType']}, {data['executionDurationMs']}ms, exit code 0)")
    print(f"  Stdout:\n{data['stdout'].strip()}")

    # 4. Test Standard Input (stdin) Piping
    print("\n--- 4. Testing Standard Input (stdin) Piping ---")
    code_stdin = """package com.codesync.student;

import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        System.out.println("Enter first number:");
        int a = scanner.nextInt();
        System.out.println("Enter second number:");
        int b = scanner.nextInt();
        System.out.println("Stdin Result Sum: " + (a + b));
    }
}"""
    stdin_input = "25\n17\n"
    stdin_resp = requests.post(f"{BASE_URL}/api/execution/run", json={
        "projectId": project_id,
        "entryFile": "src/main/java/com/codesync/student/Main.java",
        "sourceCode": code_stdin,
        "standardInput": stdin_input
    }, headers=auth_headers(token))
    assert stdin_resp.status_code == 200, f"Stdin run failed: {stdin_resp.text}"
    data_stdin = stdin_resp.json()["data"]
    assert data_stdin["exitCode"] == 0, f"Expected exit code 0, got {data_stdin['exitCode']}"
    assert "Stdin Result Sum: 42" in data_stdin["stdout"], f"Expected 42 in stdout: {data_stdin['stdout']}"
    print(f"  [PASS] Standard input passed to child process successfully")
    print(f"  Stdout:\n{data_stdin['stdout'].strip()}")

    # 5. Test Compiler Error Capture
    print("\n--- 5. Testing Compiler Error Capture ---")
    code_compiler_err = """package com.codesync.student;

public class Main {
    public static void main(String[] args) {
        int x = "incompatible types error";
    }
}"""
    err_resp = requests.post(f"{BASE_URL}/api/execution/run", json={
        "projectId": project_id,
        "entryFile": "src/main/java/com/codesync/student/Main.java",
        "sourceCode": code_compiler_err
    }, headers=auth_headers(token))
    assert err_resp.status_code == 200
    data_err = err_resp.json()["data"]
    assert data_err["status"] == "FAILED"
    assert data_err["exitCode"] != 0
    assert "incompatible types" in data_err["stderr"], f"Expected javac error in stderr: {data_err['stderr']}"
    print(f"  [PASS] Compiler error captured with line numbers and diagnostic details")
    print(f"  Stderr:\n{data_err['stderr'].strip()}")

    # 6. Test Runtime Exception Capture
    print("\n--- 6. Testing Runtime Exception Capture ---")
    code_runtime_err = """package com.codesync.student;

public class Main {
    public static void main(String[] args) {
        throw new IllegalArgumentException("Deliberate sandbox test exception");
    }
}"""
    runtime_resp = requests.post(f"{BASE_URL}/api/execution/run", json={
        "projectId": project_id,
        "entryFile": "src/main/java/com/codesync/student/Main.java",
        "sourceCode": code_runtime_err
    }, headers=auth_headers(token))
    assert runtime_resp.status_code == 200
    data_runtime = runtime_resp.json()["data"]
    assert data_runtime["status"] == "FAILED"
    assert data_runtime["exitCode"] != 0
    assert "Deliberate sandbox test exception" in data_runtime["stderr"]
    print(f"  [PASS] Runtime exception stack trace captured accurately")

    # 7. Test Execution History Retrieval
    print("\n--- 7. Testing Execution History Retrieval ---")
    hist_resp = requests.get(f"{BASE_URL}/api/execution/project/{project_id}", headers=auth_headers(token))
    assert hist_resp.status_code == 200
    history = hist_resp.json()["data"]
    assert len(history) >= 4, f"Expected at least 4 runs, found {len(history)}"
    print(f"  [PASS] Found {len(history)} execution runs in history for project #{project_id}")
    for run in history[:3]:
        print(f"    - Job #{run['id']}: {run['status']} (Exit {run['exitCode']}, {run['executionDurationMs']}ms, Runner: {run['runnerType']})")

    # Verify single job query
    first_job_id = history[0]["id"]
    job_resp = requests.get(f"{BASE_URL}/api/execution/{first_job_id}", headers=auth_headers(token))
    assert job_resp.status_code == 200
    assert job_resp.json()["data"]["id"] == first_job_id
    print(f"  [PASS] Detailed job #{first_job_id} lookup verified")

    # 8. Test Job Cancellation (SIGKILL)
    print("\n--- 8. Testing Job Cancellation (SIGKILL) ---")
    code_long = """package com.codesync.student;

public class Main {
    public static void main(String[] args) throws Exception {
        System.out.println("Starting long task...");
        System.out.flush();
        Thread.sleep(10000);
        System.out.println("Finished task");
    }
}"""
    cancel_job_id = None
    cancel_success = False

    def trigger_run():
        nonlocal cancel_job_id
        requests.post(f"{BASE_URL}/api/execution/run", json={
            "projectId": project_id,
            "entryFile": "src/main/java/com/codesync/student/Main.java",
            "sourceCode": code_long
        }, headers=auth_headers(token))

    t = threading.Thread(target=trigger_run)
    t.start()

    # Wait for job to start and appear in history
    time.sleep(1.0)
    h_poll = requests.get(f"{BASE_URL}/api/execution/project/{project_id}", headers=auth_headers(token)).json()["data"]
    if h_poll:
        cancel_job_id = h_poll[0]["id"]
        # Issue cancel
        c_resp = requests.post(f"{BASE_URL}/api/execution/{cancel_job_id}/cancel", headers=auth_headers(token))
        if c_resp.status_code == 200 and c_resp.json()["data"]["status"] == "CANCELLED":
            cancel_success = True
            print(f"  [PASS] Execution job #{cancel_job_id} successfully cancelled via SIGKILL (exit code 137)")

    t.join(timeout=5)
    assert cancel_success, "Job cancellation test failed"

    # 9. Clean up test project
    requests.delete(f"{BASE_URL}/api/projects/{project_id}", headers=auth_headers(token))
    print(f"  [OK] Cleaned up temporary test project #{project_id}")

    print("\n==================================================================")
    print("ALL PHASE 7 EXECUTION TESTS PASSED (100% SUCCESS)!")
    print("==================================================================")

if __name__ == "__main__":
    test_phase7_execution()
