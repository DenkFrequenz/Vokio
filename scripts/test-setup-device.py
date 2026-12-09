#!/usr/bin/env python3
"""Full setup on release APK with synthetic keys, only through projekt-emulator."""
from pathlib import Path
import argparse,subprocess,os,json,hashlib,re
p=argparse.ArgumentParser();p.add_argument('--apk',type=Path,required=True);p.add_argument('--fixture',type=Path,required=True);p.add_argument('--output',type=Path,required=True);a=p.parse_args()
assert os.environ.get('ANDROID_SERIAL'),'Must run inside projekt-emulator'
a.output.mkdir(parents=True,exist_ok=True);adb=str(Path.home()/'Android/Sdk/platform-tools/adb')
def run(*args):return subprocess.run([adb,*map(str,args)],capture_output=True,text=True,check=True,timeout=150).stdout
original={k:run('shell','settings','get',table,k).strip() for table,k in [('system','font_scale'),('secure','default_input_method'),('secure','enabled_input_methods')]}
size=run('shell','wm','size');density=run('shell','wm','density');own='de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService'
permissions=['android.permission.RECORD_AUDIO','android.permission.POST_NOTIFICATIONS']
package=run('shell','dumpsys','package','de.denkfrequenz.vokio')
permission_state={}
for permission in permissions:
 match=re.search(re.escape(permission)+r': granted=(true|false), flags=\[([^\]]*)\]',package)
 permission_state[permission]={'granted':bool(match and match.group(1)=='true'),'flags':[flag.lower().replace('_','-') for flag in ['USER_SET','USER_FIXED'] if match and flag in match.group(2)]}
result={'apk_sha256' :hashlib.sha256(a.apk.read_bytes()).hexdigest(),'physical_device_tested':False,'live_provider_tested':False,'variants':[]}
try:
 run('install','-r',a.apk);run('install','-r',a.fixture);run('logcat','-b','crash','-c')
 for name,w,h,d,font in [('phone',1080,2400,480,'1.0'),('compact-large',960,1920,480,'1.5'),('tablet',1600,2560,320,'1.0')]:
  run('shell','am','force-stop','de.denkfrequenz.vokio');run('shell','ime','disable',own)
  for permission in permissions:
   run('shell','pm','revoke','de.denkfrequenz.vokio',permission)
   run('shell','pm','clear-permission-flags','de.denkfrequenz.vokio',permission,'user-set','user-fixed')
  run('shell','wm','size',f'{w}x{h}');run('shell','wm','density',d);run('shell','settings','put','system','font_scale',font)
  output=run('shell','am','instrument','-w','-e','variant',name,'de.vokio.fixture/.SetupInstrumentation');(a.output/(name+'.txt')).write_text(output)
  passed='INSTRUMENTATION_RESULT: status=passed' in output and 'INSTRUMENTATION_CODE: -1' in output and 'cleanup=failed' not in output
  result['variants'].append({'name':name,'passed':passed})
  try:run('pull','/sdcard/Android/data/de.denkfrequenz.vokio/files/setup-tests/'+name,a.output)
  except subprocess.CalledProcessError:
   if passed:raise
  (a.output/(name+'-crash.txt')).write_text(run('logcat','-b','crash','-d','-v','brief'))
  assert passed,'Setup instrumentation failed: '+name
 result['crash_buffer_empty']=not run('logcat','-b','crash','-d','-v','brief').replace('--------- beginning of crash','').strip();assert result['crash_buffer_empty'];result['passed']=True
finally:
 run('shell','am','force-stop','de.denkfrequenz.vokio');run('uninstall','de.vokio.fixture')
 for permission,state in permission_state.items():
  run('shell','pm','grant' if state['granted'] else 'revoke','de.denkfrequenz.vokio',permission)
  run('shell','pm','clear-permission-flags','de.denkfrequenz.vokio',permission,'user-set','user-fixed')
  if state['flags']:run('shell','pm','set-permission-flags','de.denkfrequenz.vokio',permission,*state['flags'])
 for key,value in [('size',size),('density',density)]:
  match=re.search(r'Override (?:size|density): (\S+)',value);run('shell','wm',key,match.group(1) if match else 'reset')
 font=original['font_scale']
 if font=='null':run('shell','settings','delete','system','font_scale')
 else:run('shell','settings','put','system','font_scale',font)
 if own in original['enabled_input_methods'].split(':'):run('shell','ime','enable',own)
 else:run('shell','ime','disable',own)
 if original['default_input_method']!='null':run('shell','ime','set',original['default_input_method'])
 run('shell','rm','-rf','/sdcard/Android/data/de.denkfrequenz.vokio/files/setup-tests')
 (a.output/'result.json').write_text(json.dumps(result,indent=2)+'\n')
print(json.dumps(result,indent=2));raise SystemExit(0 if result.get('passed') else 1)
