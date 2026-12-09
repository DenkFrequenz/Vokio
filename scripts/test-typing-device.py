#!/usr/bin/env python3
"""Run only inside projekt-emulator; no ADB server/device startup here."""
from pathlib import Path
import argparse,subprocess,os,json,hashlib,re
p=argparse.ArgumentParser();p.add_argument('--baseline',action='store_true');p.add_argument('--shortcuts',action='store_true');p.add_argument('--settings',action='store_true');p.add_argument('--home-layout',action='store_true');p.add_argument('--apk',type=Path,required=True);p.add_argument('--fixture',type=Path,required=True);p.add_argument('--output',type=Path,required=True);a=p.parse_args()
assert os.environ.get('ANDROID_SERIAL'),'Must run inside projekt-emulator'
a.output.mkdir(parents=True,exist_ok=True);adb=str(Path.home()/'Android/Sdk/platform-tools/adb')
def run(*args):return subprocess.run([adb,*map(str,args)],capture_output=True,text=True,check=True,timeout=300).stdout
original={k:run('shell','settings','get',table,k).strip() for table,k in [('system','accelerometer_rotation'),('system','user_rotation'),('system','font_scale'),('secure','default_input_method'),('secure','enabled_input_methods'),('secure','show_ime_with_hard_keyboard')]}
size=run('shell','wm','size');density=run('shell','wm','density');own='de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService'
permissions=['android.permission.RECORD_AUDIO','android.permission.POST_NOTIFICATIONS']
package=run('shell','dumpsys','package','de.denkfrequenz.vokio');permission_state={}
for permission in permissions:
 match=re.search(re.escape(permission)+r': granted=(true|false), flags=\[([^\]]*)\]',package)
 permission_state[permission]={'granted':bool(match and match.group(1)=='true'),'flags':[flag.lower().replace('_','-') for flag in ['USER_SET','USER_FIXED'] if match and flag in match.group(2)]}
result={'project_id':'vokio','apk_sha256':hashlib.sha256(a.apk.read_bytes()).hexdigest(),'physical_device_tested':False,'live_provider_tested':False,'tests_use_fake_https':False,'typing_via_touchscreen':True}
result['renderer']=[line.strip() for line in run('shell','dumpsys','SurfaceFlinger').splitlines() if 'GLES:' in line]
try:
 run('install','-r',a.apk);run('install','-r',a.fixture)
 run('shell','pm','grant','de.denkfrequenz.vokio','android.permission.RECORD_AUDIO')
 run('shell','pm','grant','de.denkfrequenz.vokio','android.permission.POST_NOTIFICATIONS')
 run('shell','wm','size','1080x2400');run('shell','wm','density','480');run('shell','settings','put','system','font_scale','1.0' if (a.settings or a.home_layout) else '0.85')
 run('shell','settings','put','secure','show_ime_with_hard_keyboard','1')
 run('shell','ime','enable','de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService')
 run('shell','ime','set','de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService')
 run('logcat','-b','crash','-c')
 outputs=[]
 for phase in (['main','verify','compact'] if a.settings else ['main','verify'] if (a.shortcuts or a.home_layout) else ['typing']):
  if phase=='verify' and 'INSTRUMENTATION_RESULT: status=passed' not in outputs[-1]:break
  if phase=='verify':
   run('shell','wm','size','1600x2560');run('shell','wm','density','240');run('shell','settings','put','system','font_scale','1.3')
  if phase=='compact':
   run('shell','wm','size','1080x1920');run('shell','wm','density','480');run('shell','settings','put','system','font_scale','1.6')
  output=run('shell','am','instrument','-w','-e','phase',phase,'-e','baseline',str(a.baseline).lower(),'de.vokio.fixture/.'+('HomeLayoutInstrumentation' if a.home_layout else 'SettingsInstrumentation' if (a.settings or a.home_layout) else 'ShortcutInstrumentation' if a.shortcuts else 'TypingInstrumentation'))
  outputs.append(output);(a.output/(phase+'-instrumentation.txt')).write_text(output)
  if 'INSTRUMENTATION_RESULT: status=passed' not in output:break
 output='\n'.join(outputs)
 (a.output/'instrumentation.txt').write_text(output)
 result['passed']=all('INSTRUMENTATION_RESULT: status=passed' in item for item in outputs) and (not (a.shortcuts or a.settings or a.home_layout) or len(outputs)==(3 if a.settings else 2)) and 'INSTRUMENTATION_CODE: -1' in output and 'cleanup=failed' not in output
 crash=run('logcat','-b','crash','-d','-v','brief');(a.output/'crash.txt').write_text(crash)
 result['crash_buffer_empty']=not crash.replace('--------- beginning of crash','').strip()
 result['app_crash_free']='de.denkfrequenz.vokio' not in crash and 'de.sascha.voice.' not in crash
 result['passed']=result['passed'] and result['app_crash_free']
 result['configurations']=[('phone 1080x2400 density480 font1.0; landscape navigation' if (a.settings or a.home_layout) else 'phone 1080x2400 density480 font0.85; landscape draft rotation'),'tablet 1600x2560 density240 font1.3; process restart'] if (a.shortcuts or a.settings or a.home_layout) else ['phone 1080x2400 density480 font0.85']
 if a.home_layout:result['configurations']=['phone 1080x2400 density480 font1.0; rotation with trial draft','tablet 1600x2560 density240 font1.3; separate instrumentation invocation']
 if a.settings:result['configurations'].append('compact 1080x1920 density480 font1.6')
 result['synthetic_home_states']=a.home_layout
 result['installed_version']=run('shell','dumpsys','package','de.denkfrequenz.vokio').split('versionName=')[1].split()[0]
 run('pull','/sdcard/Android/data/de.denkfrequenz.vokio/files/typing-tests',a.output)
 # Own synthetic UI only; saved outside source tree.
 with (a.output/'screen.png').open('wb') as f:subprocess.run([adb,'exec-out','screencap','-p'],stdout=f,check=True)
