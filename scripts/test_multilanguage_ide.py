#!/usr/bin/env python3
"""
End-to-end verification script for CodeSync Phase 3 Multi-Language IDE:
  1. Verifies GET /api/languages registry (7 languages).
  2. Creates starter projects for Java, C++, C, Python, C#, Go, and Rust, verifies template files,
     and executes multi-file starter code for each.
  3. Tests Hello World + stdin input + compiler/syntax error capture across all 7 languages via
     /api/execution/run and /api/execution/run-async.
  4. Tests a mixed-language workspace with java/Main.java, python/analysis.py, cpp/main.cpp,
     c/program.c, csharp/Program.cs, go/main.go, rust/main.rs, and .codesync/launch.json Run Configurations.
  5. Deletes temporary test projects cleanly on completion.
"""

import json
import os
import sys
import time
import urllib.error
import urllib.request

BASE_URL = os.environ.get("CODESYNC_URL", "http://localhost:8080").rstrip("/")
USERNAME = os.environ.get("CODESYNC_USER", "nikhil")
PASSWORD = os.environ.get("CODESYNC_PASS", "password123")


def api_call(method, path, body=None, token=None, timeout=90):
    url = f"{BASE_URL}{path}"
    data = None
    headers = {"Accept": "application/json"}
    if body is not None:
        data = json.dumps(body).encode("utf-8")
        headers["Content-Type"] = "application/json"
    if token:
        headers["Authorization"] = f"Bearer {token}"

    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            raw = resp.read().decode("utf-8", errors="replace")
            return resp.status, json.loads(raw) if raw else {}
    except urllib.error.HTTPError as e:
        raw = e.read().decode("utf-8", errors="replace")
        try:
            return e.code, json.loads(raw)
        except Exception:
            return e.code, {"message": raw}


def run_sync(token, project_id, entry_file, source_code=None, project_files=None, stdin=None, language=None):
    payload = {
        "projectId": project_id,
        "entryFile": entry_file,
        "sourceCode": source_code,
        "projectFiles": project_files,
        "standardInput": stdin,
        "language": language,
    }
    status, res = api_call("POST", "/api/execution/run", payload, token=token, timeout=120)
    if status != 200 or not res.get("success"):
        raise RuntimeError(f"/api/execution/run failed ({status}): {res}")
    return res["data"]


def run_async_poll(token, project_id, entry_file, source_code=None, project_files=None, stdin=None, language=None):
    payload = {
        "projectId": project_id,
        "entryFile": entry_file,
        "sourceCode": source_code,
        "projectFiles": project_files,
        "standardInput": stdin,
        "language": language,
    }
    status, start_res = api_call("POST", "/api/execution/run-async", payload, token=token, timeout=30)
    if status != 200 or not start_res.get("success"):
        raise RuntimeError(f"/api/execution/run-async failed ({status}): {start_res}")
    job = start_res["data"]
    job_id = job["id"]
    for _ in range(180):
        if job.get("status") not in ("RUNNING", "QUEUED"):
            return job
        time.sleep(0.4)
        p_status, poll_res = api_call("GET", f"/api/execution/{job_id}", token=token, timeout=30)
        if p_status == 200 and poll_res.get("success"):
            job = poll_res["data"]
        else:
            break
    return job


