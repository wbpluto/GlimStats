from pathlib import Path
import subprocess
import zipfile
import os
import shutil
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parent
project = root.parent
android_ns = '{http://schemas.android.com/apk/res/android}'
min_api = ET.parse(root/'AndroidManifest.xml').getroot().find('uses-sdk').attrib[android_ns+'minSdkVersion']
bt = Path(os.environ.get('ANDROID_BUILD_TOOLS', project / 'tools/android-compat/android-11'))
jar = Path(os.environ.get('ANDROID_JAR', project / 'tools/android-compat/android-9/android.jar'))

jdk = Path(os.environ['JAVA_HOME'])/'bin' if os.environ.get('JAVA_HOME') else Path(shutil.which('javac') or '/opt/homebrew/opt/openjdk@17/bin/javac').parent
# macOS /usr/bin/javac is a launcher, not a JDK installation.
if not os.environ.get('JAVA_HOME') and Path('/opt/homebrew/opt/openjdk@17/bin/javac').exists():
    jdk = Path('/opt/homebrew/opt/openjdk@17/bin')
build = root / 'build'
if build.exists():
    shutil.rmtree(build)
classes = build / 'classes'
dex = build / 'dex'
classes.mkdir(parents=True, exist_ok=True)
dex.mkdir(parents=True, exist_ok=True)

def run(*args):
    subprocess.run([str(a) for a in args], check=True)

generated = build / 'generated'
generated.mkdir()
run(bt/'aapt', 'package', '-f', '-m', '-M', root/'AndroidManifest.xml', '-I', jar, '-S', root/'res', '-A', root/'assets', '-J', generated, '-F', build/'unsigned.apk')
run(jdk/'javac', '--release', '8', '-cp', jar, '-d', classes, *root.glob('src/**/*.java'), *root.glob('third_party/**/src/main/java/**/*.java'), *generated.glob('**/*.java'))
run(jdk/'java', '-cp', bt/'lib/d8.jar', 'com.android.tools.r8.D8', '--min-api', min_api, '--lib', jar, '--output', dex, *classes.glob('**/*.class'))
with zipfile.ZipFile(build/'unsigned.apk', 'a') as z:
    z.write(dex/'classes.dex', 'classes.dex')
run(bt/'zipalign', '-f', '4', build/'unsigned.apk', build/'aligned.apk')
ks = Path(os.environ.get('SIGNING_KEYSTORE', project/'.private/local-signing.p12'))
password_file = project/'.private/signing-password'
password = os.environ.get('SIGNING_PASSWORD')
if not password and password_file.exists():
    password = password_file.read_text().strip()
if not password:
    raise SystemExit('Set SIGNING_PASSWORD (and optionally SIGNING_KEYSTORE); existing device updates require the original key.')
sign_env = dict(os.environ, PERF_SIGNING_PASSWORD=password)
if not ks.exists():
    ks.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run([str(jdk/'keytool'), '-genkeypair', '-keystore', str(ks), '-storepass:env', 'PERF_SIGNING_PASSWORD', '-alias', 'perf', '-keyalg', 'RSA', '-keysize', '2048', '-validity', '3650', '-dname', 'CN=GlimStats'], env=sign_env, check=True)
ks.chmod(0o600)
subprocess.run([str(jdk/'java'), '-jar', str(bt/'lib/apksigner.jar'), 'sign', '--ks', str(ks), '--ks-pass', 'env:PERF_SIGNING_PASSWORD', '--out', str(root/'glimstats.apk'), str(build/'aligned.apk')], env=sign_env, check=True)
run(jdk/'java', '-jar', bt/'lib/apksigner.jar', 'verify', '--verbose', '--min-sdk-version', min_api, root/'glimstats.apk')
