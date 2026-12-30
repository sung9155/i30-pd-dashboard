import com.veloster.car3d.CarCamera;
import com.veloster.car3d.CarFrameGate;
import com.veloster.car3d.CarKind;
import com.veloster.car3d.CarModel;
import com.veloster.car3d.CarScene;
import com.veloster.car3d.CarState;
import com.veloster.neondrive.DriveSignals;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Paths;

/** 내 차 (3D car): the shipped mesh parses and is laid out as the renderer expects; lamps / steering / roll logic. */
public class Car3DTest {
    static void check(boolean v, String message) { if (!v) throw new AssertionError(message); }

    /** Dark pixels inside the plate's edge: {count, left, right, top, bottom}. */
    static int[] plateInk(android.graphics.Bitmap b) {
        int w = b.getWidth(), h = b.getHeight(); int[] px = new int[w * h]; b.getPixels(px, 0, w, 0, 0, w, h);
        int n = 0, l = w, r = -1, t = h, bo = -1;
        for (int y = 5; y < h - 5; y++) for (int x = 5; x < w - 5; x++) {
            int c = px[y * w + x]; if (((c >> 16) & 255) + ((c >> 8) & 255) + (c & 255) > 300) continue;
            n++; l = Math.min(l, x); r = Math.max(r, x); t = Math.min(t, y); bo = Math.max(bo, y);
        }
        return new int[] {n, l, r, t, bo};
    }

    /** 벨로스터 (owner 12-25): its own mesh for js / jsn only, read alone; every other car keeps the i30's files and numbers. */
    static void veloster() throws Exception {
        for (String p : new String[] {"pd_kr", "ad_kr", "adpe_kr", "os_kr", "", null, "js", "JS_KR"}) check(CarKind.of(p) == CarKind.I30, "the i30 mesh for " + p);
        check(CarKind.of("js_kr") == CarKind.JS && CarKind.of("jsn_kr") == CarKind.JS, "the Veloster mesh for js / jsn");
        for (String p : new String[] {"pd_kr", "js_kr", "jsn_kr"}) check(com.veloster.vehicle.CarModel.of(p).model3d(), "its own 3D model: " + p);
        for (String p : new String[] {"ad_kr", "adpe_kr", "lffl_kr", "lfflhev_kr", "lfflphev_kr", "ig_kr", "ighev_kr", "os_kr", "os19_kr", "tlfl_kr", "qx_kr", "tm_kr", "ig19_kr", "vf_kr", "vfsd_kr", "nc18_kr", "aehev_kr", "aephev_kr", "K88", "", null}) check(!com.veloster.vehicle.CarModel.of(p).model3d(), "no 3D model, no 내 차: " + p);
        CarKind i = CarKind.I30, j = CarKind.JS;
        check(i.model.equals(CarScene.MODEL) && i.lampBase.equals("car3d/lamp_base.png") && i.lampGlow.equals("car3d/lamp_glow.png") && i.credit.length == 1 && i.plate.equals("i30 PD")
            && i.rimRadius == .263f && i.rimFaceX == .122f && i.tyreRadius == CarState.TYRE_RADIUS_M && i.barPosition && !i.plateLamp && i.rearDoor.equals("뒷문"), "the i30 as it was");
        java.nio.file.Path root = Paths.get(System.getProperty("vn.root", ".")), assets = root.resolve("modelpack/veloster");   // the Veloster's: a download, never in an APK (owner 12-28)
        for (CarKind k : new CarKind[] {i, j}) for (String f : new String[] {k.model, k.lampBase, k.lampGlow}) check(Files.size((k.pack ? assets : root.resolve("apps/dashboard/assets")).resolve(f)) > 0, "shipped: " + f);
        check(j.pack && !i.pack && !Files.exists(root.resolve("apps/dashboard/assets/car3d/js")), "the i30 in the app, the Veloster out of it");
        String licence = new String(Files.readAllBytes(assets.resolve("LICENSE.txt")), "UTF-8"), credit = java.util.Arrays.toString(j.credit);
        for (String s : new String[] {"2022 Hyundai Veloster N", "Ddiaz Design", "CC BY-NC-SA 4.0", "d85ea2322d814899ad5905210f2c0e5a"}) check(licence.contains(s) && credit.contains(s), "credited on screen and in its folder: " + s);
        CarModel m = CarModel.parse(Files.readAllBytes(assets.resolve(j.model)));
        check(m.triangles > 40000 && m.triangles < 55000, "about the i30's size: " + m.triangles);
        int[] hinged = new int[CarModel.HINGES + 1], wheels = new int[4], callipers = new int[4], groups = new int[CarState.GROUPS]; float[] hx = new float[CarModel.HINGES + 1], hz = new float[CarModel.HINGES + 1];
        float minY = 9, maxY = -9, minZ = 9, maxZ = -9, pf = 0, pr = 0, tyre = 0;
        for (CarModel.Chunk c : m.chunks) {
            if (c.motion == CarModel.WHEEL) wheels[c.corner]++;
            if (c.motion == CarModel.CALLIPER) callipers[c.corner]++;
            if (c.motion == CarModel.WHEEL) check((c.corner == CarModel.FL || c.corner == CarModel.RL) == (c.px > 0) && (c.corner <= CarModel.FR) == (c.pz > 0) && Math.abs(c.py - j.tyreRadius) < .003f, "wheel hub " + c.corner);
            if (c.motion == CarModel.HINGE) { hinged[c.corner]++; hx[c.corner] = c.px; hz[c.corner] = c.pz; }
            ByteBuffer v = c.vertexData.duplicate().order(ByteOrder.nativeOrder());
            for (int n = 0; n < c.vertices; n++) {
                float vy = v.getFloat(n * CarModel.STRIDE + 4), vz = v.getFloat(n * CarModel.STRIDE + 8), y = vy + c.py, z = vz + c.pz;
                if (c.corner != CarModel.ENGINE || c.motion != CarModel.HINGE) { minY = Math.min(minY, y); maxY = Math.max(maxY, y); }
                minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
                if (c.motion == CarModel.WHEEL) tyre = Math.max(tyre, (float) Math.hypot(vy, vz));
                if (c.program == CarModel.PLATE) { pf = Math.max(pf, z); pr = Math.min(pr, z); }
                int g = v.getShort(n * CarModel.STRIDE + 18) & 0xffff; check(g < CarState.GROUPS, "lamp group in range"); groups[g]++;
            }
        }
        check(hinged[CarModel.DOOR_FL] > 0 && hinged[CarModel.DOOR_FR] > 0 && hinged[CarModel.DOOR_RR] > 0 && hinged[CarModel.DOOR_RL] == 0, "one door on the driver's side, two on the other");
        for (int h : new int[] {CarModel.BONNET, CarModel.HATCH, CarModel.MIRROR_L, CarModel.MIRROR_R, CarModel.ENGINE}) check(hinged[h] > 0, "hinged part " + h);
        check(hx[CarModel.DOOR_FL] > .7f && hx[CarModel.DOOR_FR] < -.7f && hx[CarModel.DOOR_RR] < -.7f && hz[CarModel.DOOR_RR] < hz[CarModel.DOOR_FR] - .7f && hx[CarModel.MIRROR_L] > .6f && hx[CarModel.MIRROR_R] < -.6f && hz[CarModel.HATCH] < -1, "each part hinged on its own side");
        for (int n = 0; n < 4; n++) check(wheels[n] > 0 && callipers[n] > 0, "wheel and calliper " + n);
        check(Math.abs(tyre - j.tyreRadius) < .003f, "the drawn tyre: " + tyre);
        check(Math.abs(minY) < .02f && maxY > 1.35f && maxY < 1.5f && maxZ - minZ > 4.15f && maxZ - minZ < 4.35f && pf > 1.9f && pr < -1.9f, "a Veloster's size, standing on the road: " + minY + " " + maxY + " " + (maxZ - minZ) + " " + pf + " " + pr);
        for (int g : new int[] {CarState.HEAD, CarState.POSITION, CarState.TAIL, CarState.STOP, CarState.TURN_L, CarState.TURN_R, CarState.REVERSE, 8}) check(groups[g] > 0, "lamp group " + g);
        int plateSpots = 0;
        for (CarModel.Spot s : m.spots) {
            check(s.gain > 0 && s.gain <= 1 && s.hinge < CarState.OPENINGS && s.hinge != CarModel.DOOR_RL, "spot");
            if (s.group == CarState.TURN_L) check(s.x > 0, "left turn lamps on +X");
            if (s.group == CarState.TURN_R) check(s.x < 0, "right turn lamps on -X");
            if (s.group == CarState.HEAD) check(s.z > 1.2f, "headlamps in front");
            if (s.group == CarState.TAIL || s.group == CarState.STOP || s.group == CarState.REVERSE) check(s.z < -1.2f, "tail, stop and reversing lamps behind");
            if (s.group == CarState.POSITION && s.z < 0) { plateSpots++; check(s.gain < 1, "dimmer plate lamps"); }
        }
        check(plateSpots == 2, "two plate lamps: " + plateSpots);
        for (CarModel.Spot s : CarModel.parse(Files.readAllBytes(root.resolve("apps/dashboard/assets").resolve(i.model))).spots) check(s.gain == 1, "the i30's spots as they were");
    }

