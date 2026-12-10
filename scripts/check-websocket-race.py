#!/usr/bin/env python3
"""Build a deterministic real-library WebSocket race probe; no credentials/provider.
Supply jars from the resolved dependency graph, not production source substitutes.
The optional Android dex is run only within projekt-emulator using app_process.
"""
import argparse, hashlib, json, subprocess
from pathlib import Path
p=argparse.ArgumentParser()
p.add_argument('--okhttp',type=Path,required=True)
p.add_argument('--okio',type=Path,required=True)
p.add_argument('--kotlin',type=Path,required=True)
p.add_argument('--output',type=Path,required=True)
p.add_argument('--baseline',action='store_true')
p.add_argument('--android',action='store_true')
a=p.parse_args();a.output.mkdir(parents=True,exist_ok=True)
jars=[x.resolve() for x in [a.okhttp,a.okio,a.kotlin]]
classes=a.output/'classes';classes.mkdir(exist_ok=True)
source=Path(__file__).resolve().parent.parent/'tests/network/WebSocketRaceProbe.java'
subprocess.run(['javac','--release','8','-Xlint:-options','-cp',':'.join(map(str,jars)),'-d',str(classes),str(source)],check=True)
if a.android:
    probe=a.output/'probe.jar'
    subprocess.run(['jar','cf',str(probe),'-C',str(classes),'.'],check=True)
    sdk=Path.home()/'Android/Sdk';dex=a.output/'probe-dex.jar'
    with (a.output/'dex-build.txt').open('w') as log:
        subprocess.run([str(sdk/'build-tools/36.1.0/d8'),'--min-api','26','--lib',str(sdk/'platforms/android-36/android.jar'),'--output',str(dex),str(probe),*map(str,jars)],stdout=log,stderr=subprocess.STDOUT,check=True)
    result={'status':'prepared','dex':str(dex.resolve())}
else:
    r=subprocess.run(['java','-cp',':'.join(map(str,[classes.resolve()]+jars)),'WebSocketRaceProbe',*(['baseline'] if a.baseline else [])],capture_output=True,text=True,timeout=30)
    (a.output/'result.txt').write_text(r.stdout+r.stderr)
    expected='BASELINE_REPRODUCED:' if a.baseline else 'PASS:'
    assert r.returncode==0 and expected in r.stdout,(r.returncode,r.stdout,r.stderr)
    result={'status':'baseline_reproduced' if a.baseline else 'passed','method':'Loopback TCP upgrade with real compressed frame; instrumented Deflater holds writer while actual failWebSocket teardown is invoked. Baseline exception deliberately exposes concurrent access; not a reproduction on the reported Motorola.'}
result['artifacts']=[{'name':x.name,'sha256':hashlib.sha256(x.read_bytes()).hexdigest()} for x in jars]
(a.output/'result.json').write_text(json.dumps(result,indent=2)+'\n');print(json.dumps(result))
