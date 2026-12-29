package com.veloster.car3d;

/**
 * Which car the 내 차 screen shows, by the car's product name (vehicle.CarModel: Build.PRODUCT in the car, the car's cfg
 * car_product on the phone), and what goes with that mesh. Only the shown car's files are read. A car without a row here
 * has no 내 차 screen (vehicle.CarModel.model3d, owner 12-25); of() still answers the i30 for it. The Veloster's files are not in the app
 * (pack: vehicle.ModelPack). Adding one (아반떼 AD: ad_kr, adpe_kr): its folder under assets/car3d with a LICENSE.txt, a row
 * here, its product in of() and model3d, its files in scripts/build.py's phone list; a non-commercial one goes in a pack. No Android: host-tested (Car3DTest).
 */
public final class CarKind {
    public final String model, lampBase, lampGlow;
    /** Those files are in the download (vehicle.ModelPack), not the app's assets. */
    public final boolean pack;
    /** The credit lines on screen (UiText keys; the licences want the author, source, licence and that it was changed). */
    public final String[] credit;
    /** The blank number plate's text. */
    public final String plate;
    /** The rim blur's disc: the rim with its lip, and just outside the rim's outer face (metres from the hub). */
    public final float rimRadius, rimFaceX;
    /** The drawn tyre, metres: it rolls over the lane marks without slipping. */
    public final float tyreRadius;
    /** The front turn bar is the position lamp too (the owner's i30 PD, CarRenderer LAMP_VS). */
    public final boolean barPosition;
    /** The rear plate is lit with the tail lamps (its mesh carries the POSITION group). */
    public final boolean plateLamp;
    /** The rear doors' button: a car with one rear door names its side. */
    public final String rearDoor;
    /** The automatic camera's rails (CarCamera). */
    final float[][] rails;

    private CarKind(String folder, String mesh, String[] credit, String plate, float rimRadius, float rimFaceX, float tyreRadius,
                    boolean barPosition, boolean plateLamp, String rearDoor, float[][] rails) {
        pack = folder.isEmpty(); model = folder + mesh; lampBase = folder + "lamp_base.png"; lampGlow = folder + "lamp_glow.png";
        this.credit = credit; this.plate = plate; this.rimRadius = rimRadius; this.rimFaceX = rimFaceX; this.tyreRadius = tyreRadius;
        this.barPosition = barPosition; this.plateLamp = plateLamp; this.rearDoor = rearDoor; this.rails = rails;
    }

    /** The i30 N mesh (scripts/car3d_model.py). Its tyre is the owner's i30 PD's (CarState.TYRE_RADIUS_M); the rim is 19 in with its lip (0.261 m). */
    public static final CarKind I30 = new CarKind("car3d/", "i30n.bin", new String[] {"3D 모델 \"hyundai i30 n\" · amogusstrikesback2 · CC BY 4.0"},
        "i30 PD", 0.263f, 0.122f, 0.319f, true, false, "뒷문", CarCamera.RAILS);
    /** 벨로스터 JS: the Veloster N mesh (scripts/car3d_veloster.mjs, CC BY-NC-SA 4.0: modelpack/veloster/LICENSE.txt, out of the app), one door on
     *  the driver's side, two on the other. Its 235/35 R19 tyre: 0.3236 m. The door signals are untried on this car: no
     *  recording of a JS yet, and its values are not read (vehicle.CarModel RECORD), so its parts open by the buttons only. */
    public static final CarKind JS = new CarKind("", "js.bin", new String[] {"3D 모델 \"2022 Hyundai Veloster N\" · Ddiaz Design",
        "CC BY-NC-SA 4.0 · 고쳐 씀: 면 줄임 · 부위 나눔 · 번호판 더함", "sketchfab.com/3d-models/d85ea2322d814899ad5905210f2c0e5a"},
        "JS", 0.247f, 0.121f, 0.3236f, false, true, "조수석 뒷문", CarCamera.RAILS_JS);

    public static CarKind of(String product) { return "js_kr".equals(product) || "jsn_kr".equals(product) ? JS : I30; }
}
