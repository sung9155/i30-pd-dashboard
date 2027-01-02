# SPDX-License-Identifier: GPL-3.0-only
"""The saved power curve and dyno results are parsed off the main thread at the start, and nothing newer is lost to the late read:
the real PowerStore, PowerCurve and VirtualDyno.Saved over preferences in memory."""
from pathlib import Path
import os
import subprocess
import tempfile
import unittest

from test_quick_entry_runtime import STUBS, java_tools

ROOT = Path(__file__).resolve().parents[1]
PREVIEW = ROOT / 'i30pd_port/app/preview'
PROBE = '''package com.veloster.vehicle;
public class PowerLoadProbe {
 static void check(boolean ok,String m){if(!ok)throw new AssertionError(m);}
 static final class P extends android.content.MemoryPreferencesBase{}
 static VirtualDyno.Result res(long wall){VirtualDyno.Result r=new VirtualDyno.Result();r.ok=true;r.wall=wall;r.gear=3;r.lo=10;r.n=1;r.a=new float[]{1};r.b=new float[]{1};r.ecu=new float[]{1};return r;}
 public static void main(String[] a)throws Exception{
  final android.content.MemoryPreferences p=new android.content.MemoryPreferences();
  PowerCurve old=new PowerCurve();old.learn(3000,250,100,95,85);p.putString(PowerStore.KEY,old.encode());
  PowerCurve c=PowerCurve.shared();
  if(a[0].equals("clear")){   // 지우기 before the read comes round
   PowerStore.clear(p);run(p);check(c.bins()==0&&p.getString(PowerStore.KEY,null)==null,"a cleared curve came back");}
  else{PowerStore.maybeSave(p,1<<20);check(p.getString(PowerStore.KEY,"").equals(old.encode()),"saved before it was read");
   run(p);check(c.bins()==1,"read");PowerStore.maybeSave(p,1<<21);check(p.getString(PowerStore.KEY,"").equals(old.encode()),"nothing new: as it was");
   c.learn(4000,260,140,95,85);PowerStore.maybeSave(p,1<<22);check(new PowerCurve().decode(p.getString(PowerStore.KEY,""))&&!p.getString(PowerStore.KEY,"").equals(old.encode()),"learned after: saved");
   VirtualDyno.Saved kept=new VirtualDyno.Saved(),now=new VirtualDyno.Saved();kept.add(res(5));kept.pinned=5;now.take(kept);check(now.list.size()==1&&now.pinned==5,"taken");
   VirtualDyno.Saved in=new VirtualDyno.Saved();in.add(res(7));in.add(res(8));in.take(kept);check(in.list.size()==2&&in.pinned==0,"an import meanwhile stays");}
  System.out.println("PASS "+a[0]);
 }
 static void run(final android.content.SharedPreferences p)throws Exception{Thread t=new Thread(){public void run(){PowerStore.load(p);}};t.start();t.join();}
}'''.replace(' static final class P extends android.content.MemoryPreferencesBase{}\n', '')


class PowerLoadTest(unittest.TestCase):
    def test_off_the_main_thread(self):
        dash = (ROOT / 'shared/src/com/veloster/vehicle/VehicleDash.java').read_text(encoding='utf-8')
        attach = dash[dash.index('public static void maintAttach('):dash.index('private static void powerLoad(')]
        for heavy in ('PowerStore.load', 'decode(p.', 'powerOut(', '.encode()'):
            self.assertNotIn(heavy, attach)
        load = dash[dash.index('private static void powerLoad('):][:1800]
        self.assertLess(load.index('BEHIND.execute'), load.index('PowerStore.load(p)'))
        self.assertLess(load.index('getMainLooper'), load.index('powerReady=true'))
        self.assertIn('!powerReady', dash[dash.index('private static void powerTick('):][:300])

    def test_late_read_loses_nothing(self):
        java, javac = java_tools()
        with tempfile.TemporaryDirectory(prefix='vn-power-') as tmp:
            root = Path(tmp)
            sources = []
            for name, body in {**{k: v for k, v in STUBS.items() if 'Preferences' in k}, 'com/veloster/vehicle/PowerLoadProbe.java': PROBE}.items():
                p = root / name
                p.parent.mkdir(parents=True, exist_ok=True)
                p.write_text(body, encoding='utf-8')
                sources.append(p)
            sources += [ROOT / 'shared/src/com/veloster/vehicle/PowerStore.java', *(PREVIEW / 'android/graphics').glob('*.java'), *(PREVIEW / 'stubs').glob('*.java')]
            built = subprocess.run([javac, '-encoding', 'UTF-8', '-proc:none', '-nowarn', '-sourcepath', os.pathsep.join([str(root), str(ROOT / 'shared/src')]), '-d', str(root),
                                    *map(str, sources)], capture_output=True, text=True, errors='replace')
            self.assertEqual(built.returncode, 0, built.stderr)
            for case in ('keep', 'clear'):
                ran = subprocess.run([java, '-cp', str(root), 'com.veloster.vehicle.PowerLoadProbe', case], capture_output=True, text=True, errors='replace', timeout=60)
                self.assertEqual(ran.returncode, 0, ran.stdout + ran.stderr)


if __name__ == '__main__':
    unittest.main()
