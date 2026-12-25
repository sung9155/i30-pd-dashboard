package com.veloster.car3d;

/**
 * Where 내 차's HUD puts its parts, in its own px: 800 x 480 on the car's screen, so nothing moves there. Another shape (the
 * phone app) keeps one scale for both axes: 800 across a wide screen (480 up when that is the shorter), 480 across a
 * tall one. The top-right buttons sit at the right edge (rx; a row lower on a tall screen, ry), the test buttons at the
 * bottom (by) over the whole width: on a tall screen the lamp buttons in two rows of four (the turn signals at the ends of
 * the upper one) and the opening buttons in two rows of three above them. No Android: host-tested (Car3DTest).
 */
public final class CarHud {
    public static final float CHIP_Y = 420, CHIP_H = 46, CHIP_GAP = 8, CHIP_L = 12;
    /** The row of opening buttons above the lamp row (the car's screen). */
    public static final float OPEN_Y = CHIP_Y - CHIP_H - CHIP_GAP;
    public static final int CHIPS = 8, OPENS = 6;
    private static final int[] NARROW_SLOT = {0, 1, 4, 5, 6, 7, 2, 3};
    /** View px per HUD px, the HUD's size, the top-right buttons' and the test buttons' offsets. */
    public float s = 1, w = 800, h = 480, rx, ry, by;
    /** View px kept clear at the bottom (the phone's 재생 바 while a recording plays): the test buttons sit above it. 0 on the car. */
    public float lift;
    /** Lines of the model's credit past the first (CarKind.credit): on a tall screen the buttons under them move down. */
    public int more;
    public static final float LINE = 15;

    public void layout(int vw, int vh) {
        if (vw <= 0 || vh <= 0) return;
        s = Math.min(vw / (vw >= vh ? 800f : 480f), vh / 480f);
        w = vw / s; h = vh / s; rx = w - 800; ry = narrow() ? 78 + LINE * more : 0; by = h - 480 - lift / s;
    }
    public boolean narrow() { return w < 799.5f; }
    private int slot(int i) { return narrow() ? NARROW_SLOT[i] : i; }
    private int chipCols() { return narrow() ? 4 : CHIPS; }
    public float chipW() { return (w - 2 * CHIP_L - (chipCols() - 1) * CHIP_GAP) / chipCols(); }
    public float chipX(int i) { return CHIP_L + slot(i) % chipCols() * (chipW() + CHIP_GAP); }
    public float chipY(int i) { return CHIP_Y - (narrow() && slot(i) < 4 ? CHIP_H + CHIP_GAP : 0); }
    private int openCols() { return narrow() ? 3 : OPENS; }
    public float openW() { return (w - 2 * CHIP_L - (openCols() - 1) * CHIP_GAP) / openCols(); }
    public float openX(int i) { return CHIP_L + i % openCols() * (openW() + CHIP_GAP); }
    public float openY(int i) { return narrow() ? CHIP_Y - (CHIP_H + CHIP_GAP) * (i < 3 ? 3 : 2) : OPEN_Y; }
}
