"""집 헤드유닛 대역: makes the stock head unit's own files usable on the K88, from the owner's own firmware copy. Nothing it reads
or writes belongs in this repo: it all stays under STOCK.

  python scripts/k88/stock.py lib                 STOCK/built/automotive.jar (+ our Shim) and head.jar
  python scripts/k88/stock.py app Launcher2 ...   STOCK/built/<name>.apk
  python scripts/k88/stock.py refs Launcher2 ...  STOCK/built/refs.txt, for `k88head.py refs` to ask the K88 about
  python scripts/k88/stock.py front               STOCK/built/front_{navi,carplay}.apk: our empty screens under their names

STOCK/v141/{framework,app}: /system/framework and the /app folders of the PD's own build (V141), .odex files beside their APKs.
A stock app is signed with the AOSP platform test key, on the car as on the K88, so the same key signs its deodexed copy."""
from pathlib import Path
import re
import shutil
import struct
import subprocess
import sys
import zipfile

STOCK = Path("E:/i30-reference/k88_stock")
TMP = Path("E:/i30-reference/tmp/k88_stock")
TOOLS = STOCK / "tools"   # baksmali, smali 2.5.2, r8, the AOSP test key
SDK = Path("D:/Android/sdk")
FW = STOCK / "v141/framework"
JAVA = next(Path("C:/Program Files/Eclipse Adoptium").glob("jdk-17*")) / "bin"
BCP = "core core-junit bouncycastle ext framework telephony-common mms-common android.policy services apache-xml automotive".split()
ALONE = "android/hardware/RearCamera android/util/AriaEncryption android/util/Mlog android/widget/Dropdown android/widget/TextView$MarqueeListener com/android/internal/telephony/IMapRegistry".split()   # single classes of it that 8.1 has not
LIBS = "com.broadcom.bt com.telechips.android.tcciap com.tcc.iap2 com.infobank".split()   # each a <library> of its own on the car
EXTRA = ["com/hkmc", "com/mobis", "android/dipo", "android/carlife", "android/voicememo", "android/voicerecognition"]   # added to the stock framework.jar
CALL = "invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n"


def java(*a):
    subprocess.run([str(JAVA / "java"), "-Xmx1200m", *map(str, a)], check=True)


def deodex(odex, out):
    if not out.exists():
        java("-jar", TOOLS / "baksmali.jar", "x", "-j", 3, "-a", 17, "-d", FW, "-b", ":".join(b + ".jar" for b in [*BCP, *LIBS]), odex, "-o", out)
    return out


def no_hardware(smali, out, tag):
    """A copy whose native methods answer 0 / null and whose System.loadLibrary calls are gone: the car's chips are not here."""
    shutil.rmtree(out, ignore_errors=True)
    shutil.copytree(smali, out)
    for f in out.rglob("*.smali"):
        t = f.read_text(encoding="utf-8")
        if " native " not in t and "->loadLibrary(" not in t:
            continue
        def body(m):
            args, ret = m.group(3), m.group(4)
            regs = sum(2 if a in "JD" else 1 for a in re.findall(r"\[*(?:L[^;]+;|[A-Z])", args)) + (" static " not in m.group(1))
            code = zero(ret)
            return f"{m.group(1)}{m.group(2)}({args}){ret}\n    .registers {regs + 2}\n    {code}\n.end method"
        t = re.sub(r"(\.method [^\n(]*?)native ([^\n(]*)\((.*?)\)(\S+)\n.*?\.end method", body, t, flags=re.S)
        t = re.sub(r"\n    invoke-static \{[vp]\d+\}, Ljava/lang/System;->loadLibrary\(Ljava/lang/String;\)V", "", t)
        f.write_text(t, encoding="utf-8", newline="\n")
    bridge(out, tag)
    return out


