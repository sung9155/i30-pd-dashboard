package com.veloster.navipatch;

import com.google.common.collect.ImmutableList;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jf.dexlib2.DexFileFactory;
import org.jf.dexlib2.Format;
import org.jf.dexlib2.Opcode;
import org.jf.dexlib2.Opcodes;
import org.jf.dexlib2.VersionMap;
import org.jf.dexlib2.analysis.AnalysisException;
import org.jf.dexlib2.analysis.AnalyzedInstruction;
import org.jf.dexlib2.analysis.ClassPath;
import org.jf.dexlib2.analysis.ClassPathResolver;
import org.jf.dexlib2.analysis.InlineMethodResolver;
import org.jf.dexlib2.analysis.MethodAnalyzer;
import org.jf.dexlib2.dexbacked.DexBackedDexFile;
import org.jf.dexlib2.dexbacked.DexBackedOdexFile;
import org.jf.dexlib2.iface.ClassDef;
import org.jf.dexlib2.iface.DexFile;
import org.jf.dexlib2.iface.Method;
import org.jf.dexlib2.iface.MethodImplementation;
import org.jf.dexlib2.iface.MultiDexContainer;
import org.jf.dexlib2.iface.instruction.Instruction;
import org.jf.dexlib2.immutable.ImmutableClassDef;
import org.jf.dexlib2.immutable.ImmutableMethod;
import org.jf.dexlib2.immutable.ImmutableMethodImplementation;
import org.jf.dexlib2.immutable.ImmutableMethodParameter;
import org.jf.dexlib2.immutable.instruction.ImmutableInstruction;
import org.jf.dexlib2.immutable.instruction.ImmutableInstruction10x;
import org.jf.dexlib2.immutable.instruction.ImmutableInstruction35c;
import org.jf.dexlib2.immutable.reference.ImmutableMethodReference;
import org.jf.dexlib2.writer.io.MemoryDataStore;
import org.jf.dexlib2.writer.pool.DexPool;

/**
 * Makes the navigation OSD patch from the head unit's own factory navigation (HKMC_Navi_ExSL, com.mnsoft.navi), so no
 * factory code is ever distributed: the odex is deodexed against the head unit's own framework (dexlib2, the way
 * baksmali deodex does it), the OSD and cluster entry points are renamed vnOrig* and get wrappers into VnOsdBridge
 * (the dashboard's own code, merged from bridge.dex), and one standard classes.dex comes out.
 *
 * Wrappers only: no instruction is inserted into a factory method, so no code offset, branch, try block or debug item
 * moves (the optional map pacing, NaviMapPatch, swaps two calls for calls of the same width). Deodexing swaps optimised instructions for their standard forms of the same size; that is checked per method.
 * Plain Java with dexlib2 (no Android): the same code runs on the head unit and in host tests.
 */
public final class NaviPatcher {
    /** Bumped when the bridge or the wrapped methods change: an older patched navigation is offered an update. */
    public static final int VERSION = 2;   // 2: the ADAS horizon (upstream 7b342f2)
    public static final String BRIDGE = "Lcom/mnsoft/navi/popup/VnOsdBridge;";
    static final int API = 17;

    /** One wrapped factory method: class, name, parameter types, and the bridge method (null: hide, then original). */
    static final class Wrap {
        final String cls, name, bridge;
        final String[] params;
        Wrap(String cls, String name, String bridge, String... params) { this.cls = cls; this.name = name; this.bridge = bridge; this.params = params; }
        String orig() { return "vnOrig" + Character.toUpperCase(name.charAt(0)) + name.substring(1); }
    }

