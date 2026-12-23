"""Run isolated device layout/language tests; no global font/settings changes. Explicit ADB target required."""
from pathlib import Path
import argparse
import os
import shutil
import subprocess
import zipfile
import xml.etree.ElementTree as ET
import time
import shlex
from datetime import datetime

parser = argparse.ArgumentParser()
parser.add_argument('--serial', required=True)
parser.add_argument('--probe', choices=['layout', 'language', 'compatibility', 'collector', 'gpu-load', 'wireless', 'recovery', 'touch'], default='layout')
parser.add_argument('--output', help='Evidence directory relative to project records/')
parser.add_argument('--wireless-connect-port', type=int, default=0, help='Optional same-device TLS endpoint; unpaired test identity must be rejected')
args = parser.parse_args()
project = Path(__file__).resolve().parent.parent
android_ns = '{http://schemas.android.com/apk/res/android}'
production_manifest = ET.parse(project/'app/AndroidManifest.xml').getroot()
sdk = production_manifest.find('uses-sdk').attrib
version = production_manifest.attrib[android_ns+'versionName']
min_api, target_api = sdk[android_ns+'minSdkVersion'], sdk[android_ns+'targetSdkVersion']
build = project / 'records' / (args.output or (args.probe+'-'+datetime.now().strftime('%Y%m%d-%H%M%S')))
if not build.resolve().is_relative_to((project/'records').resolve()):
    raise SystemExit('Output must stay under project records/')
build.mkdir(parents=True, exist_ok=True)
bt = Path(os.environ.get('ANDROID_BUILD_TOOLS', project / 'tools/android-compat/android-11'))
jar = Path(os.environ.get('ANDROID_JAR', project / 'tools/android-compat/android-9/android.jar'))
jdk = Path(os.environ['JAVA_HOME'])/'bin' if os.environ.get('JAVA_HOME') else Path(shutil.which('javac') or '/opt/homebrew/opt/openjdk@17/bin/javac').parent
if not os.environ.get('JAVA_HOME') and Path('/opt/homebrew/opt/openjdk@17/bin/javac').exists():
    jdk = Path('/opt/homebrew/opt/openjdk@17/bin')
adb = ['adb', '-s', args.serial]
package = 'com.wbpluto.glimstats.layouttest'
probe = {'language':'LanguageProbe','layout':'LayoutProbe','compatibility':'CompatibilityProbe','collector':'CollectorProbe','gpu-load':'GpuLoadProbe','wireless':'WirelessProbe','recovery':'RecoveryProbe','touch':'TouchProbe'}[args.probe]

def run(*command, **kwargs):
    return subprocess.run(list(map(str, command)), check=True, **kwargs)

manifest = build / 'AndroidManifest.xml'
manifest.write_text(f'''<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{package}" android:versionName="{version}">
<uses-sdk android:minSdkVersion="{min_api}" android:targetSdkVersion="{target_api}"/>
<uses-permission android:name="android.permission.INTERNET"/>
<uses-permission android:name="android.permission.FOREGROUND_SERVICE"/>
{'<uses-permission android:name="android.permission.DUMP"/>' if args.probe == 'compatibility' else ''}
<application android:label="GlimStats Test" android:theme="@android:style/Theme.Material.NoActionBar">
<provider android:name="com.wbpluto.glimstats.CollectorProvider" android:authorities="{package}.collector" android:exported="true" android:permission="android.permission.DUMP"/>
<activity android:name="com.wbpluto.glimstats.MainActivity" android:exported="true"/>
<service android:name="com.wbpluto.glimstats.PairingService" android:exported="false"/>
<service android:name="com.wbpluto.glimstats.PerfService" android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE" android:exported="true"><intent-filter><action android:name="android.accessibilityservice.AccessibilityService"/></intent-filter><meta-data android:name="android.accessibilityservice" android:resource="@xml/accessibility"/></service>
<receiver android:name="com.wbpluto.glimstats.RecoveryReceiver" android:exported="false"/>
{'<activity android:name="com.wbpluto.glimstats.GpuLoadProbe$LoadActivity" android:exported="false"/>' if args.probe == 'gpu-load' else ''}
{'<activity android:name="com.wbpluto.glimstats.TouchProbe$Target" android:exported="false"/>' if args.probe == 'touch' else ''}
</application>
<instrumentation android:name="com.wbpluto.glimstats.{probe}" android:targetPackage="{package}"/>
</manifest>''')
classes, dex, generated = build / 'classes', build / 'dex', build / 'generated'
for folder in (classes, dex, generated):
    if folder.exists():
        shutil.rmtree(folder)
    folder.mkdir()
source = project / 'app/src/com/wbpluto/glimstats'
run(bt/'aapt', 'package', '-f', '-m', '--custom-package', 'com.wbpluto.glimstats', '-M', manifest, '-I', jar,
    '-S', project/'app/res', '-A', project/'app/assets', '-J', generated, '-F', build/'unsigned.apk')
run(jdk/'javac', '--release', '8', '-cp', jar, '-d', classes,
    *source.glob('*.java'), *project.glob('app/third_party/**/src/main/java/**/*.java'), *generated.glob('**/*.java'),
    project/('app/androidTests/com/wbpluto/glimstats/'+probe+'.java'))
run(jdk/'java', '-cp', bt/'lib/d8.jar', 'com.android.tools.r8.D8', '--min-api', min_api, '--lib', jar, '--output', dex, *classes.glob('**/*.class'))
with zipfile.ZipFile(build/'unsigned.apk', 'a') as apk:
    apk.write(dex/'classes.dex', 'classes.dex')
