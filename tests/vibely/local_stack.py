"""E2E with local Supabase Auth, private Storage, Postgres and running Ktor. No external URL accepted."""
from pathlib import Path
import json
import os
import secrets
import subprocess
import sys
import urllib.error
import urllib.request
import uuid

root = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(root / "scripts"))
from vibely import local_status

values, database = local_status()
base = values["API_URL"]
server = "http://127.0.0.1:8082/api"
public = values.get("PUBLISHABLE_KEY") or values["ANON_KEY"]
admin = values.get("SECRET_KEY") or values["SERVICE_ROLE_KEY"]

class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None

http = urllib.request.build_opener(urllib.request.ProxyHandler({}), NoRedirect())

def request(path, method="GET", token=None, data=None, expected=None, key=None, photo=False):
    headers = {"Accept":"application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    if key:
        headers["apikey"] = key
    if data is not None:
        headers["Content-Type"] = "image/png" if photo else "application/json"
        if not photo:
            data = json.dumps(data).encode()
    req = urllib.request.Request(path, data, headers, method=method)
    try:
        response = http.open(req, timeout=30)
    except urllib.error.HTTPError as error:
        response = error
    with response:
        payload = response.read()
        if response.status not in (expected or range(200,300)):
            raise AssertionError(f"{method} {path.split('?')[0]} returned {response.status}")
        if payload and "application/json" in response.headers.get("Content-Type",""):
            return json.loads(payload)
        return payload

def sql(statement):
    subprocess.run(["psql","-X","-q","-v","ON_ERROR_STOP=1","-h","127.0.0.1","-p","54322",
                    "-d","postgres","-U",database.username],input=statement, text=True,check=True,
                   env={**os.environ,"PGPASSWORD":database.password})

created = []
credentials_by_id = {}
def account():
    email = "vibely-local-"+secrets.token_hex(10)+"@example.test"
    credentials = {"email":email,"password":secrets.token_urlsafe(24)}
    person = request(base+"/auth/v1/admin/users","POST",None if admin.startswith("sb_secret_") else admin,
                     {**credentials,"email_confirm":True},key=admin)
    uid = uuid.UUID(person["id"])
    created.append(uid)
    credentials_by_id[uid] = credentials
    session = request(base+"/auth/v1/token?grant_type=password","POST",data=credentials,key=public)
    return uid, session["access_token"]

def review_in_console(student, reviewer, admin_token):
    import time
    sys.path.insert(0,str(root / "tests/e2e"))
    import student_review as web
    web.WEB = "http://127.0.0.1:3000"
    assert "Tableau de bord" in web.form(web.WEB,"email",credentials_by_id[reviewer]).decode()
    login = credentials_by_id[student]
    client = subprocess.Popen(["./kotlin","test","-m","shared","-p","jvm","--include-classes",
        "org.example.tinder.StudentVerificationE2ETest"], cwd=root,
        env={**os.environ,"VIBELY_STACK_E2E":"1","STUDENT_REVIEW_E2E":"1",
             "REVIEW_TEST_EMAIL":login["email"],"REVIEW_TEST_PASSWORD":login["password"]})
    try:
        for approve in (False,True):
            for _ in range(330):
                if client.poll() is not None:
                    raise RuntimeError("The Kotlin client exited before review")
                pending = request(server+"/admin/verifications",token=admin_token)
                item = next((p for p in pending if p["uid"]==str(student)),None)
                if item:
                    break
                time.sleep(2)
            else:
                raise TimeoutError("No proof received")
            version = item["submissionId"]
            proof_url = web.WEB+f"/proofs/{student}/{version}"
            assert web.http(proof_url).startswith(b"\xff\xd8")
            web.form(web.WEB+"/?view=verifications&request="+version,"submissionId",
                {"decision":"approve" if approve else "reject","reason":"" if approve else "Année illisible"})
            web.http(proof_url,expected=404)
        assert client.wait(timeout=120)==0, "Kotlin mobile verification failed"
        print("Kotlin client, Supabase Auth and Storage, Ktor, Next.js SSR and private proofs passed.")
    finally:
        if client.poll() is None:
            client.terminate()
            client.wait(timeout=30)

assert request(server+"/mobile-config")["publishableKey"] == public
proof = (root/"app/androidApp/res/mipmap-mdpi/ic_launcher.png").read_bytes()
try:
    reviewer, admin_token = account()
    sql(f"insert into private.reviewers(user_id) values('{reviewer}');")
    users = [account(),account()]
    for number,(uid, token) in enumerate(users):
        request(server+"/users","POST",token,{"displayName":"Local "+str(number),"birthDate":"2000-01-02"})
        request(server+"/feed",token=token,expected=[403])
        if number == 0 and "--mobile" in sys.argv:
            review_in_console(uid,reviewer,admin_token)
            continue
        request(server+"/student-verification","POST",token,proof,photo=True)
        items = request(server+"/admin/verifications",token=admin_token)
        version = next(item["submissionId"] for item in items if item["uid"]==str(uid))
        prefix = server+f"/admin/verifications/{uid}"
        request(prefix+"/proof/"+version,token=token,expected=[403])
        assert request(prefix+"/proof/"+version,token=admin_token).startswith(b"\xff\xd8")
        request(prefix+"/decision","POST",admin_token,{"submissionId":version,"approve":True})
        assert request(server+"/student-verification",token=token)["status"]=="APPROVED"
    (a,ta),(b,tb) = users
    post = request(server+"/feed/photo","POST",ta,proof,photo=True)
    assert request(server[:-4]+post["imagePath"],token=tb).startswith(b"\xff\xd8")
    request(server+f"/friends/{b}","POST",ta)
    request(server+f"/friends/{a}/accept","POST",tb)
    chat = request(server+"/conversations",token=ta)[0]["id"]
    request(server+f"/conversations/{chat}/messages","POST",ta,{"content":"Bonjour","clientMessageId":"test"})
    assert request(server+f"/conversations/{chat}/messages",token=tb)[0]["content"]=="Bonjour"
    if "--realtime" in sys.argv:
        subprocess.run(["node", str(root/"tests/vibely/realtime.mjs")],check=True,text=True,timeout=60,
            input=json.dumps(dict(key=public,sender=ta,recipient=tb,outsider=admin_token,thread=chat)))
    request(server+"/blocks","POST",tb,{"blockedId":str(a)})
    request(server+f"/conversations/{chat}/messages",token=ta,expected=[403])
    print("Local Supabase Auth, Storage, Ktor, review, photo, chat and blocking passed.")
finally:
    # Only identities generated during this invocation.
    for uid in reversed(created):
        request(base+f"/auth/v1/admin/users/{uid}","DELETE",None if admin.startswith("sb_secret_") else admin,key=admin)
