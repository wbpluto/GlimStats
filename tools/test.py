from pathlib import Path
import os
import shutil
import subprocess
import tempfile
import re
import xml.etree.ElementTree as ET

project = Path(__file__).resolve().parent.parent
english = {s.attrib['name']: s for s in ET.parse(project/'app/res/values/strings.xml').getroot()}
chinese = {s.attrib['name']: s for s in ET.parse(project/'app/res/values-zh/strings.xml').getroot()}
assert set(chinese) == {key for key, s in english.items() if s.get('translatable') != 'false'}, 'Missing or unexpected Chinese translations'
for key, translated in chinese.items():
    assert translated.text and translated.text.strip(), f'Empty translation: {key}'
    assert re.findall(r'%\d+\$[ds]|%%', english[key].text) == re.findall(r'%\d+\$[ds]|%%', translated.text), f'Format mismatch: {key}'
print(f'Language resource coverage and placeholders passed ({len(chinese)} translated strings)', flush=True)
jdk = Path(os.environ['JAVA_HOME'])/'bin' if os.environ.get('JAVA_HOME') else Path(shutil.which('javac') or '/opt/homebrew/opt/openjdk@17/bin/javac').parent
if not os.environ.get('JAVA_HOME') and Path('/opt/homebrew/opt/openjdk@17/bin/javac').exists():
    jdk = Path('/opt/homebrew/opt/openjdk@17/bin')
with tempfile.TemporaryDirectory(prefix='perf-metrics-') as temp:
    subprocess.run([str(jdk/'javac'), '--release', '8', '-d', temp,
                    str(project/'app/src/com/wbpluto/glimstats/Metrics.java'),
                    str(project/'app/src/com/wbpluto/glimstats/MetricRows.java'),
                    str(project/'app/src/com/wbpluto/glimstats/GpuTraceData.java'),
                    str(project/'app/src/com/wbpluto/glimstats/GpuTraceCache.java'),
                    str(project/'app/src/com/wbpluto/glimstats/GpuWorkData.java'),
                    *map(str,project.glob('app/third_party/**/src/main/java/**/*.java')),
                    *map(str,(project/'app/tests').glob('**/*.java'))], check=True)
    for test in ['MetricsTest', 'MetricRowsTest', 'GpuTraceDataTest', 'GpuWorkDataTest', 'SpakeTest']:
        subprocess.run([str(jdk/'java'), '-cp', temp, 'com.wbpluto.glimstats.'+test], check=True)