PLATFORM = re.compile(r"(L(?:android|java|javax|dalvik|libcore|org|com/android/internal)/[^;]*;->[\w$<>-]+(?:\([^)]*\)\S+|:\S+))")
# What an answer of 0 / null would break: a method of ours (Shim) instead.
OWN = {**{f"Landroid/os/Environment;->{n}()Ljava/io/File;": "Lk88/Shim;->sdcard()Ljava/io/File;" for n in
          ("getExternalSDStorageDirectory", "getExternalUDiskStorageDirectory", "getMyMusicStorageDirectory")},
       **{f"Landroid/os/Environment;->{n}()Ljava/lang/String;": "Lk88/Shim;->removed()Ljava/lang/String;" for n in ("getExternalExtSDStorageState", "getExternalUDiskStorageState")}}
# And what the K88 has but answers as itself: the car's product and properties, to the stock code alone.
CAR = {f"Landroid/os/SystemProperties;->{n}": f"Lk88/Shim;->{n}" for n in ("get(Ljava/lang/String;)Ljava/lang/String;", "get(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;",
       "getInt(Ljava/lang/String;I)I", "getLong(Ljava/lang/String;J)J", "getBoolean(Ljava/lang/String;Z)Z")}


def refs(*names):
    """STOCK/built/refs.txt: every framework member the library and these apps name and do not carry themselves. `k88head.py refs`
    asks the K88 which it lacks (STOCK/built/missing.txt), and dex() turns those away from it."""
    dirs = [TMP / "lib/x", *(TMP / "sm" / n for n in LIBS), *(deodex(STOCK / f"v141/app/{n}.odex", TMP / "sm" / n) for n in names)]
    own, found = set(), set()
    for d in dirs:
        for f in d.rglob("*.smali"):
            own.add("L" + f.relative_to(d).with_suffix("").as_posix() + ";")
            found.update(PLATFORM.findall(f.read_text(encoding="utf-8")))
    out = sorted(x for x in found if x.split("->")[0] not in own)
    (STOCK / "built/refs.txt").write_text("\n".join(out) + "\n", encoding="utf-8", newline="\n")
    print(len(out), "framework members named")


def zero(ret):
    return "return-void" if ret == "V" else "const-wide/16 v0, 0x0\n    return-wide v0" if ret in "JD" else "const/4 v0, 0x0\n    " + ("return-object v0" if ret[0] in "L[" else "return v0")


NONE = {"[I": "ints()[I", "Landroid/net/Uri;": "uri()Landroid/net/Uri;", "Ljava/lang/String;": "text()Ljava/lang/String;"}


def bridge(smali, tag):
    """The calls to framework methods the car's Android has and this one does not go to a method answering 0 / null (or OWN), in
    a class of their own in the same dex; such fields read as 0."""
    at = STOCK / "built/missing.txt"
    gone = set(at.read_text(encoding="utf-8").split("\n")) if at.exists() else set()
    made = {}
    def call(m):
        kind, wide, regs, ref = m.group(1), m.group(2) or "", m.group(3), m.group(4)
        if ref in CAR:
            return f"invoke-static{wide} {{{regs}}}, {CAR[ref]}"
        if ref not in gone or "-><init>" in ref:
            return m.group(0)
        if ref in OWN:
            return f"invoke-static{wide} {{{regs}}}, {OWN[ref]}"
        cls, rest = ref.split("->")
        name, sig = rest.split("(", 1)
        sig = "(" + ("" if kind == "static" else cls) + sig
        made[f"{name}{sig}"] = sig
        return f"invoke-static{wide} {{{regs}}}, Lk88/{tag};->{name}{sig}"
    def field(m):
        op, regs, ref = m.groups()
        if ref not in gone:
            return m.group(0)
        if "put" not in op and ref.rsplit(":", 1)[1] in NONE:   # a null would be read into
            return f"invoke-static {{}}, Lk88/Shim;->{NONE[ref.rsplit(':', 1)[1]]}\n    move-result-object {regs.split(',')[0]}"
        return "nop" if "put" in op else f"const{'-wide' if 'wide' in op else ''}/16 {regs.split(',')[0]}, 0x0"
    for f in smali.rglob("*.smali"):
        t = f.read_text(encoding="utf-8")
        n = re.sub(r"invoke-(virtual|direct|static|interface|super)(/range)? \{([^}]*)\}, (\S+)", call, t)
        n = re.sub(r"\b([is](?:get|put)(?:-\w+)?) ([vp]\d+(?:, [vp]\d+)?), (\S+)", field, n)
        n = re.sub(r"sget-object ([vp]\d+), Landroid/os/Build;->(PRODUCT|DEVICE):Ljava/lang/String;", lambda m: f"invoke-static {{}}, Lk88/Shim;->{m[2].lower()}()Ljava/lang/String;\n    move-result-object {m[1]}", n)
        n = re.sub(r"(?<!Landroid/app/Service;->)\bsetForeground\(Z\)V", "setForegroundOfCar(Z)V", n)   # final in 8.1's Service
        if n != t:
            f.write_text(n, encoding="utf-8", newline="\n")
    if made:
        out = [f".class public final Lk88/{tag};\n.super Ljava/lang/Object;\n"]
        for name, sig in sorted(made.items()):
            args, ret = sig[1:].split(")")
            regs = sum(2 if a in "JD" else 1 for a in re.findall(r"\[*(?:L[^;]+;|[A-Z])", args))
            out.append(f".method public static {name}\n    .registers {regs + 2}\n    {zero(ret)}\n.end method\n")
        (smali / "k88").mkdir(exist_ok=True)
        (smali / f"k88/{tag}.smali").write_text("\n".join(out), encoding="utf-8", newline="\n")
        print(tag, len(made), "framework methods stood in for")


