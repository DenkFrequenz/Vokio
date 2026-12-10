#!/usr/bin/env python3
"""Deterministic crash retention regression; run exclusively inside projekt-emulator."""
import subprocess,os,time,json,argparse,hashlib
from pathlib import Path
p=argparse.ArgumentParser();p.add_argument('--apk',type=Path,required=True);p.add_argument('--fixture',type=Path,required=True);p.add_argument('--output',type=Path,required=True);p.add_argument('--baseline',action='store_true');a=p.parse_args()
assert os.getenv('ANDROID_SERIAL');a.output.mkdir(parents=True,exist_ok=True)
adb=str(Path.home()/'Android/Sdk/platform-tools/adb');own='de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService'
def run(*args):return subprocess.run([adb,*map(str,args)],capture_output=True,text=True,timeout=50).stdout.strip()
def selected():return run('shell','settings','get','secure','default_input_method')
def shot(name):
 with (a.output/(name+'.png')).open('wb') as f:subprocess.run([adb,'exec-out','screencap','-p'],stdout=f,check=True)
def dump(name):
 text=run('shell','dumpsys','input_method');(a.output/(name+'.txt')).write_text(text);return text
original=selected();hard=run('shell','settings','get','secure','show_ime_with_hard_keyboard');enabled=run('shell','settings','get','secure','enabled_input_methods')
result={'apk_sha256':hashlib.sha256(a.apk.read_bytes()).hexdigest(),'baseline':a.baseline,'physical_device_tested':False,'fault':'synthetic main-thread exception with previous crash timestamp seeded <5 seconds'}
proc=None
try:
 assert 'Success' in run('install','-r',a.apk)
 assert 'Success' in run('install','-r',a.fixture)
 others=[i for i in run('shell','ime','list','-s').splitlines() if '/' in i and i!=own];assert others
 other=others[0];result['other_ime']=other
 run('shell','settings','put','secure','show_ime_with_hard_keyboard','1');run('shell','ime','enable',own)
 run('logcat','-c')
 log=(a.output/'fault.txt').open('w')
 proc=subprocess.Popen([adb,'shell','am','instrument','-w','-e','recent','true','de.vokio.fixture/.ImeCrashInstrumentation'],stdout=log,stderr=subprocess.STDOUT)
 time.sleep(2)
 run('shell','ime','set',other);run('shell','ime','set',own)
 run('shell','am','start','-n','de.vokio.fixture/.EditorActivity')
 try:proc.wait(timeout=35)
 except subprocess.TimeoutExpired:proc.kill();proc.wait()
 log.close()
 output=(a.output/'fault.txt').read_text();result['armed']='INSTRUMENTATION_STATUS: fault=armed' in output
 result['selected_after_crash']=selected();dump('after-crash');shot('after-crash')
 result['switch_reproduced']=result['selected_after_crash']!=own
 if not a.baseline:
  run('shell','am','broadcast','-a','de.vokio.fixture.COMMAND','-p','de.vokio.fixture','--es','op','reset')
  end=time.monotonic()+25; visible=False
  while time.monotonic()<end:
   run('shell','uiautomator','dump','/sdcard/vokio-ime-retention.xml')
   xml=run('shell','cat','/sdcard/vokio-ime-retention.xml')
   if 'Diktieren' in xml or 'Mikrofon freigeben' in xml:visible=True;break
   time.sleep(.5)
  (a.output/'reopened.xml').write_text(xml);dump('reopened');shot('reopened')
  result['keyboard_visible_after_crash']=visible
  # Repeated ordinary navigation must not change the selection.
  for i in range(3):
   run('shell','input','keyevent','KEYCODE_HOME');run('shell','am','start','-n','de.vokio.fixture/.EditorActivity');time.sleep(.5)
   assert selected()==own
  result['home_return_cycles']=3
  run('shell','ime','set',other);time.sleep(1);result['intentional_switch_preserved']=selected()==other
 (a.output/'logcat.txt').write_text(run('logcat','-d','-v','threadtime'))
 result['passed']=result['armed'] and (result['switch_reproduced'] if a.baseline else not result['switch_reproduced'] and result['keyboard_visible_after_crash'] and result['intentional_switch_preserved'])
finally:
 if proc and proc.poll() is None:proc.kill();proc.wait()
 run('shell','ime','set',original);run('uninstall','de.vokio.fixture')
 if own not in enabled.split(':'):run('shell','ime','disable',own)
 if hard=='null':run('shell','settings','delete','secure','show_ime_with_hard_keyboard')
 else:run('shell','settings','put','secure','show_ime_with_hard_keyboard',hard)
 (a.output/'result.json').write_text(json.dumps(result,indent=2)+'\n')
print(json.dumps(result,indent=2));raise SystemExit(0 if result.get('passed') else 1)
