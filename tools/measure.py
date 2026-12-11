import subprocess,time,json,re,argparse,shutil
from pathlib import Path
parser=argparse.ArgumentParser(description='Read-only overlay process CPU/PSS sampling; target requires root.')
parser.add_argument('--serial',required=True,help='Explicit adb target; verify the physical device first')
parser.add_argument('--adb',default=shutil.which('adb') or 'adb')
parser.add_argument('--seconds',type=float,default=40)
parser.add_argument('--clock-ticks',type=int,default=100,help='Target CLK_TCK; verify for each test device (default: 100)')
parser.add_argument('--output',type=Path,required=True)
args=parser.parse_args()
if args.seconds<=0 or args.clock_ticks<=0:parser.error('seconds and clock-ticks must be positive')
if args.output.exists():parser.error('Output already exists; choose a new evidence filename')
A=[args.adb,'-s',args.serial]

def shell(cmd):return subprocess.check_output(A+['shell',cmd],text=True)
rows=shell('ps -A -o PID,PPID,ARGS')
app=int(shell('pidof com.wbpluto.glimstats').strip())
children=[]
for line in rows.splitlines()[1:]:
    x=line.split(None,2)
    if len(x)==3 and int(x[1])==app and x[2]=='su': children.append(int(x[0]))
# A Magisk-spawned root shell is daemon-parented; identify its pipes against the su client.
clients={}
for pid in children:
    clients[pid]=set(re.findall(r'pipe:\[\d+\]',shell(f'su -c "ls -l /proc/{pid}/fd"')))
for line in rows.splitlines()[1:]:
    x=line.split(None,2)
    if len(x)==3 and x[2]=='sh':
        pid=int(x[0]); pipes=set(re.findall(r'pipe:\[\d+\]',shell(f'su -c "ls -l /proc/{pid}/fd"')))
        if any(pipes & v for v in clients.values()):children.append(pid)
pids=[app]+children

def sample():
    result={}
    for pid in pids:
        st=shell(f'su -c "cat /proc/{pid}/stat"');a=st[st.rfind(')')+2:].split()
        sm=shell(f'su -c "cat /proc/{pid}/smaps"')
        result[pid]={'ticks':sum(int(a[i]) for i in (11,12,13,14)),'pss_kib':sum(map(int,re.findall(r'^Pss:\s+(\d+)',sm,re.M))),'rss_kib':sum(map(int,re.findall(r'^Rss:\s+(\d+)',sm,re.M)))}
    return result
start=sample();t=time.monotonic();time.sleep(args.seconds);end=sample();elapsed=time.monotonic()-t
result={'elapsed_s':elapsed,'clock_ticks_per_second':args.clock_ticks,'start':start,'end':end,'total_pss_kib':sum(v['pss_kib'] for v in end.values()),'cpu_one_core_percent':sum(end[pid]['ticks']-start[pid]['ticks'] for pid in pids)*100/args.clock_ticks/elapsed,'measurement_scope':'app plus su client and root shell identified by shared pipes; excludes system_server/SurfaceFlinger work'}
args.output.parent.mkdir(parents=True,exist_ok=True)
args.output.write_text(json.dumps(result,indent=2));print(json.dumps(result,indent=2))
