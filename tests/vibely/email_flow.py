"""Exercise both OTP templates against the local Auth and Mailpit services only."""
import json
from pathlib import Path
import re
import secrets
import sys
import time
import urllib.parse
import urllib.request
import uuid

sys.path.insert(0,str(Path(__file__).resolve().parents[2]/"scripts"))
from vibely import local_status

config,_ = local_status()
base = config["API_URL"] + "/auth/v1"
mail = config["MAILPIT_URL"]
assert mail in ("http://127.0.0.1:54324","http://localhost:54324")
key = config["PUBLISHABLE_KEY"]
admin = config["SECRET_KEY"]
email = "otp-"+secrets.token_hex(10)+"@example.test"

class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None

client = urllib.request.build_opener(NoRedirect(),urllib.request.ProxyHandler({}))
def fetch(url, method="GET", data=None, token=None, privileged=False):
    headers = {"Content-Type":"application/json"}
    if url.startswith(base):
        headers["apikey"]=admin if privileged else key
    if token:
        headers["Authorization"]="Bearer "+token
    body = json.dumps(data).encode() if data is not None else None
    with client.open(urllib.request.Request(url,body,headers,method=method),timeout=30) as resp:
        return json.loads(resp.read() or b"{}")

seen = set()
def otp():
    for _ in range(25):
        result = fetch(mail+"/api/v1/search?"+urllib.parse.urlencode({"query":"to:"+email}))
        for summary in result["messages"]:
            if summary["ID"] in seen or not any(t["Address"]==email for t in summary["To"]):
                continue
            seen.add(summary["ID"])
            message = fetch(mail+"/api/v1/message/"+summary["ID"])
            code = re.search(r"\b[0-9]{6}\b",message["Text"])
            if code:
                return code.group()
        time.sleep(1)
    raise RuntimeError("Six-digit local verification code missing")

assert fetch(base+"/settings")["mailer_autoconfirm"] is False
user = fetch(base+"/signup","POST",{"email":email,"password":secrets.token_urlsafe(24)})
uid = uuid.UUID(user["id"])
try:
    confirmed = fetch(base+"/verify","POST",{"type":"signup","token":otp(),"email":email})
    assert confirmed["user"]["id"]==str(uid)
    time.sleep(1.2)
    fetch(base+"/recover","POST",{"email":email})
    recovered = fetch(base+"/verify","POST",{"type":"recovery","token":otp(),"email":email})
    password = secrets.token_urlsafe(24)
    fetch(base+"/user","PUT",{"password":password},recovered["access_token"])
    login = fetch(base+"/token?grant_type=password","POST",{"email":email,"password":password})
    assert login["user"]["id"]==str(uid)
    print("Local email signup, confirmation, recovery and subsequent login passed.")
finally:
    fetch(base+f"/admin/users/{uid}","DELETE",privileged=True)