    static final String POPUP = "Lcom/mnsoft/navi/popup/NaviPopupManager;", NATIVE = "Lcom/mnsoft/navi/NativeCall;",
        PARSER = "Lcom/mnsoft/navi/message/NaviClusterParser;", CLUSTER = "Lcom/mnsoft/navi/cluster/NaviClusterManager;";
    static final List<Wrap> WRAPS = Collections.unmodifiableList(java.util.Arrays.asList(
        new Wrap(POPUP, "requestShowOSDPopup", "popup", "I", "I", "I", "Ljava/lang/String;", "[B"),
        new Wrap(POPUP, "requestHideOSDPopup", null),
        new Wrap(NATIVE, "showOSDView", "nativeImage", "[B"),
        new Wrap(NATIVE, "showOsd", "nativeText", "Ljava/lang/String;", "I"),
        new Wrap(NATIVE, "HideOSDView", null),
        new Wrap(NATIVE, "HideOSDTextOnGoing", null),
        // cluster guidance: the bridge gets a copy first, then the factory method runs unchanged
        new Wrap(PARSER, "mainParserToIL", "cluster", "[B", "I"),
        new Wrap(CLUSTER, "sendClusterData", "clusterData", "I", "[I", "[D", "[Ljava/lang/String;", "[B"),
        // v2, the ADAS monitor: the ADAS horizon in all three engine forms (libExSLNavi sendAdasData: ADASIS v2 bytes
        // 0x6A..0x9E, the 0x17D4.. arrays, the 0x31.. united arrays; the factory Java code handles only part of the first).
        // sendClusterParser is not wrapped: the engine's JNI layer never calls it in this build. All three are in our
        // car's V141 odex (sha256 bdf47a84.., public static void, checked 2026-12-11).
        new Wrap(NATIVE, "sendClusterADASParser", "rawAdas", "[B", "I"),
        new Wrap(NATIVE, "sendClusterADASUnited", "adasUnited", "I", "[I", "[D", "[Ljava/lang/String;", "[B"),
        new Wrap(NATIVE, "sendClusterADAS20", "adas20", "I", "[I", "[D", "[Ljava/lang/String;")));

    /** Wrappers that give the bridge a copy and then run the factory method unchanged (the others replace it). */
    static boolean copyFirst(Wrap w) {
        return w.bridge != null && (w.cls.equals(PARSER) || w.cls.equals(CLUSTER) || w.name.startsWith("sendCluster"));
    }

    public interface Log {
        void line(String s);
        /** 0..100 through the patch: the framework read, then class by class. */
        void progress(int percent);
    }

    /**
     * i30 PD: android:versionCode of a binary AndroidManifest.xml (the resource map names attribute 0x0101021b, the
     * first start tag is the manifest), and a copy with it set to code (same length). The patch goes in one above the
     * factory copy: V141's package scan at every cold boot drops an update whose version is not above /system's (this
     * head unit has no quick boot, so every start is one), as the menu and SystemUI patches showed.
     */
    public static int versionCode(byte[] axml) { return versionAt(axml, -1, false); }
    public static byte[] withVersionCode(byte[] axml, int code) { byte[] out = axml.clone(); versionAt(out, code, true); return out; }
    private static int versionAt(byte[] b, int code, boolean write) {
        java.nio.ByteBuffer q = java.nio.ByteBuffer.wrap(b).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        int[] ids = new int[0];
        for (int o = 8; o + 8 <= b.length; ) {
            int type = q.getShort(o) & 0xffff, header = q.getShort(o + 2) & 0xffff, size = q.getInt(o + 4);
            if (size <= 0) break;
            if (type == 0x0180) {   // resource map: string index -> attribute id
                ids = new int[(size - header) / 4];
                for (int i = 0; i < ids.length; i++) ids[i] = q.getInt(o + header + 4 * i);
            } else if (type == 0x0102) {   // the first start tag: the manifest
                int start = q.getShort(o + 24) & 0xffff, attrSize = q.getShort(o + 26) & 0xffff, count = q.getShort(o + 28) & 0xffff;
                for (int i = 0; i < count; i++) {
                    int at = o + 16 + start + i * attrSize, name = q.getInt(at + 4);
                    if (name >= 0 && name < ids.length && ids[name] == 0x0101021b) {
                        int old = q.getInt(at + 16);
                        if (write) q.putInt(at + 16, code);
                        return old;
                    }
                }
                break;
            }
            o += size;
        }
        throw new IllegalArgumentException("android:versionCode not found in the manifest");
    }

