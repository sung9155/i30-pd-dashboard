import sys,os,shutil,time
# Fake adb for the PC installers (see run.sh). State next to this file: star.txt (☆ action), inst/<pkg>.apk (installed), tmp/ (pushed).
# FAKE_STUCK=1: the ☆ reset call is accepted but changes nothing. FAKE_ABSENT=n: the first n 'devices' calls see no car.
# FAKE_GONE=1: the cable comes out before the uninstall (uninstall and pm path answer with adb's error).
# FAKE_NAVI=patched: the dashboard's navigation patch is on (com.mnsoft.navi under /data/app, else the stock /system/app one).
# FAKE_CAP=<dir>: the car's /system/app/HKMC_SystemUI.* and /system/framework/*.odex (a capture, for 시동 안내 1초);
# inst/com.android.systemui.apk = the SystemUI update is installed (versionCode 18), else the stock one (17).
# FAKE_BUILD=<build>: another navi build (the installer asks whether to go on).
# FAKE_FAIL=<code>: pm install answers Failure [<code>]; FAKE_FULL=1: the car's disk is full, but for the kept copy: a cat
# into /data/local/tmp stops half way; FAKE_ROOM=1: pm install fails for storage while i30pd-prev.new is there.
# FAKE_PUSH_SECS=<s>: a push takes this long, the file growing in four parts (the progress bar reads it with ls -l).
d=os.path.dirname(os.path.abspath(__file__));st=os.path.join(d,'star.txt');a=sys.argv[1:]
SD=lambda r:os.path.join(d,'sd',*r.replace('\\','/').split('sdcard/',1)[1].split('/'))   # /sdcard/... (Git Bash may put its own folder in front)
inst=os.path.join(d,'inst');tmp=os.path.join(d,'tmp');os.makedirs(inst,exist_ok=True);os.makedirs(tmp,exist_ok=True)
open(os.path.join(d,'calls.log'),'a',encoding='utf-8').write(' '.join(a)+'\n')
if a and a[0]=='-s':a=a[2:]
star=open(st).read().strip() if os.path.exists(st) else ''
PKG=lambda p:'com.android.systemui' if 'SystemUI' in p else 'com.veloster.dashboard' if 'dashboard' in p else 'com.veloster.carplayhub'
SUI=os.path.join(inst,'com.android.systemui.apk')
CAR=os.environ.get('FAKE_PRODUCT','pd_kr');DEV=os.environ.get('FAKE_DEVICE') or ('daudioplus_kr' if CAR=='pd_kr' else 'daudioplus_'+CAR)   # FAKE_PRODUCT: another car (CarModel)
if not a:sys.exit(0)
if os.environ.get('FAKE_GONE')=='1' and (a[0]=='uninstall' or a[:3]==['shell','pm','path']):print("error: device 'FAKE123' not found");sys.exit(1)
if a[0]=='version':print('Android Debug Bridge version 1.0.41')
elif a[0]=='devices' and open(os.path.join(d,'calls.log'),encoding='utf-8').read().count('devices')<=int(os.environ.get('FAKE_ABSENT','0')):print('List of devices attached\n')
elif a[0]=='devices':print('List of devices attached\nFAKE123\tdevice usb:1-1 product:%s model:x device:%s transport_id:1\n'%(CAR,DEV))
elif a[0]=='uninstall':
    f=os.path.join(inst,a[1]+'.apk')
    if os.path.exists(f):os.remove(f)
    print('Success')
elif a[0]=='push' and 'sdcard/' in a[2].replace('\\','/'):   # the font pack: kept in sd/
    f=SD(a[2]);os.makedirs(os.path.dirname(f),exist_ok=True);shutil.copy(a[1],f);print('1 file pushed')
