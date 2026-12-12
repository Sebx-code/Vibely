"""Start the local app without writing keys to the checkout or passing them as CLI arguments."""
import argparse
import os
from pathlib import Path
import shlex
import shutil
import subprocess
from urllib.parse import urlparse

ROOT = Path(__file__).resolve().parents[1]
CLI = os.environ.get("SUPABASE_CLI") or shutil.which("supabase")

def local_status():
    if not CLI:
        raise SystemExit("Install Supabase CLI 3.6.0 or set SUPABASE_CLI to the binary.")
    version = subprocess.check_output([CLI, "--version"], text=True).strip()
    if version != "3.6.0":
        raise SystemExit("Expected the pinned Supabase CLI 3.6.0.")
    raw = subprocess.check_output([CLI, "status", "-o", "env"], cwd=ROOT, text=True)
    values = {}
    for line in raw.splitlines():
        if "=" in line:
            key, value = line.split("=", 1)
            values[key.strip()] = next(iter(shlex.split(value)), "")
    origin = values.get("API_URL")
    url = urlparse(values.get("DB_URL",""))
    if origin != "http://127.0.0.1:54321" or url.hostname != "127.0.0.1" or url.port != 54322 or url.path != "/postgres":
        raise SystemExit("Expected the isolated Vibely stack on 127.0.0.1:54321/54322.")
    return values, url

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("component",choices=["server","admin"])
    args = parser.parse_args()
    values, url = local_status()
    env = dict(os.environ)
    env.update(SUPABASE_URL=values["API_URL"],
               SUPABASE_PUBLISHABLE_KEY=values.get("PUBLISHABLE_KEY") or values["ANON_KEY"])
    os.chdir(ROOT)
    if args.component == "admin":
        for key in ("SUPABASE_SECRET_KEY","SUPABASE_SERVICE_ROLE_KEY","VIBELY_DB_PASSWORD","DATABASE_URL"):
            env.pop(key,None)
        env.update(ADMIN_AUTH_PROVIDER="supabase",KTOR_API_URL="http://127.0.0.1:8082")
        os.execvpe("npm",["npm","--prefix","admin","run","dev","--","--hostname","127.0.0.1"],env)
    env.update(VIBELY_BACKEND="supabase", TINDER_PORT="8082",
               VIBELY_DB_URL="jdbc:postgresql://127.0.0.1:54322/postgres",
               VIBELY_DB_USER=url.username, VIBELY_DB_PASSWORD=url.password,
               SUPABASE_SECRET_KEY=values.get("SECRET_KEY") or values["SERVICE_ROLE_KEY"])
    os.execve("./kotlin",["./kotlin","run","-m","server"],env)

if __name__=="__main__":
    main()
