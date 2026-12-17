"""Verification flow against demo-student-review, local Ktor and real Next.js forms."""
import base64
import http.cookiejar
import json
import secrets
import os
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from html.parser import HTMLParser

AUTH = "http://127.0.0.1:19399"
API = "http://127.0.0.1:18892"
WEB = "http://127.0.0.1:18300"
PROJECT = "demo-student-review"
PNG = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAIAAAD91JpzAAAAEElEQVR4nGPYqeMJRAwQCgAi1gS5CuzTzwAAAABJRU5ErkJggg==")
browser = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))


def http(url, method="GET", data=None, token=None, expected=200, browser_form=False):
    headers = {}
    if browser_form:
        boundary = "form" + secrets.token_hex(12)
        parts = [f'--{boundary}\r\nContent-Disposition: form-data; name="{key}"\r\n\r\n{value}\r\n' for key, value in data.items()]
        data = ("".join(parts) + f"--{boundary}--\r\n").encode()
        headers.update({"Content-Type": "multipart/form-data; boundary=" + boundary, "Origin": WEB})
    elif isinstance(data, bytes):
        headers["Content-Type"] = "image/png"
    elif data is not None:
        data = json.dumps(data).encode()
        headers["Content-Type"] = "application/json"
    if token:
        headers["Authorization"] = "Bearer " + token
    req = urllib.request.Request(url, data, headers, method=method)
    try:
        response = browser.open(req, timeout=90)
    except urllib.error.HTTPError as error:
        response = error
    with response:
        payload = response.read()
        assert response.status == expected, (method, req.selector.split("?")[0], response.status, expected)
        if "application/json" in response.headers.get("Content-Type", ""):
            return json.loads(payload)
        return payload


class Forms(HTMLParser):
    def __init__(self, html):
        super().__init__()
        self.forms = []
        self.current = None
        self.feed(html.decode())

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag == "form":
            self.current = {}
            self.forms.append(self.current)
        if tag == "input" and self.current is not None and attrs.get("name"):
            self.current[attrs["name"]] = attrs.get("value", "")

    def handle_endtag(self, tag):
        if tag == "form":
            self.current = None


def form(url, field, values):
    fields = next(f for f in Forms(http(url)).forms if field in f)
    return http(url, "POST", {**fields, **values}, browser_form=True)


def run(mobile=False):
    config = http(AUTH + "/emulator/v1/projects/" + PROJECT + "/config")
    assert isinstance(config, dict)
    auth = AUTH + "/identitytoolkit.googleapis.com/v1/accounts:"
    email = "review-" + secrets.token_hex(4) + "@example.test"
    password = secrets.token_urlsafe(18)
    # This fixed UID is authorized only by the local Ktor test command.
    admin = {"email": email, "password": password, "localId": "review-test-admin"}
    accounts_api = AUTH + "/identitytoolkit.googleapis.com/v1/projects/" + PROJECT + "/accounts"
    known = http(accounts_api + ":lookup", "POST", {"localId":["review-test-admin"]}, token="owner")
    if known.get("users"):
        http(accounts_api + ":update", "POST", admin, token="owner")
    else:
        http(auth + "signUp?key=demo-key", "POST", admin, token="owner")
    student_email = "student-" + secrets.token_hex(4) + "@example.test"
    student = http(auth + "signUp?key=demo-key", "POST", {
        "email": student_email, "password": password, "returnSecureToken": True})
    token, uid = student["idToken"], student["localId"]
    def api(path, method="GET", data=None, expected=200):
        return http(API + path, method, data, token, expected)
    api("/api/users", "POST", {"displayName": "Test étudiant", "birthDate": "2000-01-01", "gender": "Homme"}, 201)
    assert api("/api/student-verification")["status"] == "UNVERIFIED"
    api("/api/feed", expected=403)
    api("/api/feed", "POST", {"text": "Test"}, 403)
    api("/api/admin/verifications", expected=403)
    mobile_test = None
    if mobile:
        mobile_test = subprocess.Popen(["./kotlin", "test", "-m", "shared", "-p", "jvm", "--include-classes",
            "com.sebxcode.vibely.StudentVerificationE2ETest"], env={**os.environ, "STUDENT_REVIEW_E2E":"1",
            "REVIEW_TEST_EMAIL":student_email, "REVIEW_TEST_PASSWORD":password})
    def wait_pending():
        for _ in range(360):
            if api("/api/student-verification")["status"] == "PENDING":
                return
            if mobile_test.poll() is not None:
                raise RuntimeError("Le client Kotlin s’est arrêté avant l’envoi de la preuve")
            time.sleep(1)
        raise TimeoutError("Envoi du client Kotlin")
    if mobile:
        wait_pending()
    else:
        assert api("/api/student-verification", "POST", PNG, 201)["status"] == "PENDING"
    api("/api/student-verification", "POST", PNG, 409)
    api("/api/feed", expected=403)
    html = form(WEB, "email", {"email": email, "password": password})
    assert "Demandes en attente" in html.decode()
    admin_token = http(auth + "signInWithPassword?key=demo-key", "POST", {
        "email":email, "password":password, "returnSecureToken":True})["idToken"]
    def pending():
        return next(r for r in http(API + "/api/admin/verifications", token=admin_token) if r["uid"] == uid)
    for approve in (False, True):
        item = pending()
        version = item["submissionId"]
        web_image = WEB + "/proofs/" + uid + "/" + version
        assert http(web_image).startswith(b"\xff\xd8")
        api("/api/admin/verifications/" + uid + "/proof/" + version, expected=403)
        page = WEB + "/?request=" + version
        html = form(page, "submissionId", {"decision": "approve" if approve else "reject", "reason": "" if approve else "Année illisible"})
        assert ("Statut validé" if approve else "Nouvelle preuve demandée") in html.decode()
        http(web_image, expected=404)
        http(API + "/api/admin/verifications/" + uid + "/decision", "POST", {
            "submissionId": version, "approve": True}, token=admin_token, expected=409)
        if not approve:
            if mobile:
                wait_pending()
                continue
            state = api("/api/student-verification")
            assert state["status"] == "REJECTED" and state["reason"] == "Année illisible"
            api("/api/feed", expected=403)
            api("/api/student-verification", "POST", PNG, 201)
    if mobile:
        assert mobile_test.wait(timeout=120) == 0
        assert any(p["text"] == "Bonjour depuis le client mobile" for p in api("/api/feed"))
    assert api("/api/student-verification")["status"] == "APPROVED"
    post = api("/api/feed", "POST", {"text":"Bonjour le campus !"}, 201)
    assert any(p["id"] == post["id"] for p in api("/api/feed"))
    for collection in ("student_verifications", "student_proofs", "community_posts"):
        http("http://127.0.0.1:18885/v1/projects/" + PROJECT + "/databases/(default)/documents/" + collection + "/" + uid,
             token=token, expected=403)
    api("/api/users/me", "DELETE")
    http(auth + "delete?key=demo-key", "POST", {"idToken":admin_token})
    print("OK – accès, envoi, console Next.js, refus, renvoi, validation, suppression des preuves, fil et règles Firestore")


if __name__ == "__main__":
    run(mobile="--mobile" in sys.argv)
