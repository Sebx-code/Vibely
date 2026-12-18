"""Build and sign Vibely privately. Never upload an APK or contact testers."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import secrets
import shutil
import subprocess
import tempfile
import xml.etree.ElementTree as ET
from urllib.request import build_opener, HTTPRedirectHandler

ROOT = Path(__file__).resolve().parents[1]
KEYS = Path.home() / ".config/vibely/signing"
APP = "com.sebxcode.vibely"
PROJECT = "https://jjrccndwxqgcvgwihtil.supabase.co"
LOCAL = "http://127.0.0.1:8082"
SDK = Path(os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or
           Path.home() / "Library/Android/sdk") / "build-tools/37.0.0"


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


def validate_origin(origin):
    if not re.fullmatch(r"https://(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}", origin):
        raise ValueError("Indique une origine HTTPS sans chemin, port ni identifiants.")


def preflight(origin):
    validate_origin(origin)
    http = build_opener(NoRedirect())
    with http.open(origin + "/health", timeout=60) as response:
        if response.read(64).strip() != b"Vibely":
            raise ValueError("API Vibely indisponible.")
    with http.open(origin + "/api/mobile-config", timeout=30) as response:
        data = json.loads(response.read(8192))
    if data.get("supabaseUrl") != PROJECT or not str(data.get("publishableKey")).startswith("sb_publishable_"):
        raise ValueError("Configuration Supabase inattendue.")


def run(*args, cwd=ROOT):
    subprocess.run(args, check=True, cwd=cwd)


def credentials():
    key, password = KEYS / "vibely-beta.p12", KEYS / "password"
    if not KEYS.exists():
        KEYS.mkdir(parents=True, mode=0o700)
        password.write_text(secrets.token_urlsafe(36) + "\n")
        run("keytool", "-genkeypair", "-storetype", "PKCS12", "-keystore", key,
            "-alias", "vibely-beta", "-keyalg", "RSA", "-keysize", "3072",
            "-validity", "10000", "-dname", "CN=Vibely Beta", "-storepass:file", password)
    if not key.is_file() or not password.is_file() or any(p.stat().st_mode & 0o077 for p in (KEYS,key,password)):
        raise RuntimeError("Signature incomplète ou permissions trop larges. Restaurer la sauvegarde privée.")
    return key, password


def remote_sources(folder, origin):
    validate_origin(origin)
    # Only committed sources and the local public Firebase configuration enter this build.
    with tempfile.TemporaryFile() as archive:
        subprocess.run(["git","archive","HEAD","app","core","server","kotlin","project.yaml","libs.versions.toml"],
                       stdout=archive, cwd=ROOT, check=True)
        archive.seek(0)
        subprocess.run(["tar","-xf","-"], stdin=archive, cwd=folder, check=True)
    resource = Path("app/androidApp/res/values/vibely_firebase.xml")
    shutil.copyfile(ROOT/resource, folder/resource)
    source = folder/"app/shared/src@android/data/ApiConfig.kt"
    text = source.read_text()
    if text.count(LOCAL) != 1:
        raise ValueError("Vérifier la configuration Android avant de compiler.")
    source.write_text(text.replace(LOCAL, origin))
    network = folder/"app/androidApp/res/xml/network_security_config.xml"
    policy = ET.parse(network)
    for rule in policy.findall("./domain-config"):
        policy.getroot().remove(rule)
    policy.write(network, encoding="utf-8", xml_declaration=True)


def build(source, target, temp):
    config = source/"app/androidApp/res/values/vibely_firebase.xml"
    app_id = ET.parse(config).findtext("./string[@name='google_app_id']")
    if app_id != "1:223669952748:android:657b530713660880aa45c9":
        raise ValueError("Enregistrement Android Firebase incorrect.")
    run("./kotlin", "build", "-m", "androidApp", "-v", "release", cwd=source)
    sign_release(source, target, temp)


def sign_release(source, target, temp):
    artifacts = list((source/"build/tasks/_androidApp_buildAndroidRelease").glob("*.apk"))
    if not artifacts:
        artifacts = list((source/"build/tasks/_androidApp_buildAndroidRelease/gradle-project/build/_app_androidApp/outputs/apk/release").glob("*.apk"))
    if len(artifacts) != 1:
        raise RuntimeError("Un seul APK release est attendu.")
    raw = artifacts[0]
    badging = subprocess.check_output([SDK/"aapt2","dump","badging",raw],text=True)
    match = re.search(r"versionCode='(\d+)' versionName='([0-9a-zA-Z.-]+)'",badging)
    if not match or f"package: name='{APP}'" not in badging or "application-debuggable" in badging:
        raise ValueError("Identité ou variante Android incorrecte.")
    name = f"Vibely-{match[2]}-{target}.apk"
    if match[2] == "unspecified":
        raise ValueError("Version Android absente.")
    output = ROOT/"build/private-beta"
    output.mkdir(exist_ok=True, parents=True)
    aligned = temp/"aligned.apk"
    run(SDK/"zipalign", "-P", "16", "-f", "4", raw, aligned)
    key, password = credentials()
    signed = temp/name
    run(SDK/"apksigner","sign","--ks",key,"--ks-key-alias","vibely-beta",
        "--ks-pass",f"file:{password}","--out",signed,aligned)
    run(SDK/"apksigner","verify","--verbose","--print-certs",signed)
    run(SDK/"zipalign","-c","-P","16","4",signed)
    digest = hashlib.sha256(signed.read_bytes()).hexdigest()
    mapping = source/"build/tasks/_androidApp_buildAndroidRelease/gradle-project/build/_app_androidApp/outputs/mapping/release/mapping.txt"
    if mapping.exists():
        shutil.copyfile(mapping, output/(name+".mapping.txt"))
    shutil.copyfile(signed,output/name)
    (output/(name+".sha256")).write_text(f"{digest}  {name}\n")
    print(output/name)


def main():
    os.umask(0o077)
    parser = argparse.ArgumentParser(description=__doc__)
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--local",action="store_true")
    group.add_argument("--api",help="Origine HTTPS de l’API de bêta")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="vibely-beta-") as directory:
        temp = Path(directory)
        if args.local:
            build(ROOT,"local",temp)
        else:
            preflight(args.api)
            remote_sources(temp,args.api)
            build(temp,"privee",temp)


if __name__ == "__main__":
    main()