def dex(smali, out):
    java("-jar", TOOLS / "smali.jar", "a", "-a", 17, "-j", 3, smali, "-o", out)


def ours():
    """Head and Shim, as one dex."""
    here, out = Path(__file__).parent, TMP / "head"
    shutil.rmtree(out, ignore_errors=True)
    (out / "c").mkdir(parents=True)
    android = SDK / "platforms/android-34/android.jar"
    subprocess.run([str(JAVA / "javac"), "-encoding", "UTF-8", "-source", "8", "-target", "8", "-nowarn", "-Xlint:none", "-bootclasspath", str(android), "-d", str(out / "c"),
                    *map(str, here.glob("*.java"))], check=True)
    java("-cp", TOOLS / "r8.jar", "com.android.tools.r8.D8", "--min-api", 26, "--lib", android, "--output", out, *(out / "c").rglob("*.class"))
    return out / "classes.dex"


def jar(path, dexes):
    path.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as z:
        for i, d in enumerate(dexes):
            z.write(d, f"classes{i + 1 if i else ''}.dex")
    print(path)


def features():
    """STOCK/built/features.xml: what this build says the head unit has, less what the car's own list (onebin featurexml.cfg) takes off."""
    off = {l.strip().rsplit("/", 1)[-1] for l in (STOCK / "v141/onebin_pd/featurexml.cfg").read_text(encoding="utf-8").splitlines() if l.startswith("-")}
    names = [n for f in sorted((STOCK / "v141/permissions").glob("*.xml")) if f.name not in off
             for n in re.findall(r'<feature\s+name="([^"]+)"', re.sub(r"<!--.*?-->", "", f.read_text(encoding="utf-8", errors="replace"), flags=re.S))]
    out = STOCK / "built/features.xml"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text("<permissions>\n" + "".join(f'<feature name="{n}" />\n' for n in names) + "</permissions>\n", encoding="utf-8", newline="\n")
    print(out, len(names))
    (STOCK / "built/props").write_text((STOCK / "v141/onebin_pd/mobis.prop").read_text(encoding="utf-8"), encoding="utf-8", newline="\n")


