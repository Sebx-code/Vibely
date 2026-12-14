"""Exercise real Next.js moderation forms against loopback-only fake Auth and Ktor responses."""
import json
import os
from pathlib import Path
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import socket
import subprocess
import sys
import threading
import time
import urllib.error
import uuid

root = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(root / "tests/e2e"))
import student_review as web

report, subject, sanction = (str(uuid.uuid4()) for _ in range(3))
stamp = "2026-12-14T08:00:00Z"


class Fixture(BaseHTTPRequestHandler):
    state = "pending"

    def log_message(self, *args):
        pass

    def reply(self, body, status=200):
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.end_headers()
        if status != 204:
            self.wfile.write(json.dumps(body).encode())

    def do_GET(self):
        if self.headers.get("Authorization") != "Bearer local-fixture":
            return self.reply({}, 401)
        if self.path == "/api/admin/overview":
            return self.reply(dict.fromkeys(["profiles", "verified", "posts", "circles", "pending", "reports"], 1))
        if self.path == "/api/admin/verifications":
            return self.reply([])
        if self.path == "/api/admin/reports":
            return self.reply([dict(id=report, subject=subject, kind="ACCOUNT", displayName="Test compte",
                                    reason="Spam", context="Bio", createdAt=stamp, canSanction=True)]
                              if Fixture.state == "pending" else [])
        if self.path == "/api/admin/sanctions":
            return self.reply([dict(id=sanction, subject=subject, displayName="Test compte", imposedAt=stamp,
                                    expiresAt="2026-12-21T08:00:00Z")] if Fixture.state == "restricted" else [])
        return self.reply({}, 404)

    def do_POST(self):
        body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        if self.path.startswith("/auth/v1/token?"):
            return self.reply(dict(access_token="local-fixture", token_type="bearer", expires_in=3600,
                                   refresh_token="local-refresh", user={"id": str(uuid.uuid4())}))
        if self.headers.get("Authorization") != "Bearer local-fixture":
            return self.reply({}, 401)
        if self.path == f"/api/admin/reports/{report}/resolve" and body == {"decision": "SUSPEND"}:
            Fixture.state = "restricted"
        elif self.path == f"/api/admin/sanctions/{sanction}/lift" and Fixture.state == "restricted":
            Fixture.state = "lifted"
        else:
            return self.reply({}, 400)
        return self.reply({}, 204)


def run():
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        port = sock.getsockname()[1]
    web.WEB = f"http://127.0.0.1:{port}"
    with ThreadingHTTPServer(("127.0.0.1", 0), Fixture) as server:
        threading.Thread(target=server.serve_forever, daemon=True).start()
        api = f"http://127.0.0.1:{server.server_port}"
        env = dict(os.environ, SUPABASE_URL=api, KTOR_API_URL=api, ADMIN_AUTH_PROVIDER="supabase",
                   SUPABASE_PUBLISHABLE_KEY="local-test", NEXT_TELEMETRY_DISABLED="1")
        proc = subprocess.Popen(["node", "node_modules/next/dist/bin/next", "dev", "--webpack",
                                 "-H", "127.0.0.1", "-p", str(port)], cwd=root / "admin", env=env)
        try:
            for _ in range(60):
                if proc.poll() is not None:
                    raise RuntimeError("Next.js stopped")
                try:
                    web.http(web.WEB)
                    break
                except urllib.error.URLError:
                    time.sleep(0.5)
            page = web.form(web.WEB, "email", {"email": "review@example.test", "password": "local-test"})
            assert "Tableau de bord" in page.decode()
            reports = web.WEB + "/?view=reports"
            page = web.http(reports).decode()
            assert "Compte de " in page and "Suspendre 7 jours" in page and "Masquer la publication" not in page
            assert "Signalement traité" in web.form(reports, "id", {"decision": "SUSPEND"}).decode()
            restrictions = web.WEB + "/?view=sanctions"
            assert "Lever la sanction" in web.http(restrictions).decode()
            assert "Sanction levée" in web.form(restrictions, "id", {}).decode()
            assert Fixture.state == "lifted"
            print("Next.js forms passed: login, account report, suspension and revocation")
        finally:
            proc.terminate()
            proc.wait(timeout=20)
            server.shutdown()


if __name__ == "__main__":
    run()
