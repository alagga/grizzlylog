#!/usr/bin/env python3
"""Materialize the pinned signing key only on the CI runner. Never print secrets."""
import base64
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
PIN = json.loads((ROOT / "config/signing-cert.json").read_text())

def load_bundle(raw):
    obj = json.loads(raw)
    if set(obj) != {"version", "keystore_b64", "store_password", "key_alias", "key_password"} or obj["version"] != 1:
        raise ValueError("Invalid bundle structure")
    for field in ("store_password", "key_alias", "key_password"):
        if not isinstance(obj[field], str) or not re.fullmatch(r"[A-Za-z0-9_-]{1,128}", obj[field]):
            raise ValueError("Invalid bundle field")
    if obj["key_alias"] != "grizzlylog":
        raise ValueError("Unexpected alias")
    if min(len(obj["store_password"]), len(obj["key_password"])) < 16:
        raise ValueError("Invalid password")
    data = base64.b64decode(obj["keystore_b64"], validate=True)
    if not 100 <= len(data) <= 32768:
        raise ValueError("Invalid keystore size")
    return obj, data

def verify_cert(key, obj):
    env = dict(os.environ, GRIZZLYLOG_VERIFY_PASSWORD=obj["store_password"])
    cert = subprocess.run(
        ["keytool", "-exportcert", "-keystore", str(key), "-storetype", "JKS",
         "-alias", obj["key_alias"], "-storepass:env", "GRIZZLYLOG_VERIFY_PASSWORD"],
        env=env, check=True, stdout=subprocess.PIPE, stderr=subprocess.PIPE
    ).stdout
    if hashlib.sha1(cert).hexdigest() != PIN["sha1"] or hashlib.sha256(cert).hexdigest() != PIN["sha256"]:
        raise ValueError("Certificate pin mismatch")

def main():
    raw = os.environ.get("GRIZZLYLOG_SIGNING_BUNDLE", "")
    if not raw:
        sys.exit("::error::Stable signing secret GRIZZLYLOG_SIGNING_BUNDLE is missing. No disposable APK will be built.")
    key = Path(os.environ["RUNNER_TEMP"]) / "grizzlylog-signing.jks"
    try:
        obj, data = load_bundle(raw)
        # GitHub masks the full secret; mask individual fields too.
        for value in (obj["store_password"], obj["key_password"], obj["keystore_b64"]):
            print("::add-mask::" + value, flush=True)
        fd = os.open(key, os.O_CREAT | os.O_EXCL | os.O_WRONLY, 0o600)
        with os.fdopen(fd, "wb") as stream:
            stream.write(data)
        verify_cert(key, obj)
        with open(os.environ["GITHUB_ENV"], "a", encoding="utf-8") as stream:
            for name, value in {
                "GRIZZLYLOG_KEYSTORE": str(key),
                "GRIZZLYLOG_STORE_PASSWORD": obj["store_password"],
                "GRIZZLYLOG_KEY_ALIAS": obj["key_alias"],
                "GRIZZLYLOG_KEY_PASSWORD": obj["key_password"],
                "GRIZZLYLOG_EXPECTED_SHA1": PIN["sha1"],
                "GRIZZLYLOG_EXPECTED_SHA256": PIN["sha256"],
            }.items():
                stream.write(f"{name}={value}\n")
        print("Stable certificate pin verified before build.")
    except (ValueError, KeyError, TypeError, OSError, subprocess.SubprocessError):
        key.unlink(missing_ok=True)
        sys.exit("::error::Signing configuration invalid or certificate mismatch. No APK produced; restore original signing bundle.")

if __name__ == "__main__":
    main()
