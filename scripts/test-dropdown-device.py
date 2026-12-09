#!/usr/bin/env python3
"""Reproduce/test the release JetPref ABI through its actual Compose UI. Use projekt-emulator only."""
from pathlib import Path
import argparse,subprocess,os,json,hashlib,re
p=argparse.ArgumentParser();p.add_argument('--apk',type=Path,required=True);p.add_argument('--fixture',type=Path,required=True);p.add_argument('--output',type=Path,required=True);p.add_argument('--expect-linkage-error',action='store_true');a=p.parse_args()
assert os.environ.get('ANDROID_SERIAL'),'Use projekt-emulator'
a.output.mkdir(parents=True,exist_ok=True);adb=str(Path.home()/'Android/Sdk/platform-tools/adb')
def run(*args):return subprocess.run([adb,*map(str,args)],capture_output=True,text=True,check=True,timeout=180).stdout
font=run('shell','settings','get','system','font_scale').strip()
size=run('shell','wm','size');density=run('shell','wm','density')
result={'apk_sha256':hashlib.sha256(a.apk.read_bytes()).hexdigest(),'physical_device_tested':False,'variants':[]}
try:
 run('install','-r',a.apk);run('install','-r',a.fixture)
 run('shell','wm','size','1080x2400');run('shell','wm','density','480')
 for variant,scale in ([('baseline','0.85')] if a.expect_linkage_error else [('owner-font','0.85'),('large-font','1.5')]):
  run('shell','am','force-stop','de.denkfrequenz.vokio');run('shell','settings','put','system','font_scale',scale);run('logcat','-c')
  output=run('shell','am','instrument','-w','-e','variant',variant,'de.vokio.fixture/.DropdownInstrumentation');(a.output/(variant+'.txt')).write_text(output)
  errors=run('logcat','-d','-s','VokioDropdownTest:E','AndroidRuntime:E');(a.output/(variant+'-errors.txt')).write_text(errors)
  reproduced='NoSuchMethodError' in errors and 'ExposedDropdownMenu' in errors
  passed=reproduced if a.expect_linkage_error else 'status=passed' in output and 'INSTRUMENTATION_CODE: -1' in output and not errors.replace('--------- beginning of main','').replace('--------- beginning of crash','').replace('--------- beginning of system','').strip()
  result['variants'].append({'name':variant,'passed':passed,'reported_linkage_error_reproduced':reproduced})
  if not a.expect_linkage_error:
   try:run('pull','/sdcard/Android/data/de.denkfrequenz.vokio/files/dropdown-tests/'+variant,a.output)
   except subprocess.CalledProcessError:
    if passed:raise
  assert passed,'Dropdown UI test failed: '+variant
 result['passed']=True
finally:
 run('shell','am','force-stop','de.denkfrequenz.vokio');run('uninstall','de.vokio.fixture')
 for kind,value in [('size',size),('density',density)]:
  match=re.search(r'Override (?:size|density): (\S+)',value);run('shell','wm',kind,match.group(1) if match else 'reset')
 if font=='null':run('shell','settings','delete','system','font_scale')
 else:run('shell','settings','put','system','font_scale',font)
 run('shell','rm','-rf','/sdcard/Android/data/de.denkfrequenz.vokio/files/dropdown-tests')
 (a.output/'result.json').write_text(json.dumps(result,indent=2)+'\n')
print(json.dumps(result,indent=2))