run(bt/'zipalign', '-f', '4', build/'unsigned.apk', build/'aligned.apk')
password = os.environ.get('SIGNING_PASSWORD') or (project/'.private/signing-password').read_text().strip()
run(jdk/'java', '-jar', bt/'lib/apksigner.jar', 'sign', '--ks', os.environ.get('SIGNING_KEYSTORE', str(project/'.private/local-signing.p12')),
    '--ks-pass', 'env:PERF_SIGNING_PASSWORD', '--out', build/'test.apk', build/'aligned.apk', env=dict(os.environ, PERF_SIGNING_PASSWORD=password))
run(jdk/'java', '-jar', bt/'lib/apksigner.jar', 'verify', '--verbose', '--min-sdk-version', min_api, build/'test.apk')
existing = run(*adb, 'shell', 'pm', 'list', 'packages', package, capture_output=True, text=True)
if existing.stdout.strip():
    raise SystemExit('Test package already exists; refusing to replace its data.')
# Use streamed delivery for these small probes. Per-app verification prompts can
# still block installation; a timeout is not proof of an incremental-ADB fault.
run(*adb, 'install', '--no-incremental', build/'test.apk', timeout=90)
try:
    if args.probe == 'compatibility':
        run(*adb, 'shell', 'pm', 'grant', package, 'android.permission.DUMP')
    if args.probe == 'language':
        # Wake immediately before UI work: build/install can outlast the device's idle timer.
        run(*adb, 'shell', 'input', 'keyevent', 'KEYCODE_WAKEUP')
    if args.probe == 'gpu-load':
        instrument = subprocess.Popen(adb+['shell','am','instrument','-w',package+'/com.wbpluto.glimstats.'+probe],stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True)
        marker='/sdcard/Android/data/'+package+'/files/gpu-ready'
        deadline=time.monotonic()+20
        while time.monotonic()<deadline:
            if subprocess.run(adb+['shell','test','-f',marker]).returncode==0: break
            time.sleep(0.2)
        else: raise RuntimeError('GPU activity did not become ready')
        config='buffers { size_kb: 512 fill_policy: RING_BUFFER } data_sources { config { name: "linux.ftrace" ftrace_config { ftrace_events: "power/gpu_work_period" buffer_size_kb: 64 drain_period_ms: 500 } } } duration_ms: 6500'
        capture=run(*adb,'shell','perfetto','--txt','-c','-','-o','-',input=config.encode(),capture_output=True,timeout=15)
        (build/'load.trace').write_bytes(capture.stdout)
        (build/'load-trace.log').write_bytes(capture.stderr)
        samples=[]
        for _ in range(3):
            time.sleep(10)
            samples.append(run(*adb,'shell','dumpsys','activity','service','com.wbpluto.glimstats/.PerfService',capture_output=True,text=True).stdout)
        (build/'production-load.txt').write_text('\n'.join(samples))
        (build/'load.png').write_bytes(run(*adb,'exec-out','screencap','-p',capture_output=True).stdout)
        result=subprocess.CompletedProcess([],0,instrument.communicate(timeout=15)[0],'')
    elif args.probe == 'collector':
        instrument = subprocess.Popen(adb+['shell','am','instrument','-w',package+'/com.wbpluto.glimstats.'+probe],stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True)
        # Instrumentation starts a new app process. Wait for it before attaching the helper.
        marker='/sdcard/Android/data/'+package+'/files/collector-ready'
        deadline=time.monotonic()+15
        while time.monotonic()<deadline:
            if subprocess.run(adb+['shell','test','-f',marker]).returncode==0: break
            time.sleep(0.2)
        apk=run(*adb,'shell','pm','path',package,capture_output=True,text=True).stdout.strip().split(':',1)[1]
        command='CLASSPATH='+shlex.quote(apk)+' setsid nohup app_process /system/bin --nice-name=glimstats-adb-test com.wbpluto.glimstats.AdbCollector '+package+' >/data/local/tmp/glimstats-adb-test.log 2>&1 </dev/null & sleep 1'
        run(*adb,'shell',command)
        output=instrument.communicate(timeout=65)[0]
        result=subprocess.CompletedProcess([],0,output,'')
        log=run(*adb,'shell','cat','/data/local/tmp/glimstats-adb-test.log',capture_output=True,text=True).stdout
        (build/'helper.txt').write_text(log)
        print(log)
    else:
        extra=['-e','connect_port',str(args.wireless_connect_port)] if args.probe=='wireless' and args.wireless_connect_port else []
        result = run(*adb, 'shell', 'am', 'instrument', '-w', *extra, package+'/com.wbpluto.glimstats.'+probe, capture_output=True, text=True)
    (build/'results.txt').write_text(result.stdout+result.stderr)
    print(result.stdout)
    expected = {'language':'PASS: language checks','layout':'PASS: 120 device layout cases','compatibility':'PASS: compatibility probe','collector':'PASS: collector checks','gpu-load':'PASS: GPU workload','wireless':'PASS: wireless checks','recovery':'PASS: recovery checks','touch':'PASS: touch receiver completed'}[args.probe]
    if expected not in result.stdout:
        raise RuntimeError('Device validation failed; see results.txt')
    if args.probe in ('language','layout','touch'):
        run(*adb, 'pull', '/sdcard/Android/data/'+package+'/files', build/'renders')
finally:
    if args.probe == 'collector':
        run(*adb,'shell','pkill -f ^glimstats-adb-test$ || true')
        run(*adb,'shell','rm -f /data/local/tmp/glimstats-adb-test.log')
    run(*adb, 'uninstall', package)