except Exception as error:
 result['passed']=False
 result['infrastructure_error']=type(error).__name__+': '+str(error)
finally:
 cleanup_errors=[]
 checked_run=run
 def run(*args):
  try:return checked_run(*args)
  except Exception as error:
   cleanup_errors.append({'operation':' '.join(map(str,args[:4])),'error':type(error).__name__})
   return ''
 run('shell','am','force-stop','de.denkfrequenz.vokio');run('shell','rm','-rf','/sdcard/Android/data/de.denkfrequenz.vokio/files/typing-tests');run('uninstall','de.vokio.fixture')
 for permission,state in permission_state.items():
  run('shell','pm','grant' if state['granted'] else 'revoke','de.denkfrequenz.vokio',permission)
  run('shell','pm','clear-permission-flags','de.denkfrequenz.vokio',permission,'user-set','user-fixed')
  if state['flags']:run('shell','pm','set-permission-flags','de.denkfrequenz.vokio',permission,*state['flags'])
 for key,value in [('size',size),('density',density)]:
  match=re.search(r'Override (?:size|density): (\S+)',value);run('shell','wm',key,match.group(1) if match else 'reset')
 for table,key in [('system','accelerometer_rotation'),('system','user_rotation'),('system','font_scale'),('secure','show_ime_with_hard_keyboard')]:
  value=original[key]
  if value=='null':run('shell','settings','delete',table,key)
  else:run('shell','settings','put',table,key,value)
 if own in original['enabled_input_methods'].split(':'):run('shell','ime','enable',own)
 else:run('shell','ime','disable',own)
 if original['default_input_method']!='null':run('shell','ime','set',original['default_input_method'])
 result['cleanup_errors']=cleanup_errors
 if cleanup_errors:result['passed']=False
 (a.output/'result.json').write_text(json.dumps(result,indent=2)+'\n')
print(json.dumps(result,indent=2));raise SystemExit(0 if result.get('passed') else 1)