    /** The HUD's layout (CarHud, 2026-12-09: the phone app shows 내 차 too): the car's 800 x 480 keeps the places it had;
     *  other shapes keep one scale, the buttons inside the screen and apart from each other. */
    static void hud() {
        com.veloster.car3d.CarHud h = new com.veloster.car3d.CarHud();
        h.layout(800, 480);
        check(h.s == 1 && h.w == 800 && h.h == 480 && h.rx == 0 && h.ry == 0 && h.by == 0 && !h.narrow(), "the car's screen: its own px, nothing moved");
        float cw = (800 - 2 * 12 - 7 * 8) / 8f, ow = (800 - 2 * 12 - 5 * 8) / 6f;   // the widths and places before
        check(h.chipW() == cw && h.openW() == ow, "the car's button widths");
        for (int i = 0; i < 8; i++) check(h.chipX(i) == 12 + i * (cw + 8) && h.chipY(i) == 420, "the car's lamp button " + i);
        for (int i = 0; i < 6; i++) check(h.openX(i) == 12 + i * (ow + 8) && h.openY(i) == 366, "the car's opening button " + i);
        int[][] shapes = {{1920, 984}, {2400, 1004}, {1080, 1776}, {720, 1184}, {1600, 2440}, {2560, 1480}, {1024, 700}, {800, 1200}};
        for (int[] v : shapes) {
            h.more = 2; h.layout(v[0], v[1]);   // the Veloster's three credit lines
            check(h.narrow() ? 10 + h.ry >= 74 + 2 * com.veloster.car3d.CarHud.LINE : h.ry == 0, v[0] + "x" + v[1] + ": upright, the top buttons under a longer credit");
            h.more = 0; h.layout(v[0], v[1]);
            String at = v[0] + "x" + v[1];
            check(Math.abs(h.w * h.s - v[0]) < 0.01f && Math.abs(h.h * h.s - v[1]) < 0.01f && h.h >= 479.99f && h.w >= 479.99f, at + ": one scale covers the screen");
            check(h.narrow() == (v[0] < v[1]) && (h.narrow() ? Math.abs(h.w - 480) < 0.01f : h.w >= 799.99f), at + ": 480 across upright, 800 or more on its side");
            check(458 + h.rx >= 72 && 784 + h.rx <= h.w + 0.01f, at + ": the top-right buttons inside the screen");
            check(!h.narrow() || 10 + h.ry >= 74, at + ": upright, they sit under the title's lines");
            java.util.List<float[]> r = new java.util.ArrayList<float[]>();
            for (int i = 0; i < 8; i++) r.add(new float[]{h.chipX(i), h.chipY(i) + h.by, h.chipW()});
            for (int i = 0; i < 6; i++) r.add(new float[]{h.openX(i), h.openY(i) + h.by, h.openW()});
            for (int i = 0; i < r.size(); i++) {
                float[] a = r.get(i);
                check(a[0] >= 11.99f && a[0] + a[2] <= h.w - 11.99f && a[1] + 46 <= h.h + 0.01f && a[1] >= 10 + h.ry + 46, at + ": test button " + i + " inside, under the top buttons");
                check(a[2] >= 86, at + ": test button " + i + " wide enough to read (" + a[2] + ")");
                for (int j = 0; j < i; j++) { float[] b = r.get(j); check(a[1] != b[1] ? Math.abs(a[1] - b[1]) >= 46 + 7.99f : Math.abs(a[0] - b[0]) >= Math.min(a[2], b[2]) + 7.99f, at + ": test buttons " + i + " and " + j + " apart"); }
            }
        }
        // the phone's 재생 바 (12-17): lift px kept clear, every test button above it and still under the top buttons
        for (int[] v : new int[][]{{1920, 984}, {1080, 1776}, {720, 1184}}) {
            h.lift = 210; h.layout(v[0], v[1]);
            float floor = (v[1] - h.lift) / h.s;
            for (int i = 0; i < 8; i++) check(h.chipY(i) + h.by + 46 <= floor + 0.01f && h.chipY(i) + h.by >= 10 + h.ry + 46, v[0] + "x" + v[1] + ": lamp button " + i + " above the bar");
            for (int i = 0; i < 6; i++) check(h.openY(i) + h.by + 46 <= floor + 0.01f && h.openY(i) + h.by >= 10 + h.ry + 46, v[0] + "x" + v[1] + ": opening button " + i + " above the bar");
        }
        h.lift = 0;
    }

