#!/usr/bin/env python3
"""One-time GrizzlyLog maintainer signing setup. Run locally, not in CI."""
import base64
import getpass
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys

REPO = 'alagga/grizzylog'
ALIAS = 'grizzlylog'
NAMES = ('GRIZZLYLOG_KEYSTORE_B64', 'GRIZZLYLOG_STORE_PASSWORD',
         'GRIZZLYLOG_KEY_ALIAS', 'GRIZZLYLOG_KEY_PASSWORD')
PIN = 'GRIZZLYLOG_SIGNER_SHA1'

def run(args, *, data=None, env=None, capture=False):
    return subprocess.run(args, input=data, env=env, check=True,
                          stdout=subprocess.PIPE if capture else None).stdout

def main():
    gh = shutil.which('gh')
    keytool = shutil.which('keytool')
    if not keytool and os.environ.get('JAVA_HOME'):
        candidate = Path(os.environ['JAVA_HOME']) / 'bin' / ('keytool.exe' if os.name == 'nt' else 'keytool')
        if candidate.is_file():
            keytool = str(candidate)
    if not gh or not keytool:
        raise SystemExit('Install GitHub CLI (gh) and a Java JDK (keytool), then run again.')
    if not sys.stdin.isatty():
        raise SystemExit('Use an interactive local terminal for the hidden password prompt.')
    run([gh, 'auth', 'status', '--hostname', 'github.com'])
    secrets = set(x['name'] for x in json.loads(run([gh, 'secret', 'list', '--repo', REPO, '--json', 'name'], capture=True)))
    variables = {x['name']: x['value'] for x in json.loads(run([gh, 'variable', 'list', '--repo', REPO, '--json', 'name,value'], capture=True))}
    pin = variables.get(PIN, '').replace(':','').strip().lower()
    if pin and (len(pin) != 40 or any(c not in '0123456789abcdef' for c in pin)):
        raise SystemExit('Invalid existing certificate pin. Stop and review repository settings.')
    folder = Path.home() / '.grizzlylog-signing'
    key = folder / 'grizzlylog-signing.jks'
    existing = key.is_file()
    if (pin or secrets.intersection(NAMES)) and not existing:
        raise SystemExit(f'Signing configuration exists. Restore the ORIGINAL keystore at {key}; never generate a replacement.')
    folder.mkdir(mode=0o700, exist_ok=True)
    if os.name != 'nt':
        os.chmod(folder, 0o700)
    print(f'Repository: {REPO}\nLocal key: {key}')
    print('The private key stays in this folder and in encrypted GitHub Actions secrets. Back it up securely.')
    if input('Continue? Type YES: ').strip() != 'YES':
        return
    password = getpass.getpass('Keystore password (new or existing; at least 16 characters): ')
    if len(password) < 16 or any(c in password for c in '\r\n\x00'):
        raise SystemExit('Use at least 16 characters, without line breaks.')
    if not existing and password != getpass.getpass('Repeat password: '):
        raise SystemExit('Passwords differ. No key created.')
    env = dict(os.environ, GRIZZLYLOG_LOCAL_SIGN_PASS=password)
    if not existing:
        run([keytool, '-genkeypair', '-keystore', str(key), '-storetype', 'JKS', '-alias', ALIAS,
             '-keyalg', 'RSA', '-keysize', '3072', '-validity', '10000',
             '-dname', 'CN=GrizzlyLog, O=GrizzlyLog', '-storepass:env', 'GRIZZLYLOG_LOCAL_SIGN_PASS',
             '-keypass:env', 'GRIZZLYLOG_LOCAL_SIGN_PASS'], env=env)
    if os.name != 'nt':
        os.chmod(key, 0o600)
    cert = run([keytool, '-exportcert', '-keystore', str(key), '-storetype', 'JKS', '-alias', ALIAS,
                '-storepass:env', 'GRIZZLYLOG_LOCAL_SIGN_PASS'], env=env, capture=True)
    fingerprint = hashlib.sha1(cert).hexdigest()
    if pin and pin != fingerprint:
        raise SystemExit('Certificate differs from the registered pin. No GitHub secrets changed.')
    if secrets.intersection(NAMES) and not pin:
        print('Existing unpinned signing secrets detected. Confirm that this is the original key, not a replacement.')
        if input('Type ORIGINAL to continue: ').strip() != 'ORIGINAL':
            return
    print('Public SHA-1: ' + ':'.join(fingerprint[i:i+2].upper() for i in range(0,40,2)))
    print('Writing four GitHub Actions secrets via standard input. No secret values will be printed.')
    values = (base64.b64encode(key.read_bytes()), password.encode('utf-8'), ALIAS.encode('utf-8'), password.encode('utf-8'))
    # Pin first: a partial upload fails closed in CI. Rerun with the same local key to recover.
    if not pin:
        run([gh, 'variable', 'set', PIN, '--repo', REPO, '--body', fingerprint])
    for name,value in zip(NAMES,values):
        run([gh, 'secret', 'set', name, '--repo', REPO], data=value)
    print('Signing configuration uploaded. Back up the JKS and store its password in your password manager.')
    print('Send ONLY the public SHA-1 to the development chat, never the key or password.')

if __name__ == '__main__':
    try:
        main()
    except subprocess.CalledProcessError:
        sys.exit('A command failed. Preserve your local keystore; rerun with the same key/password after resolving the error.')
    except KeyboardInterrupt:
        sys.exit('\nCancelled. Preserve any generated keystore.')