def lib():
    x = TMP / "lib/x"
    if not x.exists():
        shutil.copytree(deodex(FW / "automotive.odex", TMP / "sm/automotive"), x)
        framework = deodex(FW / "framework.odex", TMP / "sm/framework")
        for d in EXTRA:
            shutil.copytree(framework / d, x / d, dirs_exist_ok=True)
        for c in ALONE:
            for f in [*framework.glob(c + ".smali"), *framework.glob(c + "$*.smali")]:
                (x / f.relative_to(framework)).parent.mkdir(parents=True, exist_ok=True)
                shutil.copy(f, x / f.relative_to(framework))
        shutil.copytree(deodex(FW / "com.hkmc.ext.hcan.odex", TMP / "sm/com.hkmc.ext.hcan"), x, dirs_exist_ok=True)
        mode = x / "com/hkmc/mode/ModeManager.smali"   # the one line of ours in it: Shim.install() as a ModeManager is made
        s = mode.read_text(encoding="utf-8")
        j = s.index(CALL, s.index(".method public constructor <init>(Landroid/content/Context;)V")) + len(CALL)
        mode.write_text(s[:j] + "\n    invoke-static {}, Lk88/Shim;->install()V\n" + s[j:], encoding="utf-8", newline="\n")
        service = x / "com/hkmc/app/HKMCService.smali"   # keeping itself in memory: 8.1 has another way, and the bench no need
        s = service.read_text(encoding="utf-8")
        s, n = re.subn(r"(\.method private setForegroundInternal\(Z\)V\n)(.*?\.end method)", r"\1    .registers 2\n    return-void\n.end method", s, flags=re.S)
        assert n == 1
        service.write_text(s, encoding="utf-8", newline="\n")
        feature = x / "com/hkmc/Feature.smali"   # its list, from where k88head puts features.xml instead of /system/etc/permissions
        s = feature.read_text(encoding="utf-8")
        assert '"etc/permissions"' in s
        feature.write_text(s.replace('"etc/permissions"', '"../data/local/tmp/k88head/features"'), encoding="utf-8", newline="\n")
    features()
    dexes = [TMP / "lib/0.dex"]
    if not dexes[0].exists():
        dex(no_hardware(x, TMP / "lib/x0", "Mlib"), dexes[0])
    for n in LIBS:
        dexes.append(TMP / f"lib/{n}.dex")
        if not dexes[-1].exists():
            dex(no_hardware(deodex(FW / (n + ".odex"), TMP / "sm" / n), TMP / "lib/s" / n, "M" + n.replace(".", "_")), dexes[-1])
    own = ours()
    jar(STOCK / "built/automotive.jar", [*dexes, own])
    jar(STOCK / "built/head.jar", [own])


def manifest(b):
    """A binary AndroidManifest.xml with "automotive" its one <uses-library> (all the stock libraries are in that jar here);
    and whether it has one at all."""
    pool, count = struct.unpack_from("<I", b, 12)[0], struct.unpack_from("<I", b, 16)[0]
    flags, start = struct.unpack_from("<I", b, 24)[0], 8 + struct.unpack_from("<I", b, 28)[0]
    assert not flags & 0x100, "UTF-8 pool"
    at = [start + o for o in struct.unpack_from(f"<{count}I", b, 36)]
    text = lambda i: b[at[i] + 2:at[i] + 2 + 2 * struct.unpack_from("<H", b, at[i])[0]].decode("utf-16le")
    out, p, found, depth_drop = bytearray(b[:8 + pool]), 8 + pool, [], False
    chunks = []
    while p < len(b):
        kind, _, size = struct.unpack_from("<HHI", b, p)
        name = text(struct.unpack_from("<I", b, p + 20)[0]) if kind in (0x102, 0x103) else ""
        lib_name = None
        if kind == 0x102 and name == "uses-library":
            for i in range(struct.unpack_from("<H", b, p + 28)[0]):
                a = p + 36 + 20 * i
                if text(struct.unpack_from("<I", b, a + 4)[0]) == "name":
                    lib_name = struct.unpack_from("<I", b, a + 8)[0]
            found.append(lib_name)
        chunks.append((kind, name, lib_name, b[p:p + size]))
        p += size
    keep = next((i for i in found if text(i) == "automotive"), found[0] if found else None)
    for kind, name, lib_name, data in chunks:
        if name == "uses-library":
            if kind == 0x102:
                depth_drop = lib_name != keep
            if depth_drop:
                continue
        out += data
    if keep is not None and text(keep) != "automotive":
        new = struct.pack("<H", 10) + "automotive\0".encode("utf-16le")   # over a longer name in its place
        out[at[keep]:at[keep] + len(new)] = new
    struct.pack_into("<I", out, 4, len(out))
    return bytes(out), keep is not None


