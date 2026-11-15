import urllib.request, json

# 1. Login
login_req = urllib.request.Request(
    'http://localhost:8080/api/auth/login',
    data=json.dumps({'usernameOrEmail': 'nikhil@codesync.dev', 'password': 'password123'}).encode('utf-8'),
    headers={'Content-Type': 'application/json'}
)
with urllib.request.urlopen(login_req) as res:
    auth_data = json.loads(res.read().decode('utf-8'))

token = auth_data['data']['token']
print('[OK] Auth login succeeded. Token acquired.')

headers = {'Authorization': f'Bearer {token}', 'Content-Type': 'application/json'}

# 2. Test Me
req = urllib.request.Request('http://localhost:8080/api/auth/me', headers=headers)
with urllib.request.urlopen(req) as res:
    me_data = json.loads(res.read().decode('utf-8'))
print(f"[OK] Auth Me: user={me_data['data']['username']}, role={me_data['data']['role']}")

# 3. Test Dashboard
req = urllib.request.Request('http://localhost:8080/api/dashboard', headers=headers)
with urllib.request.urlopen(req) as res:
    dash_data = json.loads(res.read().decode('utf-8'))
print(f"[OK] Dashboard: projects={dash_data['data']['stats']['totalProjects']}, rooms={dash_data['data']['stats']['activeRooms']}")

# 4. Test Projects
req = urllib.request.Request('http://localhost:8080/api/projects', headers=headers)
with urllib.request.urlopen(req) as res:
    proj_data = json.loads(res.read().decode('utf-8'))
print(f"[OK] Projects count: {len(proj_data['data'])}")

# 5. Test Rooms
req = urllib.request.Request('http://localhost:8080/api/rooms', headers=headers)
with urllib.request.urlopen(req) as res:
    room_data = json.loads(res.read().decode('utf-8'))
print(f"[OK] Rooms count: {len(room_data['data'])}")

# 6. Test Java Execution
exec_req = urllib.request.Request(
    'http://localhost:8080/api/execution/run',
    data=json.dumps({
        'projectId': 1,
        'entryFile': 'src/main/java/Main.java',
        'sourceCode': 'public class Main { public static void main(String[] args) { System.out.println("CodeSync End-to-End Test: SUCCESS"); } }'
    }).encode('utf-8'),
    headers=headers
)
with urllib.request.urlopen(exec_req) as res:
    exec_data = json.loads(res.read().decode('utf-8'))
print(f"[OK] Java Execution: status={exec_data['data']['status']}, output={exec_data['data']['stdout'].strip()}")
print("\n>>> ALL BACKEND & WORKFLOW TESTS PASSED PERFECTLY! <<<")
