"""Build the optional collector using the project's existing Java/D8 tools."""
from pathlib import Path
import os
import shutil
import subprocess

root = Path(__file__).resolve().parent
project = root.parent
build = root / 'build'
build.mkdir(exist_ok=True)
jdk = Path(os.environ['JAVA_HOME'])/'bin' if os.environ.get('JAVA_HOME') else Path(shutil.which('javac') or '/opt/homebrew/opt/openjdk@17/bin/javac').parent
if not os.environ.get('JAVA_HOME') and Path('/opt/homebrew/opt/openjdk@17/bin/javac').exists():
    jdk = Path('/opt/homebrew/opt/openjdk@17/bin')
jar = Path(os.environ.get('ANDROID_JAR', project/'tools/android-compat/android-9/android.jar'))
bt = Path(os.environ.get('ANDROID_BUILD_TOOLS', project/'tools/android-compat/android-11'))
classes = build / 'classes'
classes.mkdir(exist_ok=True)
subprocess.run([str(jdk/'javac'), '--release', '8', '-cp', str(jar), '-d', str(classes),
                *map(str, root.glob('src/**/*.java')),
                str(project/'app/src/com/wbpluto/glimstats/GpuReader.java')], check=True)
subprocess.run([str(jdk/'java'), '-cp', str(bt/'lib/d8.jar'),
                'com.android.tools.r8.D8', '--min-api', '26', '--lib', str(jar), '--output', str(build),
                *map(str, classes.glob('**/*.class'))], check=True)
shutil.copyfile(build/'classes.dex', root/'collector.dex')
