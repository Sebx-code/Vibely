"""Start the local app without writing keys to the checkout or passing them as CLI arguments."""
import argparse
import ipaddress
import json
import os
from pathlib import Path
import shlex
import shutil
import subprocess
from urllib.parse import urlparse

ROOT = Path(__file__).resolve().parents[1]
CLI = os.environ.get("SUPABASE_CLI") or shutil.which("supabase")

def require_cli():
    if not CLI:
        raise SystemExit("Install Supabase CLI 3.6.0 or set SUPABASE_CLI to the binary.")
    version = subprocess.check_output([CLI, "--version"], text=True).strip()
    if version != "3.6.0":
        raise SystemExit("Expected the pinned Supabase CLI 3.6.0.")

def loopback_only(bindings):
    hosts = [entry["HostIp"] for service in bindings for items in (service or {}).values() for entry in (items or [])]
    return bool(hosts) and all(ipaddress.ip_address(host).is_loopback for host in hosts)

def check_ports():
    names = subprocess.check_output(["docker","ps","--format","{{.Names}}"],text=True).splitlines()
    containers = [n for n in names if n.startswith("supabase_") and n.endswith("_vibely-local")]
    if not containers:
        raise SystemExit("Vibely is not running.")
    data = subprocess.check_output(["docker","inspect","--format","{{json .NetworkSettings.Ports}}",*containers],text=True)
    if not loopback_only([json.loads(line) for line in data.splitlines()]):
        raise SystemExit("Docker published ports outside localhost. Check Docker Desktop network settings.")

def start():
    require_cli()
    network = "vibely-loopback"
    if subprocess.run(["docker","network","inspect",network],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL).returncode:
        subprocess.run(["docker","network","create","--driver","bridge","-o",
                        "com.docker.network.bridge.host_binding_ipv4=127.0.0.1",network],check=True)
    subprocess.run([CLI,"start","--network-id",network,"-x",
                    "studio,postgres-meta,edge-runtime,logflare,vector,supavisor,imgproxy"],
                   cwd=ROOT,stdout=subprocess.DEVNULL,check=True)
    try:
        check_ports()
    except (Exception,SystemExit):
        subprocess.run([CLI,"stop","--project-id","vibely-local"],cwd=ROOT,check=True)
        raise
    print("Vibely is listening on loopback only.")

def local_status():
    require_cli()
    check_ports()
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
    parser.add_argument("component",choices=["start","server","admin"])
    args = parser.parse_args()
    if args.component=="start":
        return start()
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
    env.update(VIBELY_DEPLOYMENT="local", VIBELY_BACKEND="supabase", VIBELY_PORT="8082",
               VIBELY_DB_URL="jdbc:postgresql://127.0.0.1:54322/postgres",
               VIBELY_DB_USER=url.username, VIBELY_DB_PASSWORD=url.password,
               SUPABASE_SECRET_KEY=values.get("SECRET_KEY") or values["SERVICE_ROLE_KEY"])
    os.execve("./kotlin",["./kotlin","run","-m","server"],env)

if __name__=="__main__":
    main()
