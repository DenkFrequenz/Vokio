#!/usr/bin/env python3
"""Deterministic original, quiet UI sounds. No recordings or third-party audio."""
from pathlib import Path
import math,struct,wave
root=Path(__file__).resolve().parent.parent/'src/res/raw';root.mkdir(exist_ok=True)
# Seconds, frequency movement, amplitude; smooth envelope removes digital clicks.
sounds={'key':(.018,1100,680,.16),'space':(.025,600,380,.16),'delete':(.015,850,520,.12),'enter':(.045,700,1000,.15),'record_start':(.065,660,1040,.13),'record_stop':(.075,1040,660,.13)}
for name,(duration,f0,f1,gain) in sounds.items():
 samples=[];n=int(44100*duration)
 for i in range(n):
  t=i/44100;p=i/max(1,n-1);phase=2*math.pi*(f0*t+(f1-f0)*t*t/(2*duration))
  envelope=math.sin(math.pi*p)**2 * math.exp(-2*p)
  samples.append(int(32767*gain*envelope*(math.sin(phase)+.18*math.sin(phase*2))/1.18))
 with wave.open(str(root/('vokio_'+name+'.wav')),'wb') as w:w.setparams((1,2,44100,n,'NONE','not compressed'));w.writeframes(struct.pack('<'+'h'*n,*samples))
