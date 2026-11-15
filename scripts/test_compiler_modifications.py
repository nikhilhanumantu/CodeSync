import requests
import json

def test_modified_compiler():
    # 1. Login
    login_resp = requests.post("http://localhost:8080/api/auth/login", json={"usernameOrEmail": "nikhil", "password": "password123"})
    assert login_resp.status_code == 200, f"Login failed: {login_resp.text}"
    token = login_resp.json()["data"]["token"]
    headers = {"Authorization": f"Bearer {token}", "Content-Type": "application/json"}

    # 2. Execute Modified Code (Unit 1 variant)
    modified_code = (
        "public class Main {\n"
        "    public static void main(String[] args) {\n"
        "        System.out.println(\"VERIFIED_MODIFIED_OUTPUT: CodeSync Sandbox Active!\");\n"
        "        int a = 42, b = 58;\n"
        "        System.out.println(\"Sum = \" + (a + b));\n"
        "    }\n"
        "}\n"
    )

    exec_resp = requests.post("http://localhost:8080/api/execution/run", headers=headers, json={
        "projectId": 1,
        "entryFile": "src/main/java/Main.java",
        "sourceCode": modified_code
    })

    assert exec_resp.status_code == 200, f"Exec request failed: {exec_resp.text}"
    d = exec_resp.json()["data"]
    print(f"Status: {d['status']}")
    print(f"ExitCode: {d['exitCode']}")
    print(f"Stdout:\n{d['stdout']}")
    assert d['status'] == 'COMPLETED'
    assert d['exitCode'] == 0
    assert "VERIFIED_MODIFIED_OUTPUT: CodeSync Sandbox Active!" in d['stdout']
    assert "Sum = 100" in d['stdout']
    print("\nSUCCESS: User modified code compiled and executed with 100% accurate output!")

if __name__ == '__main__':
    test_modified_compiler()
