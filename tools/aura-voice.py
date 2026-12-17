#!/usr/bin/env python3
"""Provision the selected debug installation with temporary Realtime secrets or a personal API key."""
import getpass
import json
import os
import re
from pathlib import Path
import subprocess
import sys
import urllib.error
import urllib.request

serial = os.environ.get("ANDROID_SERIAL")
if not serial or sys.argv[1:] not in ([], ["--disable"], ["--personal"]):
    sys.exit("Set ANDROID_SERIAL and run tools/aura-voice.py [--personal | --disable]")

adb = ["adb", "-s", serial, "shell", "-T", "run-as"]
packages = ("net.prototux.aare", "net.prototux.aura")
package = os.environ.get("AURA_PACKAGE")
if not package:
    installed = [pkg for pkg in packages if subprocess.run(
        adb + [pkg, "true"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL).returncode == 0]
    if len(installed) != 1:
        sys.exit("Select one installed debug app with AURA_PACKAGE=net.prototux.aare or net.prototux.aura")
    package = installed[0]
if package not in packages:
    sys.exit("Unknown Aura debug package")
adb.append(package)
path = "no_backup/aura-voice.json"
if sys.argv[1:] == ["--disable"]:
    subprocess.run(adb + ["rm", "-f", path, path + ".tmp"], check=True)
    sys.exit()

subprocess.run(adb + ["mkdir", "-p", "no_backup"], check=True)
local = Path(__file__).resolve().parents[1] / ".env"
key = os.environ.get("OPENAI_API_KEY")
if not key and local.is_file():
    for line in local.read_text().splitlines():
        name, _, value = line.partition("=")
        if name.strip() == "OPENAI_API_KEY":
            key = value.strip().strip("\"'")
            break
if not key:
    key = getpass.getpass("OpenAI API key (hidden): ")
if sys.argv[1:] == ["--personal"]:
    if not re.fullmatch(r"sk-[A-Za-z0-9_-]+", key):
        sys.exit("Expected an OpenAI API key.")
    credential = {"personal_key": key}
    status = "Personal API key stored on this device. Run with --disable to remove it."
else:
    body = {"expires_after": {"anchor": "created_at", "seconds": 600},
            "session": {"type": "realtime", "model": "gpt-realtime-2.1"}}
    request = urllib.request.Request("https://api.openai.com/v1/realtime/client_secrets",
        data=json.dumps(body).encode(), headers={"Authorization": "Bearer " + key, "Content-Type": "application/json"})
    # Realtime consumes a client secret on connection, including a text-only suggestion.
    secrets = []
    for _ in range(10):
        try:
            with urllib.request.urlopen(request, timeout=15) as response:
                result = json.load(response)
        except urllib.error.URLError as error:
            sys.exit(f"Realtime credential request failed ({getattr(error, 'code', 'connection error')}).")
        if not result.get("value", "").startswith("ek_") or not isinstance(result.get("expires_at"), int):
            sys.exit("Unexpected Realtime credential response.")
        secret = {k: result[k] for k in ("value", "expires_at")}
        secrets.append(secret)
    credential = {"keys": secrets}
    status = "Aura Voice enabled for up to 10 connections within 10 minutes."

subprocess.run(adb + ["sh", "-c", f"'umask 077 && cat > {path}.tmp && mv {path}.tmp {path}'"],
               input=json.dumps(credential).encode(), check=True)
print(status, "Press the voice button while parked.")
