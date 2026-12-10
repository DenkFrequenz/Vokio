#!/usr/bin/env python3
"""Run only inside projekt-emulator; no ADB server/device startup here."""
from pathlib import Path
import argparse,subprocess,os,json,hashlib,re
p=argparse.ArgumentParser();p.add_argument('--fixed',action='store_true');p.add_argument('--apk',type=Path,required=True);p.add_argument('--fixture',type=Path,required=True);p.add_argument('--output',type=Path,required=True);a=p.parse_args()
assert os.environ.get('ANDROID_SERIAL'),'Must run inside projekt-emulator'
a.output.mkdir(parents=True,exist_ok=True);adb=str(Path.home()/'Android/Sdk/platform-tools/adb')
def run(*args):return subprocess.run([adb,*map(str,args)],capture_output=True,text=True,check=True,timeout=180).stdout
original={k:run('shell','settings','get',table,k).strip() for table,k in [('system','font_scale'),('secure','default_input_method'),('secure','enabled_input_methods'),('secure','show_ime_with_hard_keyboard')]}
size=run('shell','wm','size');density=run('shell','wm','density');own='de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService'
permissions=['android.permission.RECORD_AUDIO','android.permission.POST_NOTIFICATIONS']
package=run('shell','dumpsys','package','de.denkfrequenz.vokio');permission_state={}
for permission in permissions:
 match=re.search(re.escape(permission)+r': granted=(true|false), flags=\[([^\]]*)\]',package)
 permission_state[permission]={'granted':bool(match and match.group(1)=='true'),'flags':[flag.lower().replace('_','-') for flag in ['USER_SET','USER_FIXED'] if match and flag in match.group(2)]}
result={'project_id':'vokio','apk_sha256':hashlib.sha256(a.apk.read_bytes()).hexdigest(),'physical_device_tested':False,'live_provider_tested':False,'tests_use_fake_https':False,'real_android_permission_dialogs':True}
try:
 run('install','-r',a.apk);run('install','-r',a.fixture)
 run('shell','pm','revoke','de.denkfrequenz.vokio','android.permission.RECORD_AUDIO')
 run('shell','pm','clear-permission-flags','de.denkfrequenz.vokio','android.permission.RECORD_AUDIO','user-set','user-fixed')
 if a.fixed:run('shell','pm','set-permission-flags','de.denkfrequenz.vokio','android.permission.RECORD_AUDIO','user-set','user-fixed')
 run('shell','pm','grant','de.denkfrequenz.vokio','android.permission.POST_NOTIFICATIONS')
 run('shell','wm','size','1080x2400');run('shell','wm','density','480');run('shell','settings','put','system','font_scale','0.85')
 run('shell','settings','put','secure','show_ime_with_hard_keyboard','1')
 run('shell','ime','enable','de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService')
 run('shell','ime','set','de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService')
 run('logcat','-b','crash','-c')
 output=run('shell','am','instrument','-w','-e','fixed',str(a.fixed).lower(),'de.vokio.fixture/.KeyboardReadinessInstrumentation');(a.output/'instrumentation.txt').write_text(output)
 result['passed']='INSTRUMENTATION_RESULT: status=passed' in output and 'INSTRUMENTATION_CODE: -1' in output and 'cleanup=failed' not in output
 result['crash_buffer_empty']=not run('logcat','-b','crash','-d','-v','brief').replace('--------- beginning of crash','').strip()
 result['passed']=result['passed'] and result['crash_buffer_empty']
 result['installed_version']=run('shell','dumpsys','package','de.denkfrequenz.vokio').split('versionName=')[1].split()[0]
 run('pull','/sdcard/Android/data/de.denkfrequenz.vokio/files/readiness-tests',a.output)
 # Own synthetic UI only; saved outside source tree.
 with (a.output/'screen.png').open('wb') as f:subprocess.run([adb,'exec-out','screencap','-p'],stdout=f,check=True)
finally:
 run('shell','am','force-stop','de.denkfrequenz.vokio');run('shell','rm','-rf','/sdcard/Android/data/de.denkfrequenz.vokio/files/readiness-tests');run('uninstall','de.vokio.fixture')
 for permission,state in permission_state.items():
  run('shell','pm','grant' if state['granted'] else 'revoke','de.denkfrequenz.vokio',permission)
  run('shell','pm','clear-permission-flags','de.denkfrequenz.vokio',permission,'user-set','user-fixed')
  if state['flags']:run('shell','pm','set-permission-flags','de.denkfrequenz.vokio',permission,*state['flags'])
 for key,value in [('size',size),('density',density)]:
  match=re.search(r'Override (?:size|density): (\S+)',value);run('shell','wm',key,match.group(1) if match else 'reset')
 for table,key in [('system','font_scale'),('secure','show_ime_with_hard_keyboard')]:
  value=original[key]
  if value=='null':run('shell','settings','delete',table,key)
  else:run('shell','settings','put',table,key,value)
 if own in original['enabled_input_methods'].split(':'):run('shell','ime','enable',own)
 else:run('shell','ime','disable',own)
 if original['default_input_method']!='null':run('shell','ime','set',original['default_input_method'])
 (a.output/'result.json').write_text(json.dumps(result,indent=2)+'\n')
print(json.dumps(result,indent=2));raise SystemExit(0 if result.get('passed') else 1)