    /**
     * What the backups leave out: what the navigation makes again by itself (car 2026-11-30: 63.7 MB of data, 56 MB of
     * it these). BIN: the engine (libExSLNavi.so 48.8 MB), unpacked from the map SD card by NaviFileUtil.libCheckUpdate*
     * whenever BIN's Navi_Version*.txt is missing or older (factory code; dated with the map update, not the firmware);
     * 원래대로 moves it aside instead (removeScript). cache; HippoLog and UserData/faultLog: logs (the factory's own
     * firmware-update backup skips HippoLog too); the KOR traffic caches (TPEG and others, refetched while driving).
     * Kept: databases, shared_prefs, the rest of UserData (favourites, home, recent destinations, settings).
     */
    public static final String[] BACKUP_EXCLUDE = {"BIN", "cache", "HippoLog", "UserData/faultLog",
        "UserData/KOR/traffic", "UserData/KOR/TPEG", "UserData/KOR/IPTPEG", "UserData/KOR/liveinfo"};

    /**
     * A patch made earlier (its marker) installs again as it is: same factory apk and odex, same patch version and the
     * same bridge (this build's bridge.dex), every hash present.
     */
    public static boolean canReuse(java.util.Properties p, String apkSha, String odexSha, String bridgeSha) { return canReuse(p, apkSha, odexSha, bridgeSha, null); }
    /** paceSha: this build's pace.dex when 지도 자주 그리기 is wanted, null when not (a patch without it is the same as ever). */
    public static boolean canReuse(java.util.Properties p, String apkSha, String odexSha, String bridgeSha, String paceSha) {
        return (paceSha == null ? mapPace(p) != MAP_ON : mapPace(p) != MAP_NONE && paceSha.length() > 0 && paceSha.equals(p.getProperty("pace_sha256")))
            && apkSha.length() > 0 && odexSha.length() > 0 && bridgeSha.length() > 0
            && apkSha.equals(p.getProperty("source_apk_sha256")) && odexSha.equals(p.getProperty("source_odex_sha256"))
            && bridgeSha.equals(p.getProperty("bridge_sha256")) && String.valueOf(VERSION).equals(p.getProperty("version"));
    }

    /** 지도 자주 그리기 in a patch's marker: not asked for, in it, or asked for but this navigation's structure did not fit
     *  (then the patch is the plain one). Only a patch asked for with it carries the lines. */
    public static final int MAP_NONE = 0, MAP_ON = 1, MAP_UNFIT = 2;
    public static int mapPace(java.util.Properties p) {
        String v = p.getProperty("map_pace");
        return "on".equals(v) ? MAP_ON : "unfit".equals(v) ? MAP_UNFIT : MAP_NONE;
    }
    /** The marker's lines for it: none when it was not asked for, so that marker stays as it was. */
    public static String mapPaceLines(String paceSha, boolean in) {
        return paceSha == null ? "" : "map_pace=" + (in ? "on" : "unfit") + "\npace_sha256=" + paceSha + "\n";
    }
    /** The installed patch and the switch disagree: 다시 설치 needed. Off and never asked for: never. */
    public static boolean mapPaceStale(boolean wanted, int installed) { return wanted ? installed == MAP_NONE : installed == MAP_ON; }

    /** busybox tar options leaving BACKUP_EXCLUDE out of an archive of /data/data/p (firmware busybox 1.31.1, emulator). */
    public static String excludes(String p) {
        StringBuilder s = new StringBuilder();
        for (String x : BACKUP_EXCLUDE) s.append(" --exclude=").append(p).append('/').append(x);
        return s.toString();
    }