elif a[0]=='push':
    data=open(a[1],'rb').read();secs=float(os.environ.get('FAKE_PUSH_SECS','0'))
    with open(os.path.join(tmp,os.path.basename(a[2])),'wb') as o:
        for i in range(4):o.write(data[i*len(data)//4:(i+1)*len(data)//4]);o.flush();time.sleep(secs/4)
    print('1 file pushed')
elif a[0]=='pull' and '/system/' in a[1].replace('\\','/'):   # Git Bash turns /system/... into C:/Program Files/Git/system/... for the mac/linux run
    cap=os.environ.get('FAKE_CAP','');r=a[1].replace('\\','/');f=os.path.join(cap,r.split('/')[-1]) if '/system/app/' in r else os.path.join(cap,'framework',r.split('/')[-1])
    if not cap or not os.path.exists(f):print("adb: error: remote object '%s' does not exist"%a[1]);sys.exit(1)
    shutil.copy(f,a[2]);print('1 file pulled')
elif a[0]=='pull':
    f=os.path.join(inst,os.path.basename(a[1]).replace('-1.apk','.apk'))
    if not os.path.exists(f):print("adb: error: remote object '%s' does not exist"%a[1]);sys.exit(1)
    shutil.copy(f,a[2]);print('1 file pulled')
elif a[0]=='shell':
    c=a[1:]
    if len(c)==1 and c[0].startswith('cat '):c=c[0].split()
    if c[:1]==['getprop']:
        k=c[1] if len(c)>1 else ''
        print({'ro.product.name':CAR,'ro.product.device':DEV,'ro.build.version.incremental':os.environ.get('FAKE_BUILD','eng.vmadmin.20260114.084130'),
               'persist.sys.key.custom':star,'sys.usb.state':'adb'}.get(k,''))
    elif c[:3]==['service','call','com.hkmc.micom.mode']:
        if os.environ.get('FAKE_STUCK')!='1':open(st,'w').write(c[-1])
        print("Result: Parcel(00000000 00000001   '........')")
    elif c[:3]==['pm','path','com.android.systemui']:print('package:%s\r'%('/data/app/com.android.systemui-1.apk' if os.path.exists(SUI) else '/system/app/HKMC_SystemUI.apk'))
    elif c[:3]==['pm','path','com.mnsoft.navi']:print('package:%s\r'%('/data/app/com.mnsoft.navi-1.apk' if os.environ.get('FAKE_NAVI')=='patched' else '/system/app/HKMC_Navi_ExSL.apk'))
    elif c[:2]==['pm','path']:
        if os.path.exists(os.path.join(inst,c[2]+'.apk')):print('package:/data/app/%s-1.apk\r'%c[2])
    elif c[:2]==['pm','install'] and (os.environ.get('FAKE_FAIL') or os.environ.get('FAKE_ROOM')=='1' and os.path.exists(os.path.join(tmp,'i30pd-prev.new'))):
        print('\tpkg: %s\r\nFailure [%s]\r'%(c[3],os.environ.get('FAKE_FAIL') or 'INSTALL_FAILED_INSUFFICIENT_STORAGE'))
    elif c[:1]==['cat'] and '>' in c:   # the installed APK kept in /data/local/tmp (이전 버전으로)
        b=open(os.path.join(inst,os.path.basename(c[1]).replace('-1.apk','.apk')),'rb').read()
        open(os.path.join(tmp,os.path.basename(c[3])),'wb').write(b[:len(b)//2] if os.environ.get('FAKE_FULL')=='1' else b)
        if os.environ.get('FAKE_FULL')=='1':print('write: No space left on device\r')
    elif c[:1]==['mv']:os.replace(os.path.join(tmp,os.path.basename(c[1])),os.path.join(tmp,os.path.basename(c[2])))
    elif c[:3]==['pm','install','-r']:shutil.copy(os.path.join(tmp,os.path.basename(c[3])),os.path.join(inst,PKG(c[3])+'.apk'));print('\tpkg: %s\r\nSuccess\r'%c[3])
    elif c[:2]==['rm','-f']:
        f=os.path.join(tmp,os.path.basename(c[2]))
        if os.path.exists(f):os.remove(f)
    elif c[:2]==['ls','-l'] and 'sdcard/' in c[2].replace('\\','/'):
        f=SD(c[2])
        for n in sorted(os.listdir(f)) if os.path.isdir(f) else []:print('-rw-rw-r-- root     sdcard_rw %d 2026-12-09 10:00 %s\r'%(os.path.getsize(os.path.join(f,n)),n))
    elif c[:2]==['ls','-l']:   # toolbox ls on the car: mode owner group size date time name
        f=os.path.join(tmp,os.path.basename(c[2].replace('\\','/')))
        if os.path.exists(f):print('-rw-rw-rw- shell    shell    %d 2026-11-28 16:20 %s\r'%(os.path.getsize(f),os.path.basename(f)))
    elif c[:2]==['am','start']:print('Starting: Intent { cmp=com.veloster.carplayhub/.HubActivity }')
    elif c[:1]==['date']:print('Mon Nov  2 16:20:00 KST 2026\r')
    elif c[:3]==['dumpsys','package','com.android.systemui']:print('Packages:\r\n  Package [com.android.systemui] (40f0):\r\n    versionCode=%d targetSdk=17\r'%(18 if os.path.exists(SUI) else 17))
    elif c[:2]==['dumpsys','package']:
        if os.path.exists(os.path.join(inst,c[2]+'.apk')):
            print('Packages:\r\n  Package [%s] (41a0):\r\n    codePath=/data/app/%s-1.apk\r\n    versionCode=10 targetSdk=17\r\n    versionName=%s\r\n    lastUpdateTime=2026-11-02 16:10:00\r'%(c[2],c[2],os.environ.get('FAKE_VER','1.9')))   # FAKE_VER: the version on the car
    elif c[:1]==['run-as']:   # the apps' ErrorLog: the dashboard has one, 내 앱 none, a previous one is unreadable
        if c[-1].endswith('/errors.log') and c[1]=='com.veloster.dashboard':print('VN-ERROR 1 1794880000000 rear_view\r\nNullPointerException at PitRenderer.draw\r')
        elif c[-1].endswith('/errors.previous.log') and c[1]=='com.veloster.carplayhub':print('run-as: Package \'com.veloster.carplayhub\' is unknown\r')
        else:print('/system/bin/sh: cat: %s: No such file or directory\r'%c[-1])
    elif c[:1]==['logcat'] and '-s' not in c:   # the whole log (the CAN table line is all the installers keep)
        print('12-22 09:00:01.000 I/BTCM( 77): call 010-9999-8888\r\n12-22 09:00:02.000 I/CAN_MANAGER( 512): [CAN]==========> support Can2BPDMessage\r' if '-b' not in c else 'Unable to open log device\r')
    elif c[:1]==['logcat']:
        print(('11-02 16:18:22.123 I/VehicleDash( 812): draw avg 9.1 ms\r\n'
               '11-02 16:18:23.000 I/VNCarPlayHub( 901): bt peer 00:1A:7D:DA:71:13 name Galaxy 010-1234-5678 +82 10-9876-5432 kim@example.com\r\n')*2000,end='')
