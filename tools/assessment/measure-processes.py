"""Read-only PSS/CPU comparison for an already running GlimStats installation."""
import argparse
import json
import re
import shlex
import subprocess
import time
from pathlib import Path

p = argparse.ArgumentParser()
p.add_argument('--serial', required=True)
p.add_argument('--su', action='store_true', help='ADB is shell; use the existing root grant')
p.add_argument('--output', type=Path, required=True)
a = p.parse_args()
if a.output.exists():
    p.error('Refusing to overwrite evidence')

def shell(command):
    return subprocess.check_output(['adb', '-s', a.serial, 'shell', command], text=True)

def root(command):
    return shell('su -c ' + shlex.quote(command)) if a.su else shell(command)

app = int(shell('pidof com.wbpluto.glimstats').strip())
rows = [line.split(None, 2) for line in shell('ps -A -o PID,PPID,ARGS').splitlines()[1:]]
pids = {app: 'app'}
clients = []
for pid, parent, command in rows:
    if int(parent) == app and command == 'su':
        pids[int(pid)] = 'su-client'
        clients.append(set(re.findall(r'pipe:\[\d+\]', root(f'ls -l /proc/{pid}/fd'))))
    if 'com.wbpluto.glimstats.bridge.Collector ' in command:
        pids[int(pid)] = 'root-java-collector'
for pid, parent, command in rows:
    if command == 'sh':
        pipes = set(re.findall(r'pipe:\[\d+\]', root(f'ls -l /proc/{pid}/fd')))
        if any(pipes & client for client in clients):
            pids[int(pid)] = 'root-shell'

def sample():
    result = {}
    for pid, role in pids.items():
        stat = root(f'cat /proc/{pid}/stat')
        fields = stat[stat.rfind(')') + 2:].split()
        pss = root("grep '^Pss:' /proc/" + str(pid) + '/smaps')
        result[pid] = dict(role=role, starttime=fields[19],
                           ticks=int(fields[11]) + int(fields[12]),
                           pss_kib=sum(map(int, re.findall(r'^Pss:\s+(\d+)', pss, re.M))))
    return result

power_start = shell('dumpsys power')
start = sample()
at = time.monotonic()
time.sleep(45)
end = sample()
elapsed = time.monotonic() - at
power_end = shell('dumpsys power')
for pid in pids:
    assert start[pid]['starttime'] == end[pid]['starttime'], 'Process restarted'
    end[pid]['cpu_one_core_pct'] = (end[pid]['ticks'] - start[pid]['ticks']) / elapsed
data = dict(serial=a.serial, elapsed_s=elapsed, clk_tck=100, start=start, end=end,
            power_start=power_start, power_end=power_end,
            scope='Each live process own utime+stime only; no child double counting. '
                  'PSS from external smaps reads. Excludes shared root manager and system services.')
a.output.parent.mkdir(parents=True, exist_ok=True)
a.output.write_text(json.dumps(data, indent=2))
print(json.dumps(dict(elapsed_s=elapsed, end=end), indent=2))
