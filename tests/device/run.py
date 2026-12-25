# SPDX-License-Identifier: GPL-3.0-only
"""Run isolated checks against the installed Kadr APK. Build assembleDebug first."""
import os
from pathlib import Path
import subprocess as sp
import tempfile
import uuid

root=Path(__file__).resolve().parents[2]
sdk=Path(os.environ['ANDROID_HOME'])
jdk=Path(os.environ['JAVA_HOME'])/"bin"
android=sdk/"platforms/android-35/android.jar"
d8=sdk/"build-tools/36.0.0/lib/d8.jar"
adb=[sdk/"platform-tools/adb.exe"]
if os.getenv("ANDROID_SERIAL"):
    adb.extend(["-s",os.environ["ANDROID_SERIAL"]])
classes=root/"app/build/intermediates/javac/debug/compileDebugJavaWithJavac/classes"
classes=Path(os.getenv("KADR_DEVICE_CLASSES",classes))
if not classes.exists():
    raise SystemExit("Run gradle :app:assembleDebug first")
os.environ["JAVA_TOOL_OPTIONS"]="-Xms8m -Xmx192m -XX:+UseSerialGC -XX:ActiveProcessorCount=2"
apk=sp.check_output(adb+["shell","pm","path","app.kadrai"],text=True).strip()
if not apk.startswith("package:/data/app/") or not apk.endswith("/base.apk") or "\n" in apk:
    raise SystemExit("Install Kadr before testing")
with tempfile.TemporaryDirectory() as tmp:
    import json
    fixture = Path(tmp)/"SignedFixture.java"
    signed = (root/"catalog/Kadr-models-v1.signed").read_text("ascii")
    fixture.write_text("package app.kadrai; final class SignedFixture { static final String DATA="
                       +json.dumps(signed)+"; }", encoding="ascii")
    sp.run([jdk/"javac","-encoding","UTF-8","-classpath",os.pathsep.join(map(str,[android,classes])),
            "-d",tmp,fixture,Path(__file__).with_name("DeviceCheck.java")],check=True)
    sp.run([jdk/"java","-cp",d8,"com.android.tools.r8.D8","--min-api","28","--lib",android,
            "--classpath",classes,"--output",tmp,*Path(tmp).rglob("*.class")],check=True)
    dest="/data/local/tmp/kadr-test-"+uuid.uuid4().hex+".dex"
    sp.run(adb+["push",Path(tmp)/"classes.dex",dest],check=True)
    try:
        sp.run(adb+["shell","chmod","444",dest],check=True)
        result=sp.check_output(adb+["shell","CLASSPATH="+dest+":"+apk[8:],"app_process","/system/bin",
                                     "app.kadrai.DeviceCheck"],text=True,encoding="utf-8")
        print(result)
        if "PASS DOCX" not in result: raise SystemExit("Device test incomplete")
    finally:
        sp.run(adb+["shell","rm","-f",dest],check=True)