    public static void main(String[] args) throws Exception {
        hud();
        // the header strip over the 3D view (CarMenu, 2026-12-06)
        com.veloster.car3d.CarMenu menu = new com.veloster.car3d.CarMenu();
        menu.dock(true); menu.show(1000);
        check(menu.shown(4999) && !menu.shown(5000), "4 s on a visit");
        menu.keep(4000); check(menu.shown(7999) && !menu.shown(8000), "a touch on the strip starts the 4 s again");
        check(!menu.chips(1000), "a visit: the strip only, no test buttons");
        menu.tapEmpty(5000); check(!menu.shown(5000) && !menu.chips(5000), "a tap while it shows: strip and test buttons away");
        menu.keep(5100); check(!menu.shown(5100), "keep does not bring a hidden strip back");
        menu.tapEmpty(6000); check(menu.shown(9999) && menu.chips(9999), "a tap: strip 4 s and the test buttons");
        check(!menu.shown(10000) && !menu.chips(10000), "the test buttons go with the strip after 4 s (12-06 car: they stayed)");
        menu.tapEmpty(20000); menu.keep(23000); check(menu.chips(26999) && !menu.chips(27000), "a button press starts both 4 s again");
        menu.show(30000); check(menu.shown(30000) && !menu.chips(30000), "coming back: strip only");
        com.veloster.car3d.CarMenu alone = new com.veloster.car3d.CarMenu(); alone.show(0);
        alone.tapEmpty(1); boolean on = alone.chips(99999); alone.tapEmpty(2);
        check(!alone.shown(1) && on && !alone.chips(3), "standalone: no strip, a tap toggles the test buttons (no timer)");
        byte[] data = Files.readAllBytes(Paths.get(System.getProperty("vn.root", "."), "apps/dashboard/assets/car3d/i30n.bin"));
        CarModel m = CarModel.parse(data);
        check(m.triangles > 20000 && m.triangles < 125000, "triangle budget for the head unit: " + m.triangles);
        int[] wheels = new int[4], callipers = new int[4]; boolean lamp = false, glass = false;
        float minY = 9, maxY = -9, minZ = 9, maxZ = -9, minX = 9, maxX = -9;
        int[] groups = new int[CarState.GROUPS];
        int[] mirrorLamp = new int[2];   // body vertices of the mirrors' side repeaters, left / right
        int[] hinged = new int[CarModel.HINGES]; float[] hx = new float[CarModel.HINGES], hy = new float[CarModel.HINGES], hz = new float[CarModel.HINGES];
        for (CarModel.Chunk c : m.chunks) {
            if (c.motion == CarModel.WHEEL) wheels[c.corner]++;
            if (c.motion == CarModel.CALLIPER) callipers[c.corner]++;
            lamp |= c.program == CarModel.LAMP; glass |= c.program == CarModel.GLASS;
            ByteBuffer v = c.vertexData.duplicate().order(ByteOrder.nativeOrder());
            for (int i = 0; i < c.vertices; i++) {
                float x = v.getFloat(i * CarModel.STRIDE) + c.px, y = v.getFloat(i * CarModel.STRIDE + 4) + c.py, z = v.getFloat(i * CarModel.STRIDE + 8) + c.pz;
                minX = Math.min(minX, x); maxX = Math.max(maxX, x); minY = Math.min(minY, y); maxY = Math.max(maxY, y); minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
                int g = v.getShort(i * CarModel.STRIDE + 18) & 0xffff;
                check(g < CarState.GROUPS, "lamp group in range");
                if (c.program == CarModel.LAMP || g == 8) groups[g]++;
                if (c.program == CarModel.BODY && (g == CarState.TURN_L || g == CarState.TURN_R)) {
                    check(c.motion == CarModel.HINGE && c.corner == (g == CarState.TURN_L ? CarModel.MIRROR_L : CarModel.MIRROR_R), "body turn lamps only on that side's mirror");
                    mirrorLamp[g - CarState.TURN_L]++;
                }
            }
            if (c.motion == CarModel.HINGE) { hinged[c.corner]++; hx[c.corner] = c.px; hy[c.corner] = c.py; hz[c.corner] = c.pz; }
            if (c.motion == CarModel.WHEEL || c.motion == CarModel.CALLIPER) {
                check(c.py > 0.3f && c.py < 0.35f, "wheel pivot at the axle height (tyre radius)");
                check((c.corner == CarModel.FL || c.corner == CarModel.RL) == (c.px > 0), "left corners on +X");
                check((c.corner <= CarModel.FR) == (c.pz > 0), "front corners on +Z");
            }
        }
        for (int k = 0; k < 4; k++) check(wheels[k] == 1 && callipers[k] == 1, "every corner has a wheel and a calliper: " + k);
        check(lamp && glass, "lamp and glass parts present");
        // number plates: one part, front (in the grille) and rear, UVs across the whole plate
        int plates = 0; float pf = 0, pr = 0, umin = 9, umax = -9, vmin = 9, vmax = -9;
        for (CarModel.Chunk c : m.chunks) if (c.program == CarModel.PLATE) {
            plates++;
            ByteBuffer v = c.vertexData.duplicate().order(ByteOrder.nativeOrder());
            for (int i = 0; i < c.vertices; i++) {
                float z = v.getFloat(i * CarModel.STRIDE + 8), u = (v.getShort(i * CarModel.STRIDE + 24) & 0xffff) / 65535f, w = (v.getShort(i * CarModel.STRIDE + 26) & 0xffff) / 65535f;
                pf = Math.max(pf, z); pr = Math.min(pr, z);
                umin = Math.min(umin, u); umax = Math.max(umax, u); vmin = Math.min(vmin, w); vmax = Math.max(vmax, w);
                check((v.getShort(i * CarModel.STRIDE + 18) & 0xffff) == CarState.NONE, "plates never glow");
            }
        }
        check(plates == 1 && pf > 2.1f && pr < -2.0f, "front and rear plate: " + plates + " " + pf + " " + pr);
        check(umin == 0 && umax == 1 && vmin == 0 && vmax == 1, "plate UVs span the plate picture");
        for (int h = 0; h < CarModel.HINGES; h++) check(hinged[h] > 0, "hinged part present: " + h);
        check(hx[CarModel.DOOR_FL] > 0.7f && hz[CarModel.DOOR_FL] > 0.5f && hx[CarModel.DOOR_FR] < -0.7f && hz[CarModel.DOOR_FR] > 0.5f, "front doors hinge at their front edge, outer side");
        check(hx[CarModel.DOOR_RL] > 0.7f && hx[CarModel.DOOR_RR] < -0.7f && hz[CarModel.DOOR_RL] < 0 && hz[CarModel.DOOR_RL] > -0.6f && Math.abs(hz[CarModel.DOOR_RR] - hz[CarModel.DOOR_RL]) < 0.01f, "rear doors hinged behind the B-pillar");
        check(hz[CarModel.BONNET] > 0.7f && hz[CarModel.BONNET] < 1.1f && hy[CarModel.BONNET] > 0.7f, "bonnet hinged at its rear edge");
        check(hz[CarModel.HATCH] < -1.2f && hy[CarModel.HATCH] > 1.2f && hx[CarModel.HATCH] == 0, "hatch hinged at the roof");
        check(hx[CarModel.MIRROR_L] > 0.6f && hx[CarModel.MIRROR_R] < -0.6f && hy[CarModel.MIRROR_L] > 0.9f && hz[CarModel.MIRROR_L] > hz[CarModel.DOOR_RL] && hz[CarModel.MIRROR_L] < hz[CarModel.DOOR_FL], "mirrors fold at their base on each front door");
        for (int h = 0; h < CarModel.HINGES; h += 2) if (h != CarModel.BONNET) check(Math.abs(hx[h] + hx[h + 1]) < 0.01f && Math.abs(hy[h] - hy[h + 1]) < 0.01f, "left and right hinge alike: " + h);
        check(Math.abs(minY) < 0.01f, "the car stands on y=0");
        check(maxZ - minZ > 4.25f && maxZ - minZ < 4.45f, "length of an i30 hatch (4,340 mm class): " + (maxZ - minZ));
        check(maxX - minX > 1.75f && maxX - minX < 2.15f, "width with mirrors: " + (maxX - minX));
        check(maxY > 1.4f && maxY < 1.5f, "height (1,455 mm class): " + maxY);
        check(mirrorLamp[0] > 0 && mirrorLamp[1] > 0, "each mirror has its side repeater: " + mirrorLamp[0] + "/" + mirrorLamp[1]);
        for (int g : new int[] {CarState.HEAD, CarState.TAIL, CarState.STOP, CarState.TURN_L, CarState.TURN_R, CarState.REVERSE, 8})
            check(groups[g] > 0, "lamp group has triangles: " + g);
        boolean[] spot = new boolean[CarState.GROUPS];
        int mirrorSpots = 0;
        for (CarModel.Spot s : m.spots) {
            spot[s.group] = true;
            if (s.group == CarState.TURN_L) check(s.x > 0, "left turn lamps on the car's left (+X)");
            if (s.group == CarState.TURN_R) check(s.x < 0, "right turn lamps on the car's right");
            boolean mirror = s.hinge == CarModel.MIRROR_L || s.hinge == CarModel.MIRROR_R;
            if (mirror) mirrorSpots++;
            if (mirror) check(s.group == (s.hinge == CarModel.MIRROR_L ? CarState.TURN_L : CarState.TURN_R) && Math.abs(s.x) > 0.9f && s.y > 0.95f, "a mirror's spot: its side's repeater, folding with it");
            if ((s.group == CarState.TURN_L || s.group == CarState.TURN_R) && !mirror)   // the owner's i30 PD: the bumper bar, the outer rear lamp's lower bar
                check(s.z > 1.5 ? s.y < 0.6f : s.z < -1.5f && Math.abs(s.x) > 0.62f && s.y < 0.94f, "turn signal: low front bar or the outer rear lamp's lower bar " + s.x + "," + s.y + "," + s.z);
            if (s.group == CarState.REVERSE) check(s.z < -1.5f && Math.abs(s.x) < 0.62f, "reversing lamps on the inner (tailgate) part " + s.x);
            if (s.group == CarState.HEAD) check(s.z > 1.5f && s.nz > 0, "headlamps at the front, facing forward");
            if (s.group == CarState.TAIL || s.group == CarState.STOP) check(s.z < -1.5f, "tail / stop lamps at the back");
            if (s.group == CarState.REVERSE || s.group == CarState.STOP && Math.abs(s.x) < 0.2f) check(s.hinge == CarModel.HATCH, "the reversing lamps and the high-mount stop lamp lift with the hatch");
            if (s.group == CarState.HEAD || s.z > 1.5f) check(s.hinge == -1, "front lamps on the body");
            check(s.hinge < CarState.OPENINGS, "lamp spots ride on the body or an opening part");
        }
        check(spot[CarState.HEAD] && spot[CarState.TAIL] && spot[CarState.STOP] && spot[CarState.TURN_L] && spot[CarState.TURN_R], "halo spots for the lamps");
        check(mirrorSpots == 2, "a halo on each mirror's repeater: " + mirrorSpots);
        // corrupt files are refused
        byte[] bad = data.clone(); bad[0] = 'X';
        try { CarModel.parse(bad); check(false, "bad magic refused"); } catch (java.io.IOException expected) { }
        try { CarModel.parse(java.util.Arrays.copyOf(data, data.length - 7)); check(false, "truncated file refused"); } catch (java.io.IOException expected) { }

        // ---- CarState ----
        CarState s = new CarState();
        s.update(null, 0, 1000);
        check(!s.live && s.glow[CarState.HEAD] == 0 && s.wheelDeg == 0, "no data: everything off, wheels straight");
        s.update(null, CarState.TEST_HEAD, 1100);
        check(s.head && s.tail && s.glow[CarState.HEAD] > 0.9f && s.glow[CarState.TAIL] > 0.3f && s.glow[CarState.TAIL] < 0.6f, "headlamps bring the tail lamps at tail brightness");
        s.update(null, CarState.TEST_HEAD | CarState.TEST_STOP, 1400);
        check(s.glow[CarState.TAIL] > 0.95f && s.glow[CarState.STOP] > 0.95f, "brake: tail lamps to full, high-mount stop lamp on");
        s.update(null, CarState.TEST_LEFT, 1500);
        boolean sawOn = false, sawOff = false;
        for (long t = 1500; t < 3000; t += 20) { s.update(null, CarState.TEST_LEFT, t); if (s.left) sawOn = true; else sawOff = true; check(!s.right, "only the left side blinks"); }
        check(sawOn && sawOff && s.leftActive, "test turn signal self-blinks");

        // doors, bonnet, hatch, mirrors: test buttons open and shut them at a steady pace, eased in the swing
        CarState op = new CarState(); long td = 20_000;
        op.update(null, 0, td);
        for (int h = 0; h < CarState.OPENINGS; h++) check(op.open[h] == 0 && op.hingeDeg(h) == 0, "everything shut at first");
        op.update(null, CarState.TEST_DOOR_FL | CarState.TEST_MIRRORS, td += 300);
        check(op.open[CarModel.DOOR_FL] > 0.2f && op.open[CarModel.DOOR_FL] < 0.5f && op.animating(), "the door is swinging after 0.3 s");
        check(op.open[CarModel.DOOR_FR] == 0 && op.open[CarModel.DOOR_RL] == 0 && op.open[CarModel.BONNET] == 0, "only the asked part moves");
        for (int i = 0; i < 10; i++) op.update(null, CarState.TEST_DOOR_FL | CarState.TEST_MIRRORS, td += 100);
        check(op.open[CarModel.DOOR_FL] == 1 && Math.abs(op.hingeDeg(CarModel.DOOR_FL) - CarState.HINGE_DEG[CarModel.DOOR_FL]) < 0.01f, "fully open after 0.9 s");
        check(op.open[CarModel.MIRROR_L] == 1 && op.open[CarModel.MIRROR_R] == 1, "both mirrors fold together");
        for (int h = 0; h < CarState.OPENINGS; h++) check(CarState.HINGE_PARENT[h] < h, "a hinged part's parent comes before it: " + h);
        check(CarState.HINGE_PARENT[CarModel.MIRROR_L] == CarModel.DOOR_FL && CarState.HINGE_PARENT[CarModel.MIRROR_R] == CarModel.DOOR_FR, "the mirrors ride on the front doors");
        for (int i = 0; i < 10; i++) op.update(null, 0, td += 100);
        check(op.open[CarModel.DOOR_FL] == 0 && op.open[CarModel.MIRROR_R] == 0 && !op.animating(), "released: shut again and still");
        for (int i = 0; i < 10; i++) op.update(null, CarState.TEST_DOORS_REAR, td += 100);
        check(op.open[CarModel.DOOR_RL] == 1 && op.open[CarModel.DOOR_RR] == 1 && op.open[CarModel.DOOR_FL] == 0, "one button opens both rear doors");
        // 크루즈 · 차로 (owner 12-29): eased, the view idles after, nothing without the car
        CarState la = new CarState(); DriveSignals.Snapshot road = new DriveSignals.Snapshot(); road.live = true; la.update(road, 0, td);
        road.cruise = road.laneBoth = true; la.update(road, 0, td += 100); check(la.lane[0] > 0 && la.lane[0] < 1 && la.animating(), "the lane comes in");
        for (int i = 0; i < 20; i++) la.update(road, 0, td += 100); check(la.lane[0] == 1 && la.lane[1] == 1 && la.lane[2] == 0 && !la.animating(), "there, and still");
        for (int i = 0; i < 20; i++) la.update(null, 0, td += 100); check(la.lane[0] == 0 && la.lane[1] == 0 && !la.animating(), "the signal lost: gone");
        // the car's door switches (PdSignals) open the same parts; a stale feed (not live) leaves them to the buttons
        CarState ds = new CarState(); DriveSignals.Snapshot door = new DriveSignals.Snapshot(); door.live = true; door.driverOpen = door.hatchOpen = true;
        for (int i = 0; i < 10; i++) ds.update(door, 0, td += 100);
        check(ds.open[CarModel.DOOR_FL] == 1 && ds.open[CarModel.HATCH] == 1 && ds.open[CarModel.DOOR_FR] == 0 && ds.open[CarModel.BONNET] == 0, "an open driver door and trunk show open");
        door.live = false; for (int i = 0; i < 10; i++) ds.update(door, 0, td += 100);
        check(ds.open[CarModel.DOOR_FL] == 0 && ds.open[CarModel.HATCH] == 0, "no live feed: shut");
        check(CarState.OPENINGS == CarModel.HINGES && CarState.HINGE_AXIS.length == CarState.OPENINGS && CarState.HINGE_DEG.length == CarState.OPENINGS && CarState.HINGE_PARENT.length == CarState.OPENINGS, "an axis, a swing and a parent for every hinged part");
        for (int h = 0; h < CarState.OPENINGS; h++) {
            float[] a = CarState.HINGE_AXIS[h];
            check(Math.abs(a[0] * a[0] + a[1] * a[1] + a[2] * a[2] - 1) < 1e-6f && CarState.HINGE_DEG[h] > 30 && CarState.HINGE_DEG[h] < 90, "hinge axis / swing " + h);
        }

        // live signals
        DriveSignals sig = new DriveSignals();
        long t0 = 10_000;
        byte[] cgw = new byte[8];
        cgw[4] = (byte) (2 << 6);   // light switch at headlamps
        cgw[2] = (byte) (1 << 3);   // left lamp lit
        sig.record(DriveSignals.CGW1, cgw, t0);
        sig.record(DriveSignals.SAS11, new byte[] {(byte) 0x2c, (byte) 0x01, 0, 0, 0}, t0);   // +30.0 deg raw = left
        sig.record(DriveSignals.EMS12, new byte[] {0, 0, 0, 0, 2, 0, 0, 0}, t0);              // brake pressed
        sig.record(DriveSignals.CLU11, new byte[] {0, (byte) 72, 0, 0}, t0);                  // 36 km/h
        CarState live = new CarState();
        live.update(sig.snapshot(t0), 0, t0);
        check(live.live && live.head && live.tail && live.stop, "live: headlamps, tail and stop lamps");
        check(live.left && !live.right, "live: the real left lamp phase");
        check(live.steerDeg < 0 && live.wheelDeg > 0, "steering left turns the front wheels left (+Y rotation)");
        check(Math.abs(live.wheelDeg - 30f / CarState.STEER_RATIO) < 0.01f, "road wheel angle = steering / ratio");
        cgw[2] = 0; sig.record(DriveSignals.CGW1, cgw, t0 + 400);
        live.update(sig.snapshot(t0 + 400), 0, t0 + 400);
        check(!live.left && live.leftActive, "lamp off phase while still blinking");
        // slow: the drawn wheel follows the real speed, no blur
        sig.record(DriveSignals.CLU11, new byte[] {0, (byte) 10, 0, 0}, t0 + 400);   // 5 km/h
        live.update(sig.snapshot(t0 + 400), 0, t0 + 400);
        float roll = live.rollDeg;
        live.update(sig.snapshot(t0 + 500), 0, t0 + 500);
        float expected = (float) Math.toDegrees(5 / 3.6 / CarState.TYRE_RADIUS_M * 0.1);
        float d = ((live.rollDeg - roll) % 360 + 360) % 360;
        check(Math.abs(d - expected) < 0.5f && live.blur == 0, "wheels roll with speed, no blur at walking pace: " + d + " vs " + expected);
        sig.record(DriveSignals.CLU11, new byte[] {0, (byte) 72, 0, 0}, t0 + 500);   // back to 36 km/h
        live.update(sig.snapshot(t0 + 500), 0, t0 + 500);
        check(live.blur > 0.99f, "36 km/h: rims fully blurred");
        // suspension follows the G sensor (the sensor's sign set by LONG_SIGN): braking dives the nose, accelerating squats, cornering left lifts the left side
        CarState sus = new CarState(); long ts = 50_000;
        for (int i = 0; i < 40; i++) sus.update(null, -0.9f * CarState.LONG_SIGN, 0f, 0, ts += 33);
        check(sus.pitchDeg > 2f, "hard braking (-0.9 g): nose down " + sus.pitchDeg);
        for (int i = 0; i < 40; i++) sus.update(null, 0.4f * CarState.LONG_SIGN, 0f, 0, ts += 33);
        check(sus.pitchDeg < -1f, "accelerating (+0.4 g): nose up " + sus.pitchDeg);
        for (int i = 0; i < 60; i++) sus.update(null, 0f, 0.6f, 0, ts += 33);
        check(sus.rollBodyDeg > 1f && Math.abs(sus.pitchDeg) < 0.5f, "cornering left: body leans right (left side up) " + sus.rollBodyDeg);
        for (int i = 0; i < 60; i++) sus.update(null, Float.NaN, Float.NaN, 0, ts += 33);
        check(Math.abs(sus.pitchDeg) < 0.2f && Math.abs(sus.rollBodyDeg) < 0.2f, "no G sensor: level");
        CarState parked = new CarState(); long tp = 90_000;
        for (int i = 0; i < 30; i++) parked.update(null, CarState.TEST_STOP | CarState.TEST_STEER, tp += 33);
        check(Math.abs(parked.pitchDeg) < 0.01f && Math.abs(parked.rollBodyDeg) < 0.01f, "test buttons never tilt the body, only the G sensor does");
        for (int i = 0; i < 60; i++) parked.update(null, 0, tp += 33);
        check(Math.abs(parked.pitchDeg) < 0.2f, "released: settles back level");
        // parked on a slope: a steady G tilts the body once, then nothing moves and the view may idle
        CarState slope = new CarState(); long tl = 120_000;
        slope.update(null, 0f, 0f, 0, tl);
        slope.update(null, 0.05f, 0.03f, 0, tl += 33);
        check(slope.animating(), "the G changed: the body is on its way to the new angle");
        for (int i = 0; i < 150; i++) slope.update(null, 0.05f, 0.03f, 0, tl += 33);
        check(Math.abs(slope.pitchDeg + 0.05f * CarState.PITCH_PER_G) < 0.01f && Math.abs(slope.rollBodyDeg - 0.03f * CarState.ROLL_PER_G) < 0.01f, "steady G: the body rests at its angle " + slope.pitchDeg + " / " + slope.rollBodyDeg);
        check(!slope.animating(), "steady G (parked on a slope): settled, not animating");
        slope.update(null, -0.4f, 0.03f, 0, tl += 33);
        check(slope.animating(), "braking: moving again");
        float r0 = live.rollDeg; live.update(sig.snapshot(t0 + 600), 0, t0 + 600);
        float dr = ((live.rollDeg - r0) % 360 + 360) % 360;
        check(Math.abs(dr - CarState.ROLL_CAP_DPS * 0.1f) < 1f, "the drawn wheel turns at the capped rate when fast");
        live.update(null, 0, t0 + 700);
        check(!live.live && live.glow[CarState.HEAD] < 1f, "losing the signal fades the lamps");
        // backdrops: every table has a row per scene, stored values are clamped
        java.lang.reflect.Field[] fs = com.veloster.car3d.CarScene.class.getDeclaredFields();
        for (java.lang.reflect.Field f : fs) if (f.getType().isArray()) { f.setAccessible(true); check(java.lang.reflect.Array.getLength(f.get(null)) == com.veloster.car3d.CarScene.COUNT, "scene table " + f.getName()); }
        for (String f : com.veloster.car3d.CarScene.FILES) {   // panoramas: power-of-two (GLES 2.0 REPEAT wrap), 4:1
            java.awt.image.BufferedImage im = javax.imageio.ImageIO.read(Paths.get(System.getProperty("vn.root", "."), "apps/dashboard/assets", f).toFile());
            check(im != null && im.getWidth() == 2048 && im.getHeight() == 512, "backdrop panorama " + f);
        }
        check(com.veloster.car3d.CarScene.valid(9) == 0 && com.veloster.car3d.CarScene.valid(3) == 3, "stored scene clamped");
        {   // 자동 (owner 12-11): 맑은 낮 by day, 야간 도로 by night; a stored backdrop stays as it is
            int auto = com.veloster.car3d.CarScene.choice(com.veloster.car3d.CarScene.AUTO);
            check(auto == com.veloster.car3d.CarScene.AUTO && com.veloster.car3d.CarScene.choice(-5) == 0, "stored choice: auto kept, junk clamped");
            check(com.veloster.car3d.CarScene.shown(auto, false) == com.veloster.car3d.CarScene.DAY_ROAD && com.veloster.car3d.CarScene.shown(auto, true) == com.veloster.car3d.CarScene.NIGHT_ROAD, "auto: day road by day, night road by night");
            check(com.veloster.car3d.CarScene.shown(1, true) == 1 && com.veloster.car3d.CarScene.shown(6, false) == 6, "a picked backdrop ignores day / night");
        }
        {   // reflection cube map: each face looks the panorama up where GL's cube table points (R = column, G = row)
            int pw = 256, ph = 128, n = 64; int[] pano = new int[pw * ph];
            for (int y = 0; y < ph; y++) for (int x = 0; x < pw; x++) pano[y * pw + x] = 0xff000000 | x << 16 | y << 8;
            int c = (n / 2 * n + n / 2) * 4;   // just right-below the face centre
            byte[] pz = com.veloster.car3d.CarScene.cubeFace(pano, pw, ph, 4, n), px = com.veloster.car3d.CarScene.cubeFace(pano, pw, ph, 0, n);
            byte[] py = com.veloster.car3d.CarScene.cubeFace(pano, pw, ph, 2, n), ny = com.veloster.car3d.CarScene.cubeFace(pano, pw, ph, 3, n);
            check(Math.abs((pz[c] & 255) - 128) <= 3 && Math.abs((pz[c + 1] & 255) - 102) <= 3, "+Z: azimuth 0 (u 0.5), horizon (v 0.8) " + (pz[c] & 255) + "," + (pz[c + 1] & 255));
            check(Math.abs((px[c] & 255) - 192) <= 3, "+X: u 0.75 " + (px[c] & 255));
            check((py[c + 1] & 255) <= 1 && (ny[c + 1] & 255) >= 126, "+Y the top row, -Y the bottom");
            check((pz[1] & 255) < (pz[(n * n - 1) * 4 + 1] & 255), "+Z: row 0 (t = 0) looks up");
            check(pz[3] == (byte) 255, "opaque");
        }
        // plate text: cleaned, drawn black on a white plate inside its edge; empty = "i30 PD"
        check(com.veloster.car3d.CarPlate.clean("  12\uAC00\t 3456 ").equals("12\uAC00 3456"), "plate text trimmed, one space");
        check(com.veloster.car3d.CarPlate.clean("123456789012345").length() == com.veloster.car3d.CarPlate.MAX, "plate text capped");
        check(com.veloster.car3d.CarPlate.clean(null).isEmpty(), "no text");
        int[] ink = plateInk(com.veloster.car3d.CarPlate.draw("12\uAC00 3456")), none = plateInk(com.veloster.car3d.CarPlate.draw(""));
        check(none[0] > 0 && java.util.Arrays.equals(none, plateInk(com.veloster.car3d.CarPlate.draw("i30 PD"))), "blank plate: i30 PD");
        check(ink[0] > 800 && ink[1] >= 8 && ink[2] <= com.veloster.car3d.CarPlate.W - 8 && ink[3] >= 6 && ink[4] <= com.veloster.car3d.CarPlate.H - 6,
            "12\uAC00 3456: letters on the plate, clear of its edge " + java.util.Arrays.toString(ink));
        check(Math.abs((ink[1] + ink[2]) / 2f - com.veloster.car3d.CarPlate.W / 2f) < 12, "letters centred");
        // from upstream 7839d225 / a51301e1: the car shows after its first whole frame; a new backdrop keeps the old one meanwhile
        CarFrameGate gate = new CarFrameGate();
        gate.surfaceCreated();
        check(!gate.ready() && gate.drawn(-1) < 0, "partial frame stays behind the loading line");
        int old = gate.drawn(CarScene.STUDIO);
        check(!gate.ready() && gate.drawn(CarScene.STUDIO) < 0, "drawing alone does not show the car");
        gate.surfaceCreated();
        check(!gate.present(old) && !gate.ready(), "a swap from an old surface is ignored");
        int ticket = gate.drawn(CarScene.STUDIO);
        check(gate.present(ticket) && gate.ready(), "first whole frame shows the car");
        check(!gate.present(ticket) && gate.drawn(CarScene.STUDIO) < 0, "no callback on later frames");
        int sunset = gate.drawn(CarScene.SUNSET), night = gate.drawn(CarScene.NIGHT_ROAD);
        check(gate.ready() && !gate.present(sunset) && gate.present(night), "the old backdrop stays; only the latest swap counts");
        gate.paused();
        check(gate.ready() && gate.drawn(CarScene.NIGHT_ROAD) < 0, "a brief pause keeps the car shown");
        int pending = gate.drawn(CarScene.DAY_ROAD);
        gate.paused();
        check(!gate.present(pending) && gate.present(gate.drawn(CarScene.DAY_ROAD)), "a pending swap finishes on resume");
        // from upstream af19dfe3: 자동 from 4 km/h, back to the hand camera when stopped or without a speed
        CarCamera tour = new CarCamera();
        check(!tour.update(false, 95, 0, 0) && !tour.update(true, 0, 0, 500) && !tour.update(true, 3, 0, 600), "off, stopped, under 4 km/h");
        check(tour.update(true, 5, 0, 1000), "moving");
        for (int i = 0; i < CarCamera.LABELS.length; i++)
            for (int time = CarCamera.CUTS[i]; time < CarCamera.CUTS[i + 1]; time += 33) {
                check(tour.update(true, 45, Float.NaN, 1000 + time) && tour.shot == i, "shot timing");
                float[] p = tour.pose;
                for (float f : p) check(!Float.isNaN(f) && !Float.isInfinite(f), "finite camera");
                check(Math.hypot(p[0] - p[3], p[2] - p[5]) > .4 && p[1] > .1f, "camera above the road, apart from its target");
                if (i == CarCamera.WHEEL) check(p[0] > 2 && p[1] < .6f && Math.abs(p[5] - 1.263f) < .15f, "low on the i30 N's front left wheel");
                if (i == CarCamera.DRIVER) check(p[0] > 0 && p[0] < .65f && p[5] > p[2] && p[1] < 1.482f, "in the driver's seat (left), under the roof, looking ahead");
            }
        check(tour.update(true, 2, 1, 34600) && tour.shot == 0, "wraps; 1 km/h keeps it going");
        check(!tour.update(true, 0, 0, 35100) && tour.shot < 0, "stopped");
        check(!tour.update(true, Float.NaN, 0, 37000), "no speed");
        // 내 차 on a phone (2026-12-25): a quarter larger than the car's own view, and turned any way it still fits an upright screen
        check(CarCamera.fov(CarCamera.HAND, 800 / 480f) == 36, "the car's own view as it was");
        double up = 1080 / 1776., half = Math.tan(Math.toRadians(CarCamera.fov(CarCamera.HAND_PHONE, (float) up) / 2)) * up, wide = 0;
        check(Math.tan(Math.toRadians(CarCamera.fov(CarCamera.HAND, (float) up) / 2)) * up / half > 1.2, "larger upright");
        check(Math.tan(Math.toRadians(18)) / Math.tan(Math.toRadians(CarCamera.fov(CarCamera.HAND_PHONE, 2) / 2)) > 1.2, "larger on its side");
        for (int yaw = 0; yaw < 360; yaw += 5) {
            double sy = Math.sin(Math.toRadians(yaw)), cy = Math.cos(Math.toRadians(yaw)), sp = Math.sin(Math.toRadians(5)), cp = Math.cos(Math.toRadians(5));
            for (CarModel.Chunk c : m.chunks) {
                java.nio.ByteBuffer v = c.vertexData.duplicate().order(ByteOrder.LITTLE_ENDIAN);
                boolean own = c.motion != 0;   // wheels and hinged parts: from their pivot
                for (int i = 0; i < c.vertices; i++) {   // from the target (0, .58, -.1), the eye 6 m off
                    double x = v.getFloat(i * CarModel.STRIDE) + (own ? c.px : 0), y = v.getFloat(i * CarModel.STRIDE + 4) + (own ? c.py : 0) - .58, z = v.getFloat(i * CarModel.STRIDE + 8) + (own ? c.pz : 0) + .1;
                    wide = Math.max(wide, Math.abs(x * cy - z * sy) / (6 - (x * sy * cp + y * sp + z * cy * cp)));
                }
            }
        }
        check(wide < half * .98 && wide > half * .85, "the whole car across an upright phone, and it fills it: " + wide + " of " + half);
        CarState inf = new CarState();
        DriveSignals.Snapshot wild = new DriveSignals.Snapshot(); wild.live = true; wild.steerDeg = Float.POSITIVE_INFINITY;
        inf.update(wild, 0, 0, 0, 1000);
        check(inf.wheelDeg == 0f, "an infinite steering angle is no angle");
        veloster();
        System.out.println("PASS: 3D car mesh (" + m.triangles + " triangles, " + m.chunks.length + " chunks), lamp groups, wheels, hinged parts, lamp, steering and opening logic");
    }
}
