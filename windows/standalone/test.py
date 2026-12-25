# SPDX-License-Identifier: GPL-3.0-only
from build import *
# Legacy OCR fixtures and assertions use Russian. English UI is also exercised below.
os.environ['JAVA_TOOL_OPTIONS']+=' -Duser.language=ru -Duser.language.display=ru'
native(test=True)
sys.path.insert(0,str(root/"tests"))
from clipboard import run_reader
folder=build/'tests';folder.mkdir(exist_ok=True)
cp=os.pathsep.join(map(str,[folder,dest/'*']))
run(bin/'javac.exe','-encoding','utf8','-cp',cp,'-d',folder,*list((root/'tests').glob('*.java')))
run(bin/'java.exe','-ea','-cp',cp,'app.kadrai.CatalogTest',root.parents[1]/'catalog/Kadr-models-v1.signed')
run_reader(build,bin/'java.exe',cp)
run(bin/'java.exe','-ea','-Xmx256m','-Dfile.encoding=UTF-8','-cp',cp,'app.kadrai.QuizTest')
run(bin/'java.exe','-ea','-Xmx256m','-Dfile.encoding=UTF-8','-cp',cp,'app.kadrai.BalanceTest')
run(bin/'java.exe','-ea','-Xmx256m','-Dfile.encoding=UTF-8','-cp',cp,'app.kadrai.Check')

run(bin/'java.exe','-ea','-Xmx256m','-Dfile.encoding=UTF-8','-cp',cp,'app.kadrai.MonitorTest')
run(bin/'java.exe','-ea','-Xmx256m','-Dfile.encoding=UTF-8','-cp',cp,'app.kadrai.P1Check')
run(bin/'java.exe','-ea','-Xmx256m','-Dfile.encoding=UTF-8','-cp',cp,'app.kadrai.Visual')

run(bin/'java.exe','-ea','-Xmx256m','-Dfile.encoding=UTF-8','-Duser.language=en','-Duser.language.display=en','-cp',cp,'app.kadrai.Visual')
