"""docs/install/kit/set (every settings pane) and kit/first (the first-use lessons), drawn by the app's own code in both languages at 12:00.
python pictures.py [out]   needs JDK 17 and Git Bash on the PATH and the car's Roboto: PREVIEW_FONTS=<folder> (i30pd_port/app/TABS.md).
Works on a copy of HEAD. With [out] the pictures go there instead of into the page."""
import datetime
import io
import os
import subprocess
import sys
import tarfile
import tempfile
import time
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[3]
KIT = ROOT / "docs/install/kit"
OUT = Path(sys.argv[1]) if len(sys.argv) > 1 else KIT
# into TabsPreview.java after the English font pane: every pane as it opens, further down where it goes on, and the inner tabs
AFTER = 'com.veloster.i18n.UiText.configure("en","ko");save(out,"9_settings_font_en",rec,model,now,false,false);com.veloster.i18n.UiText.configure("ko","ko");\n'
PANES = '''{   FloatPanel.shape=FloatPanel.CARD;FloatPanel.count=4;for(int t=0;t<4;t++)FloatPanel.cells[t]=-1;rec.setFloatEdit(-1,0,-1,0,0);rec.devOpen=false;rec.linkOpen=false;rec.setOrder(null,0);SettingsLayout.spick=-1;rec.setModeOptions(true,true);rec.setPicker(true,true,0);rec.setBeep(true,2,70,new int[]{0,2,-1},1);
    rec.btOutName=null;rec.btOutState="";
    java.util.Map<String,Object> sm=new java.util.HashMap<String,Object>();sm.put("engine_sound_kind",0);SynthSet.vals=SynthSet.read(sm);
    for(String lg:new String[]{"ko","en"}){com.veloster.i18n.UiText.configure(lg,lg);String x=lg.equals("en")?".en":"";
        BufferedImage scrap=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        for(int k=0;k<cats.length;k++){rec.setSettings(k,"auto",-1,targets);rec.setOrder(null,k==SettingsLayout.SCREENS?62*4.5f:0);
            if(k==SettingsLayout.FONT){v.top=0;v.pick=2;v.regular=v.faces[2];v.bold=android.graphics.Typeface.createFromFile(new java.io.File(fd,BundledFonts.FONTS[1].bold));v.names[0]=com.veloster.i18n.UiText.t("순정 글꼴 (Mobis · Roboto)");v.currentName=v.names[0];v.details[0]=com.veloster.i18n.UiText.t("공장 출고 설정");
                for(int i=0;i<BundledFonts.FONTS.length;i++){BundledFonts.Font b=BundledFonts.FONTS[i];v.names[i+1]=com.veloster.i18n.UiText.t(b.name);v.details[i+1]=com.veloster.i18n.UiText.t(b.pack?"글꼴 팩":"앱에 포함")+" · "+com.veloster.i18n.UiText.t(b.kind==BundledFonts.HANDWRITING?"손글씨":b.kind==BundledFonts.MYEONGJO?"명조":"고딕")+" · "+(b.boldUsed()?"R·B":"R")+" · "+com.veloster.i18n.UiText.t("한글 전체")+String.format(java.util.Locale.US," · %.1f MB",b.bytes/1048576.0);v.usable[i+1]=true;}
                rec.setFonts(v);}
            for(int nn=0;nn<200;nn++){rec.draw(new android.graphics.Canvas(scrap.createGraphics()),800,480,false,model,now,0,false,null);if(!rec.previewsPending())break;}
            if(k==SettingsLayout.FLOAT)for(int t=0;t<SettingsLayout.F_TABS.length;t++){SettingsLayout.floatTab=t;save(out,"g_float"+t+x,rec,model,now,false,false);}
            else if(k==SettingsLayout.SOUND){SoundPane.open();save(out,"g_sound0"+x,rec,model,now,false,false);SoundPane.tab=SoundPane.TUNE;save(out,"g_sound1"+x,rec,model,now,false,false);SoundPane.fine=1;save(out,"g_sound2"+x,rec,model,now,false,false);SoundPane.fine=0;SoundPane.tab=SoundPane.PLAY;save(out,"g_sound3"+x,rec,model,now,false,false);SoundPane.open();}
            else{save(out,"g_"+cats[k]+x,rec,model,now,false,false);float end=SettingsLayout.maxPaneScroll(k);
                if(k!=SettingsLayout.SCREENS&&end>0){rec.setOrder(null,end);save(out,"g_"+cats[k]+"_end"+x,rec,model,now,false,false);rec.setOrder(null,0);}
                if(k==SettingsLayout.DIAG){rec.devOpen=true;save(out,"g_diag_dev"+x,rec,model,now,false,false);rec.devOpen=false;}}
            SettingsLayout.floatTab=0;}
    }
    if(true)return;
}
'''


