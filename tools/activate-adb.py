"""Activate the installed read-only collector through an explicitly selected, authorized ADB device."""
import argparse
import shlex
import subprocess
import time

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--serial', required=True, help='ADB device serial/address')
parser.add_argument('--stop', action='store_true', help='Stop only the GlimStats ADB helper')
args = parser.parse_args()
adb = ['adb', '-s', args.serial, 'shell']

def shell(command):
    return subprocess.check_output(adb + [command], text=True).strip()

print(shell('id; getprop ro.product.model; getprop ro.build.version.release'))
if args.stop:
    print(shell('pkill -f ^glimstats-adb$ || true') or 'GlimStats ADB helper stopped.')
else:
    installed = shell('pm path --user 0 com.wbpluto.glimstats').splitlines()
    if not installed or not installed[0].startswith('package:'):
        raise SystemExit('Install GlimStats for the primary Android user first.')
    apk = installed[0].split(':', 1)[1]
    if shell('pidof glimstats-adb || true'):
        print('GlimStats ADB helper is already running.')
    else:
        # Give the child time to detach before modern adbd closes the shell session.
        command = 'CLASSPATH=' + shlex.quote(apk) + ' setsid nohup app_process /system/bin --nice-name=glimstats-adb com.wbpluto.glimstats.AdbCollector >/data/local/tmp/glimstats-adb.log 2>&1 </dev/null & sleep 1'
        shell(command)
        # Startup exceptions go to logcat on some ROMs. Check the actual process as well.
        for _ in range(20):
            log = shell('cat /data/local/tmp/glimstats-adb.log')
            if 'collector ready' in log:
                print(log)
                break
            time.sleep(0.5)
        else:
            raise SystemExit('Collector did not confirm activation. Check adb logcat for AdbCollector and /data/local/tmp/glimstats-adb.log.')
