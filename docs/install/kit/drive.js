// The page's own car: a pedal in, the dashboard's values out. No recorded drive, no real place or time: the odometer says 12345.
// Gear ratios are the app's (GearRpm.DCT_OVERALL); 100 km/h is the end of the road. Boost stays at -0.02 bar or above, as the real car reports it.
const RATIO = [16.913, 10.093, 6.594, 4.756, 3.754, 3.083, 2.591], K = 8.1, IDLE = 760, RED = 6500, clamp = (v, a, b) => Math.min(b, Math.max(a, v));
export class Drive {
  constructor() { Object.assign(this, {t: 0, rpm: IDLE, kmh: 0, gear: 1, pedal: 0, brake: 0, foot: 0, stop: 0, boost: -.02, g: 0, lat: 0, steer: 0, shift: 0, from: 0, neutral: false, water: 88, oil: 92, odd: 84, even: 79, km: 12345, peak: -.02}); }
  /** seconds; foot and stop (0..1) are what the visitor holds down. */
  step(dt) {
    dt = Math.min(dt, .05); this.t += dt; const s = this;
    s.pedal += (s.foot - s.pedal) * (1 - Math.exp(-dt / .09)); s.brake += (s.stop - s.brake) * (1 - Math.exp(-dt / .07));
    const spool = clamp((s.rpm - 1500) / 1700, 0, 1) * s.pedal, want = Math.max(-.02, -.35 + 1.35 * spool); s.boost += (want - s.boost) * (1 - Math.exp(-dt / (want > s.boost ? .32 : .1)));
    if (s.neutral) {
      const to = IDLE + (RED + 150 - IDLE) * Math.pow(s.pedal, 1.05); s.rpm += (to - s.rpm) * (1 - Math.exp(-dt / (to > s.rpm ? .16 : .34)));
      if (s.rpm > RED) s.rpm = RED - 180; s.kmh = Math.max(0, s.kmh - 30 * dt); s.g *= Math.exp(-dt / .2);
    } else {
      const r = RATIO[s.gear - 1], torque = clamp(.55 + s.rpm / 4200, .5, 1) * (s.rpm > 5600 ? 1 - (s.rpm - 5600) / 2600 : 1);
      let a = s.shift > 0 ? 0 : s.pedal * torque * r * .48; a -= .1 + s.kmh * s.kmh * .00006 + s.brake * 8 + (s.pedal < .04 ? r * .035 : 0); if (s.kmh > 92) a -= (s.kmh - 92) * .5;
      const was = s.kmh; s.kmh = clamp(s.kmh + a * 3.6 * dt, 0, 100); const real = (s.kmh - was) / 3.6 / dt / 9.81; s.g += (real - s.g) * (1 - Math.exp(-dt / .12));
      const lock = Math.max(s.kmh * K * r, IDLE + s.pedal * 1500 * (s.kmh < 14 ? 1 : 0));
      if (s.shift > 0) { s.shift = Math.max(0, s.shift - dt); const u = 1 - s.shift / .2; s.rpm = s.from + (lock - s.from) * u * u * (3 - 2 * u); }
      else { s.rpm += (lock - s.rpm) * (1 - Math.exp(-dt / .05));
        const up = 2300 + s.pedal * 3900, down = 1250 + s.pedal * 1500;
        if (s.rpm > up && s.gear < 7) s.to(s.gear + 1); else if (s.gear > 1 && s.kmh * K * RATIO[s.gear - 1] < down) s.to(s.gear - 1); }
    }
    s.steer = 14 * Math.sin(s.t / 3.1) * Math.min(1, s.kmh / 30); s.lat = .24 * Math.sin(s.t / 3.1) * Math.min(1, s.kmh / 70); s.km += s.kmh / 3600 * dt; s.peak = Math.max(s.peak, s.boost);
    s.odd += ((s.gear % 2 ? 92 : 84) + s.pedal * 14 - s.odd) * dt / 9; s.even += ((s.gear % 2 ? 80 : 90) + s.pedal * 12 - s.even) * dt / 9;
  }
  to(n) { this.from = this.rpm; this.gear = n; this.shift = .2; }
  /** Telemetry's signal numbers. */
  values() {
    const s = this, load = clamp(18 + s.pedal * 78, 0, 100), nm = s.pedal < .04 ? -18 : (90 + 175 * clamp((s.boost + .3) / 1.2, 0, 1)) * (.35 + .65 * s.pedal), mv = s.kmh > .5, g = s.neutral ? 0 : s.gear;
    return {0: Math.round(s.rpm / 10) * 10, 1: s.oil, 2: s.water, 7: Math.round(s.kmh), 8: g, 9: s.pedal * 100, 10: s.brake * 46, 11: s.lat, 12: s.g, 13: -s.steer, 14: 21, 15: Math.max(0, nm * s.rpm / 7024), 16: Math.max(0, nm), 17: s.boost, 18: 35, 19: 35, 20: 34, 21: 34, 22: 0, 23: 0, 24: 0, 26: 14.1, 27: Math.abs(5 * Math.cos(s.t / 3.1)), 29: 34, 30: s.neutral ? 0 : 3, 31: Math.floor(s.km), 32: load, 33: s.lat * 9, 34: 0, 35: 0,
      36: clamp(3 + s.pedal * 92, 0, 100), 37: .7 + s.rpm / 1000 * (.35 + s.pedal * 3.4), 38: 420, 39: 11.2, 42: 24 - s.pedal * 14, 43: s.brake > .05 ? 1 : 0, 44: Math.sin(s.t / 3.1) * 1.4, 45: 0, 46: 0, 47: 0, 48: 0, 49: 0, 50: 0, 51: 0, 53: 0, 54: 0, 55: 0, 57: 62, 66: s.odd, 67: s.even, 70: 31, 71: 32, 72: 30, 73: 30, 74: 92, 75: 94, 76: 92, 78: 0, 82: s.oil,
      83: mv ? s.kmh * K * RATIO[g % 2 ? g - 1 : clamp(g, 0, 6)] : IDLE, 84: mv ? s.kmh * K * RATIO[g % 2 ? clamp(g, 0, 6) : g - 1] : IDLE, 85: 0, 86: 0, 87: g % 2 ? g : Math.min(7, g + 1), 88: g % 2 ? Math.min(6, g + 1) : g, 89: 1};
  }
  /** A calm drive by itself, until someone takes the pedal: away, up through the gears, off, brake, again. */
  auto() { const u = this.t % 17; this.foot = u < 6.5 ? .62 : u < 9 ? .3 : u < 11 ? 0 : 0; this.stop = u > 11.5 && u < 15.2 ? .34 : 0; }
}