    /** The navigation's data as a .tgz (without BACKUP_EXCLUDE); a failed archive is deleted. */
    public static String backupCommand(String p, String archive) {
        return "busybox tar -czf " + archive + " -C /data/data" + excludes(p) + " " + p + " || { rm -f " + archive + "; false; }";
    }

    /** Our backups: navi-data-YYYYMMDD-HHMMSS.tgz (install) and navi-data-before-remove-….tgz (원래대로). */
    static final java.util.regex.Pattern BACKUP_NAME = java.util.regex.Pattern.compile("navi-data-(?:before-remove-)?(\\d{8}-\\d{6})\\.tgz");

    /**
     * The backup files to delete after just was written: just stays whatever its name says (a head unit clock behind
     * the older names: the emulator's was), and the newest of the others by the time in the name up to keep in all.
     * Other names are never listed.
     */
    public static List<String> oldBackups(String[] names, int keep, String just) {
        List<String> ours = new java.util.ArrayList<String>();
        if (names != null) for (String n : names) if (BACKUP_NAME.matcher(n).matches() && !n.equals(just)) ours.add(n);
        Collections.sort(ours, new java.util.Comparator<String>() {
            public int compare(String a, String b) { return stamp(b).compareTo(stamp(a)); }   // newest first
        });
        int others = Math.max(0, keep - 1);
        return ours.size() <= others ? Collections.<String>emptyList() : ours.subList(others, ours.size());
    }
    private static String stamp(String n) { java.util.regex.Matcher m = BACKUP_NAME.matcher(n); m.matches(); return m.group(1); }

    /**
     * The shell lines of removeKeepingData (host-tested for their order: back up, uninstall, put back, own). BIN is not
     * in the archive: it moves aside (same partition, no copy) before the uninstall wipes the data, and back after.
     * The archive waits on shared storage (any app may write there) while the uninstall runs, and root extracts it:
     * its SHA-256 is taken right after writing and must be the same right before the extract, else VN_CHANGED and no
     * extract. A busybox without sha256sum gives two empty sums: the extract goes on as before (V141's has it).
     */
    public static String removeScript(String p, String archive) {
        String d = "/data/data/" + p, k = "/data/local/tmp/vn-navi-BIN";
        String binBack = "[ -d " + k + " ] && [ -d " + d + " ] && { rm -rf " + d + "/BIN; mv " + k + " " + d + "/BIN; }; ";
        String sum = "$(busybox sha256sum " + archive + " | busybox cut -d' ' -f1)";
        return "am force-stop " + p + "; " + backupCommand(p, archive) + " || { echo VN_NOBACKUP; exit 1; }; "
            + "S=" + sum + "; "
            + "rm -rf " + k + "; [ -d " + d + "/BIN ] && mv " + d + "/BIN " + k + "; "
            + "pm uninstall " + p + "; "
            + binBack
            + "U=$(dumpsys package " + p + " | busybox grep -o 'userId=[0-9]*' | busybox head -1 | busybox cut -d= -f2); "
            + "L=$(busybox readlink " + d + "/lib); "
            + "R=0; [ -n \"$U\" ] && { [ \"" + sum + "\" = \"$S\" ] || { echo VN_CHANGED; false; }; } && busybox tar -xzf " + archive + " -C /data/data && R=1; "
            + binBack   // the data dir did not exist yet right after the uninstall
            + "[ $R = 1 ] && { "
            + "if [ -n \"$L\" ]; then rm " + d + "/lib; ln -s \"$L\" " + d + "/lib; fi; "
            + "for x in " + d + "/*; do [ \"${x##*/}\" = lib ] || busybox chown -R $U:$U \"$x\"; done; "
            + "busybox chown $U:$U " + d + "; echo VN_RESTORED; }";
    }

    public static final class Result {
        public final byte[] dex;
        public final int classes, deodexedMethods;
        public final List<String> wrapped;
        Result(byte[] dex, int classes, int deodexedMethods, List<String> wrapped) {
            this.dex = dex; this.classes = classes; this.deodexedMethods = deodexedMethods; this.wrapped = wrapped;
        }
    }

