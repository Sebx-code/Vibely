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
        "com.sebxcode.vibely.StudentVerificationE2ETest"], cwd=root,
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
                {"decision":"approve" if approve else "reject","verifiedBirthDate":"2000-01-02" if approve else "", "reason":"" if approve else "Date illisible"})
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
        assert isinstance(request(server+"/feed",token=token), list)
        request(server+"/feed","POST",token,{"text":"Non vérifié"},expected=[403])
        if number == 1:
            author = users[0][1]
            preview = request(server+"/feed/photo","POST",author,proof,photo=True)
            path = server+"/feed/"+preview["id"]
            request(path+"/comments","POST",author,{"text":"Photo du jour"})
            assert any(row["id"]==preview["id"] for row in request(server+"/feed",token=token))
            assert request(server[:-4]+preview["imagePath"],token=token).startswith(b"\xff\xd8")
            assert request(path+"/comments",token=token)[0]["text"]=="Photo du jour"
            request(path+"/comments","POST",token,{"text":"Test"},expected=[403])
            request(path+"/reaction","POST",token,expected=[403])
            request(path+"/saved","PUT",token,expected=[403])
            request(server+"/feed/saved",token=token,expected=[403])
            request(server+"/notifications",token=token,expected=[403])
            request(server+"/feed/photo","POST",token,proof,photo=True,expected=[403])
        if number == 0 and "--mobile" in sys.argv:
            review_in_console(uid,reviewer,admin_token)
            continue
        request(server+"/age-verification","POST",token,proof,photo=True)
        assert isinstance(request(server+"/feed",token=token),list)
        request(server+"/feed","POST",token,{"text":"En attente"},expected=[403])
        items = request(server+"/admin/verifications",token=admin_token)
        version = next(item["submissionId"] for item in items if item["uid"]==str(uid))
        prefix = server+f"/admin/verifications/{uid}"
        request(prefix+"/proof/"+version,token=token,expected=[403])
        assert request(prefix+"/proof/"+version,token=admin_token).startswith(b"\xff\xd8")
        request(prefix+"/decision","POST",admin_token,{"submissionId":version,"approve":True,"verifiedBirthDate":"2000-01-02"})
        assert request(server+"/age-verification",token=token)["status"]=="APPROVED"
        if number == 1:
            request(path+"/reaction","POST",token)
            request(path+"/comments","POST",token,{"text":"Validé"})
    (a,ta),(b,tb) = users
    post = request(server+"/feed/photo","POST",ta,proof,photo=True)
    assert request(server[:-4]+post["imagePath"],token=tb).startswith(b"\xff\xd8")
    request(server+f"/friends/{b}","POST",ta)
    def inbox(token):
        return request(server+"/notifications",token=token)
    assert {row["kind"] for row in inbox(ta)} == {"COMMENT", "REACTION"}
    invitation, = inbox(tb)
    assert invitation["kind"] == "FRIEND" and invitation["targetId"] == str(a)
    request(server+f"/friends/{a}/accept","POST",tb)
    assert inbox(tb) == []
    chat = request(server+"/conversations",token=ta)[0]["id"]
    request(server+f"/conversations/{chat}/messages","POST",ta,{"content":"Bonjour","clientMessageId":"test"})
    assert request(server+f"/conversations/{chat}/messages",token=tb)[0]["content"]=="Bonjour"
    ref = "vibely:post:" + post["id"]
    request(server+f"/conversations/{chat}/messages","POST",ta,{"content":ref,"clientMessageId":"test-share"})
    assert request(server+f"/conversations/{chat}/messages",token=tb)[0]["content"]==ref
    item, = inbox(tb)
    assert item["kind"] == "MESSAGE" and item["targetId"] == chat
    assert ref not in json.dumps(item) and not item.get("read",False)
    for _ in range(2):
        request(server+"/notifications/read","PUT",tb,{"ids":[item["id"]]},expected=[204])
    assert inbox(tb)[0]["read"]
    detail = server+"/feed/"+post["id"]
    assert request(detail,token=tb)["id"] == post["id"]
    request(detail+"/saved","PUT",tb)
    assert [row["id"] for row in request(server+"/feed/saved",token=tb)] == [post["id"]]
    assert request(server+"/feed/saved",token=ta) == []
    circle = request(server+"/circles","POST",ta,{"name":"Cercle local","description":""})
    group = server+"/circles/"+circle["id"]
    request(group+"/invite/"+str(b),"POST",ta)
    assert {row["kind"] for row in inbox(tb)} == {"MESSAGE","CIRCLE"}
    request(group+"/feed",token=tb,expected=[403])
    request(group+"/accept","POST",tb)
    private = request(group+"/feed","POST",tb,{"text":"Entre nous","sensitive":True})
    assert request(group+"/feed",token=ta)[0]["sensitive"]
    request(server+"/feed/"+private["id"],token=ta,expected=[404])
    if "--realtime" in sys.argv:
        subprocess.run(["node", str(root/"tests/vibely/realtime.mjs")],check=True,text=True,timeout=60,
            input=json.dumps(dict(key=public,sender=ta,recipient=tb,outsider=admin_token,thread=chat)))
    request(server+"/blocks","POST",tb,{"blockedId":str(a)})
    request(server+f"/conversations/{chat}/messages",token=ta,expected=[403])
    request(detail,token=tb,expected=[404])
    assert request(server+"/feed/saved",token=tb) == []
    assert inbox(ta) == inbox(tb) == []
    print("Local review, photos, bookmarks, sharing, circles, notifications and blocking passed.")
    account_export = server+"/users/me/export"
    own = request(account_export+"?uid="+str(b),token=ta)
    assert own["account"]["email"] == credentials_by_id[a]["email"]
    assert any(message["content"]=="Bonjour" for message in own["sent_messages"])
    second = request(account_export,token=tb)
    assert second["account"]["email"] == credentials_by_id[b]["email"]
    assert all(message["content"]!="Bonjour" for message in second["sent_messages"])
    request(server+"/users/me","DELETE",ta,expected=[204])
    created.remove(a)
    request(account_export,token=ta,expected=[401])
    remaining = next(entry for entry in request(server+"/circles",token=tb) if entry["id"]==circle["id"])
    assert remaining["role"] == "OWNER"
    print("Local Auth export isolation, account deletion and circle ownership passed.")
finally:
    # Only identities generated during this invocation.
    for uid in reversed(created):
        request(base+f"/auth/v1/admin/users/{uid}","DELETE",None if admin.startswith("sb_secret_") else admin,key=admin)