def swap(path, old, new):
    text = path.read_text(encoding="utf-8")
    assert text.count(old) == 1, f"{path.name}: {text.count(old)} x {old[:70]}"
    path.write_text(text.replace(old, new), encoding="utf-8", newline="\n")


def webp(image, name, quality=80):
    f = OUT / name
    f.parent.mkdir(parents=True, exist_ok=True)
    image.save(f, "WEBP", quality=quality, method=6)


if __name__ == "__main__":
    fonts = os.environ.get("PREVIEW_FONTS", "")
    assert Path(fonts, "Roboto-Regular.ttf").exists(), "PREVIEW_FONTS=<folder with the car's Roboto> (i30pd_port/app/TABS.md)"
    version = subprocess.run(["git", "describe", "--tags", "--abbrev=0", "--match", "v*", "HEAD"], cwd=ROOT, capture_output=True, text=True, check=True).stdout.strip()
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as tmp:
        tmp = Path(tmp)
        tar = subprocess.run(["git", "archive", "HEAD", "shared", "apps/dashboard", "fontpack", "i30pd_port/app/preview", "i30pd_port/logs"], cwd=ROOT, capture_output=True, check=True).stdout
        tarfile.open(fileobj=io.BytesIO(tar)).extractall(tmp / "r", filter="data")
        preview, vehicle = tmp / "r/i30pd_port/app/preview", tmp / "r/shared/src/com/veloster/vehicle"
        swap(preview / "TabsPreview.java", AFTER, AFTER + PANES)
        swap(preview / "TabsPreview.java", 'rec.appVersion="test-1209-89586dca";', f'rec.appVersion="{version}";')
        swap(vehicle / "PitRenderer.java", '"서울특별시 강남구 테헤란로 152"', '"가나다라마바사 아자차카타파하"')   # no address in a public picture
        time.sleep(60 - time.time() % 60)   # a whole minute at 12:00 (time zones only move by minutes)
        now = datetime.datetime.now(datetime.timezone.utc)
        m = 12 * 60 - now.hour * 60 - now.minute
        env = os.environ | {"JAVA_TOOL_OPTIONS": f"-Duser.timezone=GMT{'+' if m >= 0 else '-'}{abs(m) // 60:02d}:{abs(m) % 60:02d}"}
        run = lambda script, *a: subprocess.Popen(["bash", (preview / script).as_posix(), (tmp / "r").as_posix(), *map(str, a)], env=env, stdout=subprocess.DEVNULL)
        log = (tmp / "r/i30pd_port/logs/act_one_drive_10min_20260101_120000.log").as_posix()
        jobs = [run("preview.sh", log, (tmp / "set").as_posix()), run("guide_preview.sh", (tmp / "first").as_posix())]
        if any([j.wait() for j in jobs]):
            sys.exit("the preview failed")
        for p in sorted((tmp / "set").glob("g_*.png")):
            webp(Image.open(p).convert("RGB"), f"set/{p.name[2:-4]}.webp")
        for lang, x in (("ko", ""), ("en", ".en")):
            for n in "classic fav_list fav_done classic_fav race float_off float_on tile_done gear_p gear_d gear_mt".split():
                webp(Image.open(tmp / f"first/{n}.{lang}.png").convert("RGB"), f"first/{n}{x}.webp", 82)
            window = Image.open(tmp / f"first/window.{lang}.png").convert("RGBA")
            webp(window, f"first/window{x}.webp", 86)
            for n, at in (("float_map", (544, 62)), ("float_moved", (26, 322))):   # the floating window over the stock home screen (tools/units.mjs)
                home = Image.open(KIT / f"pic/home{x}.webp").convert("RGBA")
                home.alpha_composite(window, at)
                webp(home.convert("RGB"), f"first/{n}{x}.webp", 82)
    print(version, len(list((OUT / "set").iterdir())), "settings,", len(list((OUT / "first").iterdir())), "first-use pictures")