    /** Refused: the input is not the navigation this patch knows, or a step could not be done safely. */
    public static final class Refused extends IOException {
        public Refused(String why) { super(why); }
    }

    private NaviPatcher() {}

    /**
     * odex: /system/app/HKMC_Navi_ExSL.odex; frameworkDirs: where its boot class path (/system/framework/*.odex)
     * is; bridgeDex: the dashboard's bridge classes.
     */
    public static Result patch(File odex, List<String> frameworkDirs, byte[] bridgeDex, Log log) throws IOException { return patch(odex, frameworkDirs, bridgeDex, null, log); }
    /** paceDex: VnMapPace for 지도 자주 그리기 (NaviMapPatch), or null: then nothing of the map is touched. */
    public static Result patch(File odex, List<String> frameworkDirs, byte[] bridgeDex, byte[] paceDex, Log log) throws IOException {
        Opcodes opcodes = Opcodes.forApi(API);
        MultiDexContainer<? extends DexBackedDexFile> container = DexFileFactory.loadDexContainer(odex, opcodes);
        List<String> names = container.getDexEntryNames();
        if (names.size() != 1) throw new Refused("expected one dex in " + odex + ", found " + names.size());
        MultiDexContainer.DexEntry<? extends DexBackedDexFile> entry = container.getEntry(names.get(0));
        DexBackedDexFile dex = entry.getDexFile();
        if (!(dex instanceof DexBackedOdexFile)) throw new Refused("not an odex: " + odex);
        DexBackedOdexFile odexFile = (DexBackedOdexFile) dex;
        log.line("odex " + odexFile.getOdexVersion() + ", boot class path " + odexFile.getDependencies().size() + " entries");
        log.progress(3);
        // as baksmali deodex: boot class path from the odex's own dependency list, package-private access unchecked
        ClassPathResolver resolver = new ClassPathResolver(frameworkDirs, Collections.<String>emptyList(), entry);
        ClassPath classPath = new ClassPath(resolver.getResolvedClassProviders(), false, VersionMap.mapApiToArtVersion(API));
        InlineMethodResolver inline = InlineMethodResolver.createInlineMethodResolver(odexFile.getOdexVersion());
        log.progress(15);
        return rewrite(odexFile.getClasses(), classPath, inline, bridgeDex, paceDex, log);
    }

