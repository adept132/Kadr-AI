# SPDX-License-Identifier: GPL-3.0-only
"""Run the real Java reader against a private copy of the helper built with synthetic Win32 input."""
from pathlib import Path
import tempfile,shutil,os,subprocess

def run_reader(build,java,cp):
    with tempfile.TemporaryDirectory(prefix="clipboard-test-",dir=build) as tmp:
        target=Path(tmp)
        shutil.copyfile(build/'TestClipboard.exe',target/'Native.exe')
        shutil.copyfile(build/'input/kadr.jar',target/'kadr.jar')
        subprocess.run([java,'-ea','-Dfile.encoding=UTF-8','-cp',str(target/'kadr.jar')+os.pathsep+cp,
                        'app.kadrai.FeedTest',target,build/'TestClipboard.exe'],check=True,cwd=build,timeout=15)