def app(name):
    src = STOCK / "v141/app" / (name + ".apk")
    d = TMP / f"app/{name}.dex"
    d.parent.mkdir(parents=True, exist_ok=True)
    if not d.exists():
        dex(no_hardware(deodex(src.with_suffix(".odex"), TMP / "sm" / name), TMP / "app/s" / name, "M" + name), d)
    raw, out = TMP / f"app/{name}.raw.apk", STOCK / f"built/{name}.apk"
    with zipfile.ZipFile(src) as z, zipfile.ZipFile(raw, "w", zipfile.ZIP_DEFLATED) as o:
        xml, has = manifest(z.read("AndroidManifest.xml"))
        for i in z.infolist():
            if not i.filename.startswith("META-INF/") and i.filename != "classes.dex":
                o.writestr(i, xml if i.filename == "AndroidManifest.xml" else z.read(i), i.compress_type)
        o.write(d, "classes.dex")
        if not has:   # no library asked for: the classes the stock framework.jar gave it go in the app
            o.write(TMP / "lib/0.dex", "classes2.dex")
            o.write(TMP / "head/classes.dex", "classes3.dex")
    sign(raw, out)


FRONT = {"navi": ("com.mnsoft.navi", "내비"), "carplay": ("com.daudio.app.dipo", "카플레이")}


def front():
    d, android = TMP / "front", SDK / "platforms/android-34/android.jar"
    shutil.rmtree(d, ignore_errors=True)
    (d / "c").mkdir(parents=True)
    subprocess.run([str(JAVA / "javac"), "-encoding", "UTF-8", "-source", "8", "-target", "8", "-nowarn", "-Xlint:none", "-bootclasspath", str(android), "-d", str(d / "c"),
                    str(Path(__file__).parent / "front/Front.java")], check=True)
    java("-cp", TOOLS / "r8.jar", "com.android.tools.r8.D8", "--min-api", 26, "--lib", android, "--output", d, *(d / "c").rglob("*.class"))
    for name, (package, label) in FRONT.items():
        (d / "AndroidManifest.xml").write_text(f"""<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{package}" android:versionCode="1" android:versionName="k88-stand-in">
<uses-sdk android:minSdkVersion="26" android:targetSdkVersion="26" /><application android:label="{label}" android:hasCode="true">
<activity android:name="k88.front.Front" android:exported="true" android:screenOrientation="landscape" android:theme="@android:style/Theme.NoTitleBar.Fullscreen" /></application></manifest>""", encoding="utf-8")
        raw = d / f"{name}.raw.apk"
        subprocess.run([str(SDK / "build-tools/34.0.0/aapt.exe"), "package", "-f", "-M", str(d / "AndroidManifest.xml"), "-I", str(android), "-F", str(raw)], check=True)
        with zipfile.ZipFile(raw, "a", zipfile.ZIP_DEFLATED) as z:
            z.write(d / "classes.dex", "classes.dex")
        sign(raw, STOCK / f"built/front_{name}.apk")


def sign(raw, out):
    tools = SDK / "build-tools/34.0.0"
    subprocess.run([str(tools / "zipalign.exe"), "-f", "4", str(raw), str(out)], check=True)
    java("-jar", tools / "lib/apksigner.jar", "sign", "--key", TOOLS / "platform.pk8", "--cert", TOOLS / "platform.x509.pem", "--min-sdk-version", 17, "--v2-signing-enabled", "false", out)
    raw.unlink()
    print(out)


if __name__ == "__main__":
    if sys.argv[1:] == ["lib"]:
        lib()
    elif sys.argv[1:2] == ["refs"]:
        refs(*sys.argv[2:])
    elif sys.argv[1:] == ["front"]:
        front()
    elif sys.argv[1:2] == ["app"] and len(sys.argv) > 2:
        failed = []
        for n in sys.argv[2:]:
            try:
                app(n)
            except Exception as e:
                failed.append(n + ": " + str(e)[:200])
        sys.exit("\n".join(failed) or 0)
    else:
        sys.exit(__doc__)