    /** Deodexes (when a method has optimised instructions), wraps, adds the bridge and writes one dex. */
    static Result rewrite(Iterable<? extends ClassDef> input, ClassPath classPath, InlineMethodResolver inline, byte[] bridgeDex, Log log)
            throws IOException { return rewrite(input, classPath, inline, bridgeDex, null, log); }
    static Result rewrite(Iterable<? extends ClassDef> input, ClassPath classPath, InlineMethodResolver inline, byte[] bridgeDex, byte[] paceDex, Log log)
            throws IOException {
        Opcodes opcodes = Opcodes.forApi(API);
        DexFile pace = paceDex == null ? null : new DexBackedDexFile(opcodes, paceDex);
        boolean canPace = pace != null && NaviMapPatch.available(input, pace.getClasses()), paced = false;
        DexPool pool = new DexPool(opcodes);
        int classes = 0, deodexed = 0;
        List<String> wrapped = new ArrayList<String>();
        boolean bridgeClash = false;
        int total = 0;
        for (ClassDef ignored : input) total++;
        for (ClassDef c : input) {
            if (total > 0 && classes % 8 == 0) log.progress(15 + 80 * classes / total);
            if (c.getType().equals(BRIDGE)) bridgeClash = true;
            List<Method> direct = new ArrayList<Method>(), virtual = new ArrayList<Method>();
            int[] count = {0};
            for (Method m : c.getDirectMethods()) direct.add(deodex(classPath, inline, m, count));
            for (Method m : c.getVirtualMethods()) virtual.add(deodex(classPath, inline, m, count));
            deodexed += count[0];
            if (canPace && NaviMapPatch.GL.equals(c.getType())) paced = NaviMapPatch.apply(direct);
            for (Wrap w : WRAPS) {
                if (!w.cls.equals(c.getType())) continue;
                int at = find(direct, w);
                if (at < 0) throw new Refused("method not found: " + w.cls + "->" + w.name);
                Method orig = direct.get(at);
                if ((orig.getAccessFlags() & 0x8) == 0 || !"V".equals(orig.getReturnType())) throw new Refused("unexpected signature: " + w.name);
                direct.set(at, renamed(orig, w.orig()));
                direct.add(wrapper(w));
                wrapped.add(w.cls + "->" + w.name);
            }
            // dexopt leaves its own marks in an odex's class flags (0x10000 pre-verified, 0x20000 optimised): a standard
            // dex must not carry them (the verifier rejects "invalid class flags"), as baksmali drops them too
            pool.internClass(new ImmutableClassDef(c.getType(), c.getAccessFlags() & 0xffff, c.getSuperclass(), c.getInterfaces(),
                    c.getSourceFile(), c.getAnnotations(), c.getStaticFields(), c.getInstanceFields(), direct, virtual));
            classes++;
        }
        if (bridgeClash) throw new Refused("the navigation already contains VnOsdBridge (already patched?)");
        if (wrapped.size() != WRAPS.size()) throw new Refused("wrapped " + wrapped.size() + " of " + WRAPS.size() + " methods");
        DexFile bridge = new DexBackedDexFile(opcodes, bridgeDex);
        int bridgeClasses = 0;
        for (ClassDef c : bridge.getClasses()) {
            if (!c.getType().startsWith("Lcom/mnsoft/navi/popup/VnOsdBridge")) throw new Refused("unexpected bridge class " + c.getType());
            pool.internClass(c);
            bridgeClasses++;
        }
        if (bridgeClasses == 0) throw new Refused("empty bridge");
        if (paced) for (ClassDef c : pace.getClasses()) if (NaviMapPatch.PACE.equals(c.getType())) pool.internClass(c);
        if (pace != null) log.line(paced ? "map pacing in" : "map pacing does not fit this navigation: factory timing kept");
        MemoryDataStore out = new MemoryDataStore();
        log.progress(96);
        pool.writeTo(out);
        byte[] data = java.util.Arrays.copyOf(out.getData(), out.getSize());
        log.progress(100);
        log.line(classes + " classes, " + deodexed + " methods deodexed, " + wrapped.size() + " wrapped, " + bridgeClasses + " bridge classes, " + data.length + " bytes");
        return new Result(data, classes, deodexed, Collections.unmodifiableList(wrapped));
    }

    /** Whether a made dex carries the map pacing (it may have been made in another process). */
    static boolean hasMapPace(byte[] dex) {
        for (ClassDef c : new DexBackedDexFile(Opcodes.forApi(API), dex).getClasses())
            if (NaviMapPatch.GL.equals(c.getType()))
                for (Method m : c.getDirectMethods())
                    if (NaviMapPatch.ref(NaviMapPatch.GL, "vnDrawInterval", "I", "I").equals(m)) return true;
        return false;
    }

