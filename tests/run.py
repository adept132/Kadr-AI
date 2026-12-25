# SPDX-License-Identifier: GPL-3.0-only
"""Offline tests, run with py tests/run.py. No credentials needed. Downloads the pinned JSON test dependency once."""
import os
from pathlib import Path
import subprocess
import tempfile

tests = Path(__file__).resolve().parent
src = tests.parent / 'app/src/main/java/app/kadrai'
import sys
sys.path.insert(0,str(tests.parent/'windows/standalone'))
import deps
jdk = Path(os.environ['JAVA_HOME']) / 'bin'
sdk = Path(os.environ['ANDROID_HOME'])
lib = os.getenv('JSON_JAR') or deps.fetch(deps.deps[0])
if not Path(lib).is_file():
    raise SystemExit('Set JSON_JAR to the path of an org.json JAR')
os.environ['JAVA_TOOL_OPTIONS'] = '-Dfile.encoding=UTF-8 -Xms8m -Xmx128m -XX:+UseSerialGC -XX:ActiveProcessorCount=2'
with tempfile.TemporaryDirectory() as tmp:
    cp = os.pathsep.join(map(str, [tmp, lib, sdk/'platforms/android-35/android.jar']))
    files = [src/(name+'.java') for name in ('Words','NormalBounds','TaskFlow','Exact','Risk','EnglishChoice','RussianChoice','RiskV3','Handbook','Residues','Regions','Smart','LocalMath','ChatAccount','ChatStream','Review','StudyRoute','AnswerSections','AnswerConsistency','TaskDetector','Arithmetic','Feedback','Search','Plan','Vision','History','Reply','Usage','Config',
                                             'Provider','Releases','ModelSeed','ModelPolicy','ModelCatalog','ScreenshotFolders')]
    subprocess.run([jdk/'javac','-encoding','UTF-8','-classpath',cp,'-d',tmp,
                    *tests.glob('*.java'), *files], check=True)
    (Path(tmp)/'work').mkdir()
    for case in ('FolderCheck','ApiTest','ReplyTest','StudyTest','ReviewTest','RussianChoiceTest','SmartTest','FlowTest','ConsistencyTest','LanguageTest'):
        subprocess.run([jdk/'java','-ea','-Duser.language=ru','-classpath',cp,'app.kadrai.'+case],check=True,cwd=tmp)
