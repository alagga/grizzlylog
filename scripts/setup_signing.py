#!/usr/bin/env python3
"""Optional desktop recovery/provisioning using the ORIGINAL private bundle only."""
import getpass
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
from configure_signing import load_bundle, verify_cert, PIN

def main():
    if len(sys.argv) != 2:
        sys.exit("Usage: python scripts/setup_signing.py PATH_TO_ORIGINAL_PRIVATE_BUNDLE.txt")
    gh = shutil.which("gh")
    if not gh or not shutil.which("keytool"):
        sys.exit("Install GitHub CLI and Java JDK first.")
    raw = Path(sys.argv[1]).read_text(encoding="utf-8")
    obj, data = load_bundle(raw)
    with tempfile.TemporaryDirectory() as folder:
        key = Path(folder) / "key.jks"
        fd = os.open(key, os.O_CREAT | os.O_EXCL | os.O_WRONLY, 0o600)
        with os.fdopen(fd, "wb") as stream:
            stream.write(data)
        verify_cert(key, obj)
    print("Public SHA-1:", ":".join(PIN["sha1"][i:i+2].upper() for i in range(0,40,2)))
    subprocess.run([gh, "auth", "status", "--hostname", "github.com"], check=True)
    if input("Upload the verified original bundle to alagga/grizzlylog? Type YES: ") != "YES":
        return
    subprocess.run([gh, "secret", "set", "GRIZZLYLOG_SIGNING_BUNDLE", "--repo", "alagga/grizzlylog"],
                   input=raw.encode("utf-8"), check=True)
    print("Original signing bundle uploaded. Preserve the private backup securely.")

if __name__ == "__main__":
    try:
        main()
    except (ValueError, KeyError, TypeError, OSError, subprocess.SubprocessError):
        sys.exit("Signing setup failed; original key must be preserved. Never create a replacement.")
