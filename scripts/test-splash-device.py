#!/usr/bin/env python3
"""Exercise splash lifecycle on the exact APK, only inside projekt-emulator."""
from pathlib import Path
import argparse,subprocess,os,json,hashlib
p=argparse.ArgumentParser();p.add_argument('--apk',type=Path,required=True);p.add_argument('--fixture',type=Path,required=True);p.add_argument('--output',type=Path,required=True);a=p.parse_args()
assert os.environ.get('ANDROID_SERIAL'),'Must run inside projekt-emulator'
a.output.mkdir(parents=True,exist_ok=True);adb=str(Path.home()/'Android/Sdk/platform-tools/adb')
def run(*args):return subprocess.run([adb,*map(str,args)],capture_output=True,text=True,check=True,timeout=90).stdout
result={'project_id':'vokio','apk_sha256':hashlib.sha256(a.apk.read_bytes()).hexdigest(),'physical_device_tested':False,'speaker_output_listened':False}
scale=run('shell','settings','get','global','animator_duration_scale').strip()
try:
 run('install','-r',a.apk);run('install','-r',a.fixture)
 run('shell','settings','put','global','animator_duration_scale','1')
 run('logcat','-b','crash','-c')
 output=run('shell','am','instrument','-w','de.vokio.fixture/.SplashInstrumentation');(a.output/'instrumentation.txt').write_text(output)
 result['passed']='INSTRUMENTATION_RESULT: status=passed' in output and 'INSTRUMENTATION_CODE: -1' in output and 'cleanup=failed' not in output
 result['crash_buffer_empty']=not run('logcat','-b','crash','-d','-v','brief').replace('--------- beginning of crash','').strip()
 result['passed']=result['passed'] and result['crash_buffer_empty']
 result['installed_version']=run('shell','dumpsys','package','de.denkfrequenz.vokio').split('versionName=')[1].split()[0]
finally:
 run('shell','am','force-stop','de.denkfrequenz.vokio');run('uninstall','de.vokio.fixture')
 if scale=='null':run('shell','settings','delete','global','animator_duration_scale')
 else:run('shell','settings','put','global','animator_duration_scale',scale)
 (a.output/'result.json').write_text(json.dumps(result,indent=2)+'\n')
print(json.dumps(result,indent=2));raise SystemExit(0 if result.get('passed') else 1)
