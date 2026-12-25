# SPDX-License-Identifier: GPL-3.0-only
"""Inspect the exact staged files without printing any matching secrets."""
import hashlib
import io
from pathlib import Path
import re
import posixpath
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[1]


def git(*args):
    return subprocess.check_output(['git', *args], cwd=ROOT)


def main():
    # Use the exact tree that would be included in git archive.
    tree = git('write-tree').decode().strip()
    archive = zipfile.ZipFile(io.BytesIO(git('archive', '--format=zip', tree)))
    binary = dict(line.split('  ', 1)[::-1] for line in
                  archive.read('scripts/assets.sha256').decode().splitlines())
    names = set(n for n in archive.namelist() if not n.endswith('/'))
    failures = []
    for path, digest in binary.items():
        if path not in names or hashlib.sha256(archive.read(path)).hexdigest() != digest:
            failures.append(f'{path} missing or SHA-256 mismatch')
    forbidden = re.compile(
        r'(?i)(^|/)(\.env(?:\..*)?|\.gradle|build|out|local\.properties|'
        r'gradle\.properties|credentials\..+|secrets?\..+|signing\.properties|'
        r'(?:settings|auth|tokens|config|google-services)\.json|Kadr-(?:settings|profile)[^/]*\.json|'
        r'^KadrAI|history|Kadr-self-test\.txt|__pycache__)(/|$)|'
        r'\.(apk|aab|exe|dll|msi|zip|7z|dpapi|keystore|jks|p12|pfx|pem|key|log|db|sqlite3?|hprof|dmp|pyc)$')
    sensitive = re.compile(
        rb'-----BEGIN (?:\w+ )?PRIVATE KEY-----|(?:sk-|gh[pousr]_|github_pat_|AIza)[a-zA-Z0-9_-]{24,}|'
        rb'(?i:(?:api[_-]?key|access[_-]?token|refresh[_-]?token|client[_-]?secret|password)'
        rb'''["']?\s*[:=]\s*["'][\w./+=-]{20,}["'])|'''
        rb'eyJ[\w-]{12,}\.eyJ[\w-]{10,}\.[\w-]{10,}|'
        rb'(?i:[a-z]:[\\/]+Users[\\/]+[^\\/\r\n ]+|/(?:home|Users)/[^/\r\n ]+/)')
    # Validate the corpus independently of the runner.
    import json
    bench=json.loads(archive.read('tests/benchmark/manifest.json'))
    if [r['id'] for r in bench]!=list(range(1,101)) or any(
            r['sha']!=binary.get("tests/benchmark/shots/%d.png"%r['id']) for r in bench):
        failures.append('Benchmark manifest differs from registered assets')
    version=re.search(rb"versionName '([^']+)'",archive.read('app/build.gradle'))[1]
    if b'VERSION="'+version+b'"' not in archive.read('app/src/main/java/app/kadrai/Releases.java'):
        failures.append('Client version mismatch')
    for path in sorted(names):
        if forbidden.search(path):
            failures.append(f'{path} unexpected local file')
        if path in binary:
            continue
        data = archive.read(path)
        if b'\0' in data or path.lower().endswith(('.jar','.aar','.onnx','.traineddata','.ico','.png','.gif','.woff2')):
            failures.append(f'{path} unregistered binary')
        if sensitive.search(data):
            failures.append(f'{path} possible credential or personal path')
    if archive.read('LICENSE') != archive.read('app/src/main/assets/licenses/GPL-3.0-only.txt'):
        failures.append('APK license differs from LICENSE')
    if not git('ls-files','--stage','gradlew').startswith(b'100755 '):
        failures.append('gradlew is not executable in Git')
    for path in names:
        if not path.endswith('.md'):
            continue
        content = archive.read(path).decode('utf8')
        for link in re.findall(r'\]\(([^)\s]+)\)|<img src="([^"]+)"', content):
            dest = ''.join(link).split('#')[0]
            if not dest or '://' in dest:
                continue
            target = posixpath.normpath(posixpath.join(posixpath.dirname(path), dest))
            if target not in names and not any(p.startswith(target + '/') for p in names):
                failures.append(f'{path} broken link to {target}')
    if failures:
        raise SystemExit('\n'.join(failures))
    print(f'Checked {len(names)} staged files and {len(binary)} pinned assets. Tree {tree}')


if __name__ == '__main__':
    main()