    /** The method with its optimised instructions replaced (MethodAnalyzer), or itself when it has none. */
    static Method deodex(ClassPath classPath, InlineMethodResolver inline, Method m, int[] count) throws Refused {
        MethodImplementation impl = m.getImplementation();
        if (impl == null) return m;
        boolean odexed = false;
        int units = 0;
        for (Instruction i : impl.getInstructions()) {
            units += i.getCodeUnits();
            if (i.getOpcode().odexOnly()) odexed = true;
        }
        if (!odexed) return m;
        MethodAnalyzer analyzer = new MethodAnalyzer(classPath, m, inline, false);
        AnalysisException failure = analyzer.getAnalysisException();
        if (failure != null) throw new Refused("analysis failed in " + name(m) + ": " + failure.getMessage());
        List<Instruction> out = new ArrayList<Instruction>();
        int newUnits = 0;
        for (AnalyzedInstruction a : analyzer.getAnalyzedInstructions()) {
            Instruction i = a.getInstruction();
            if (i.getOpcode().format == Format.UnresolvedOdexInstruction || i.getOpcode().odexOnly())
                throw new Refused("unresolved optimised instruction in " + name(m));
            out.add(i);
            newUnits += i.getCodeUnits();
        }
        if (newUnits != units) throw new Refused("code size changed in " + name(m));
        count[0]++;
        return new ImmutableMethod(m.getDefiningClass(), m.getName(), m.getParameters(), m.getReturnType(), m.getAccessFlags(),
                m.getAnnotations(), m.getHiddenApiRestrictions(),
                new ImmutableMethodImplementation(impl.getRegisterCount(), out, impl.getTryBlocks(), impl.getDebugItems()));
    }

    static int find(List<Method> methods, Wrap w) {
        for (int i = 0; i < methods.size(); i++) {
            Method m = methods.get(i);
            if (!m.getName().equals(w.name) || m.getParameterTypes().size() != w.params.length) continue;
            boolean same = true;
            for (int k = 0; k < w.params.length; k++) same &= m.getParameterTypes().get(k).toString().equals(w.params[k]);
            if (same) return i;
        }
        return -1;
    }

    static Method renamed(Method m, String name) {
        return new ImmutableMethod(m.getDefiningClass(), name, m.getParameters(), m.getReturnType(), m.getAccessFlags(),
                m.getAnnotations(), m.getHiddenApiRestrictions(), m.getImplementation());
    }

    /** public static void name(params) { VnOsdBridge.bridge(params); }  or, for a hide: { VnOsdBridge.hide(); vnOrig(); } */
    static Method wrapper(Wrap w) {
        int regs = 0;
        for (String p : w.params) regs += p.equals("J") || p.equals("D") ? 2 : 1;
        if (regs > 5) throw new IllegalStateException("wrapper needs invoke/range: " + w.name);
        List<ImmutableMethodParameter> params = new ArrayList<ImmutableMethodParameter>();
        for (String p : w.params) params.add(new ImmutableMethodParameter(p, (java.util.Set<org.jf.dexlib2.iface.Annotation>) null, null));
        List<String> types = java.util.Arrays.asList(w.params);
        ImmutableList.Builder<ImmutableInstruction> code = ImmutableList.builder();
        if (w.bridge != null) {
            code.add(invoke(regs, new ImmutableMethodReference(BRIDGE, w.bridge, types, "V")));
        } else {
            code.add(invoke(0, new ImmutableMethodReference(BRIDGE, "hide", Collections.<String>emptyList(), "V")));
            code.add(invoke(regs, new ImmutableMethodReference(w.cls, w.orig(), types, "V")));
        }
        if (copyFirst(w))
            code.add(invoke(regs, new ImmutableMethodReference(w.cls, w.orig(), types, "V")));   // copy, then the factory code
        code.add(new ImmutableInstruction10x(Opcode.RETURN_VOID));
        return new ImmutableMethod(w.cls, w.name, params, "V", 0x9 /* public static */,
                (java.util.Set<org.jf.dexlib2.iface.Annotation>) null, (java.util.Set<org.jf.dexlib2.HiddenApiRestriction>) null,
                new ImmutableMethodImplementation(regs, code.build(), null, null));
    }

    private static ImmutableInstruction invoke(int regs, ImmutableMethodReference ref) {
        return new ImmutableInstruction35c(Opcode.INVOKE_STATIC, regs, 0, 1, 2, 3, 4, ref);
    }

    private static String name(Method m) { return m.getDefiningClass() + "->" + m.getName(); }
}