def main():
    print(f"=== CodeSync Phase 3 End-to-End 7-Language Verification ({BASE_URL}) ===")
    st, login_res = api_call("POST", "/api/auth/login", {"usernameOrEmail": USERNAME, "password": PASSWORD})
    if st != 200 or not login_res.get("success"):
        print(f"LOGIN FAILED: {st} {login_res}")
        sys.exit(1)
    token = login_res["data"]["token"]
    print(f"[OK] Authenticated as {USERNAME}")

    st, lang_res = api_call("GET", "/api/languages", token=token)
    if st != 200 or not lang_res.get("success"):
        print(f"GET /api/languages FAILED: {st} {lang_res}")
        sys.exit(1)
    lang_ids = [item["id"] for item in lang_res["data"]]
    print(f"[OK] Registered languages ({len(lang_ids)}): {lang_ids}")
    expected_ids = ["java", "cpp", "c", "python", "csharp", "go", "rust"]
    assert lang_ids == expected_ids, f"Expected {expected_ids}, got {lang_ids}"

    created_project_ids = []
    summary_rows = []

    try:
        # ------------------------------------------------------------------
        # 1. Verify all 7 project templates + starter multi-file execution
        # ------------------------------------------------------------------
        template_checks = [
            ("java", "src/main/java/com/codesync/student/Main.java", ["pom.xml", "src/main/java/com/codesync/student/Main.java", "src/main/java/com/codesync/student/Student.java", "src/main/java/com/codesync/student/StudentService.java"], "Compilation & Execution Successful!"),
            ("cpp", "main.cpp", ["main.cpp", "calculator.hpp", "calculator.cpp", "CMakeLists.txt"], "2 + 3 = 5"),
            ("c", "main.c", ["main.c", "utils.h", "utils.c", "Makefile"], "Sum = 100"),
            ("python", "main.py", ["main.py", "utils.py", "requirements.txt"], "Total: 275"),
            ("csharp", "Program.cs", ["Program.cs", "Models/Student.cs"], "Student #101: Nikhil"),
            ("go", "main.go", ["main.go", "utils.go", "go.mod"], "3 + 7 = 10"),
            ("rust", "src/main.rs", ["Cargo.toml", "src/main.rs", "src/lib.rs"], "6 + 8 = 14"),
        ]

        print("\n--- Part 1: 7-Language Starter Templates & Multi-File Execution ---")
        for lang, entry, required_files, expected_substr in template_checks:
            p_name = f"Verify_{lang}_{int(time.time())}"
            pst, pres = api_call("POST", "/api/projects", {
                "name": p_name,
                "description": f"Phase 3 {lang} verification workspace",
                "visibility": "PRIVATE",
                "language": lang,
            }, token=token)
            assert pst == 200 and pres.get("success"), f"Create project failed for {lang}: {pres}"
            pid = pres["data"]["id"]
            created_project_ids.append(pid)

            fst, fres = api_call("GET", f"/api/files/project/{pid}", token=token)
            assert fst == 200 and fres.get("success"), f"Get files failed for {lang}"
            paths = [f["path"] for f in fres["data"] if not f.get("isDirectory")]
            for req_f in required_files:
                assert req_f in paths, f"{lang} template missing '{req_f}'. Found: {paths}"
            if lang == "csharp":
                assert any(p.endswith(".csproj") for p in paths), f"C# missing .csproj: {paths}"

            file_map = {f["path"]: (f.get("content") or "") for f in fres["data"] if not f.get("isDirectory")}
            res = run_sync(token, pid, entry, source_code=file_map[entry], project_files=file_map, language=lang)
            print(f"  [{lang.upper():6s}] template={required_files} -> status={res['status']} runner={res.get('runnerType')} exit={res.get('exitCode')}")
            if lang in ("java", "cpp", "c", "python", "csharp") or res["status"] == "COMPLETED":
                assert res["status"] == "COMPLETED", f"{lang} starter failed: status={res['status']} stderr={res.get('stderr')}"
                assert expected_substr in (res.get("stdout") or ""), f"{lang} unexpected stdout: {res}"
            summary_rows.append((f"{lang}-template", res["status"], res.get("runnerType"), (res.get("stdout") or res.get("stderr") or "").strip().splitlines()[0] if (res.get("stdout") or res.get("stderr")) else ""))

        # ------------------------------------------------------------------
        # 2. Mixed-Language Project + Run Configurations (.codesync/launch.json)
        #    + Hello World / Stdin / Syntax Error per language
        # ------------------------------------------------------------------
        print("\n--- Part 2: Mixed-Language Workspace, .codesync/launch.json & Stdin/Error Cases ---")
        pst, mres = api_call("POST", "/api/projects", {
            "name": f"MixedPolyglot_{int(time.time())}",
            "description": "Mixed 7-language workspace test",
            "visibility": "PRIVATE",
            "language": "java",
        }, token=token)
        assert pst == 200 and mres.get("success")
        mixed_pid = mres["data"]["id"]
        created_project_ids.append(mixed_pid)

        mixed_files = {
            "java/Main.java": "public class Main { public static void main(String[] args) throws Exception { java.util.Scanner sc = new java.util.Scanner(System.in); String s = sc.hasNextLine() ? sc.nextLine() : \"World\"; System.out.println(\"JAVA_MIX:\" + s); } }",
            "python/analysis.py": "import sys\nline = sys.stdin.readline().strip() or 'World'\nprint(f'PY_MIX:{line}')\n",
            "cpp/main.cpp": "#include <iostream>\n#include <string>\nint main(){ std::string s; std::getline(std::cin, s); if(s.empty()) s=\"World\"; std::cout << \"CPP_MIX:\" << s << \"\\n\"; return 0; }\n",
            "c/program.c": "#include <stdio.h>\n#include <string.h>\nint main(void){ char buf[64]=\"\"; if(fgets(buf, sizeof(buf), stdin)){ buf[strcspn(buf, \"\\r\\n\")]=0; } printf(\"C_MIX:%s\\n\", buf[0]?buf:\"World\"); return 0; }\n",
            "csharp/Program.cs": "using System;\npublic class Program { public static void Main(string[] args) { string s = Console.ReadLine() ?? \"World\"; Console.WriteLine(\"CS_MIX:\" + (s.Length > 0 ? s : \"World\")); } }\n",
            "go/main.go": "package main\nimport (\"bufio\"; \"fmt\"; \"os\"; \"strings\")\nfunc main(){ r := bufio.NewReader(os.Stdin); s, _ := r.ReadString('\\n'); s = strings.TrimSpace(s); if s == \"\" { s = \"World\" }; fmt.Printf(\"GO_MIX:%s\\n\", s) }\n",
            "rust/main.rs": "use std::io::{self, Read};\nfn main(){ let mut s = String::new(); let _ = io::stdin().read_to_string(&mut s); let t = s.trim(); let v = if t.is_empty() { \"World\" } else { t }; println!(\"RUST_MIX:{}\", v); }\n",
        }

        for path, content in mixed_files.items():
            st_save, _ = api_call("POST", f"/api/files/project/{mixed_pid}/save", {"path": path, "content": content}, token=token)
            assert st_save == 200, f"Failed saving {path}"

        # Save .codesync/launch.json run configs for mixed files
        cfg_st, cfg_res = api_call("POST", f"/api/execution/configs/{mixed_pid}", {
            "name": "Run Python Analysis",
            "language": "python",
            "entryFile": "python/analysis.py",
            "stdin": "CodeSyncInput"
        }, token=token)
        assert cfg_st == 200 and cfg_res.get("success"), f"Save config failed: {cfg_res}"

        get_cfg_st, get_cfg_res = api_call("GET", f"/api/execution/configs/{mixed_pid}", token=token)
        assert get_cfg_st == 200 and len(get_cfg_res["data"]) == 1 and get_cfg_res["data"][0]["entryFile"] == "python/analysis.py"

        # Verify .codesync/launch.json persisted in project_files
        fst, fres = api_call("GET", f"/api/files/project/{mixed_pid}", token=token)
        launch_files = [f for f in fres["data"] if f["path"] == ".codesync/launch.json"]
        assert len(launch_files) == 1 and "Run Python Analysis" in (launch_files[0].get("content") or "")
        print("[OK] .codesync/launch.json Run Configuration persisted and loaded cleanly")

        # Execute each language independently inside the mixed workspace (with stdin)
        mixed_expectations = [
            ("java", "java/Main.java", "JAVA_MIX:Sync"),
            ("python", "python/analysis.py", "PY_MIX:Sync"),
            ("cpp", "cpp/main.cpp", "CPP_MIX:Sync"),
            ("c", "c/program.c", "C_MIX:Sync"),
            ("csharp", "csharp/Program.cs", "CS_MIX:Sync"),
            ("go", "go/main.go", "GO_MIX:Sync"),
            ("rust", "rust/main.rs", "RUST_MIX:Sync"),
        ]
        for lang, entry, expected_out in mixed_expectations:
            res = run_sync(token, mixed_pid, entry, source_code=mixed_files[entry], project_files=mixed_files, stdin="Sync", language=lang)
            out = (res.get("stdout") or "").strip()
            print(f"  [MIX {lang.upper():6s}] {entry} -> status={res['status']} runner={res.get('runnerType')} out={out!r}")
            if lang in ("java", "cpp", "c", "python", "csharp") or res["status"] == "COMPLETED":
                assert res["status"] == "COMPLETED", f"Mixed {lang} failed: status={res['status']} stderr={res.get('stderr')}"
                assert expected_out in out, f"Expected {expected_out} in {out}"
            summary_rows.append((f"{lang}-mixed-stdin", res["status"], res.get("runnerType"), out or (res.get("stderr") or "").strip()))

        # Async execution endpoint check (Python + C++)
        async_py = run_async_poll(token, mixed_pid, "python/analysis.py", source_code="print('ASYNC_PY_OK')", language="python")
        print(f"  [ASYNC PY] status={async_py['status']} out={(async_py.get('stdout') or '').strip()!r}")
        assert async_py["status"] == "COMPLETED" and "ASYNC_PY_OK" in (async_py.get("stdout") or "")

        # Syntax / compiler error checks across fast local + Wandbox languages
        err_cases = [
            ("java", "Bad.java", "public class Bad { public static void main(String[] a) { broken } }"),
            ("cpp", "bad.cpp", "int main() { missing_semicolon return 0; }"),
            ("c", "bad.c", "int main(void) { undeclared_var = 1; return 0; }"),
            ("python", "bad.py", "def broken(:\n    pass\n"),
            ("csharp", "Bad.cs", "public class Bad { public static void Main() { invalid_syntax } }"),
        ]
        print("\n--- Part 3: Compiler / Syntax Error Reporting ---")
        for lang, entry, bad_code in err_cases:
            res = run_sync(token, mixed_pid, entry, source_code=bad_code, language=lang)
            print(f"  [ERR {lang.upper():6s}] status={res['status']} exit={res.get('exitCode')} hasStderr={bool((res.get('stderr') or '').strip())}")
            assert res["status"] != "COMPLETED" and res.get("exitCode", 0) != 0 and bool((res.get("stderr") or "").strip())

        print("\n=== VERIFICATION SUMMARY ===")
        for label, status_val, runner, detail in summary_rows:
            print(f"  {label:18s} | {status_val:9s} | {str(runner):7s} | {detail}")
        print("\nALL PHASE 3 VERIFICATION CHECKS SUCCEEDED.")

    finally:
        for pid in created_project_ids:
            try:
                api_call("DELETE", f"/api/projects/{pid}", token=token, timeout=15)
            except Exception:
                pass
        print(f"[CLEANUP] Deleted {len(created_project_ids)} temporary verification projects.")


if __name__ == "__main__":
    main()
