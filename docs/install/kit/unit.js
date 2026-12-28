// The i30 PD's own screen, drawn again on its real layout (800 x 480), to practise what the car needs before the installer can work,
// and My Apps after it. Places, order, counts and messages: the 2026-01 build in the emulator; the storage page and its 3-second
// count: the 2020 build's code. My Apps: 1.62.
import {EN, t} from "./lang.js";
/** The engineer mode password by the year on the car's own clock (2026 seen in the car; 2027 read from the head unit's code). */
export const YEARS = {2026: "0567", 2027: "1278"};
/** What Factory Test takes, one line at a time. */
export const LINES = ["0A 01", "65 01", "0A 02"];
/** The parts of the way: where each starts, what ends it, which line it sends. */
export const WAYS = {open: ["home", "store"], taps: ["store", "pass"], pass: ["pass", "eng"], fact: ["eng", "diag"], code1: ["diag", "sent", 0], code2: ["diag", "sent", 1], code3: ["diag", "sent", 2], button: ["hub", "saved"], edge: ["edge", "dash"]};
const thisYear = () => YEARS[new Date().getFullYear()] ? new Date().getFullYear() : 2027;
const CSS = `:host{display:block;aspect-ratio:5/3;overflow:hidden;background:#000;user-select:none;-webkit-user-select:none;touch-action:manipulation;contain:strict}
.s{position:absolute;left:0;top:0;width:800px;height:480px;transform-origin:0 0;font:400 25px/1.25 system-ui,"Apple SD Gothic Neo","Malgun Gothic",sans-serif;color:#e9ecef;background:#000}
.s>*{position:absolute;box-sizing:border-box}
button{font:inherit;color:inherit;border:0;margin:0;padding:0;background:none;cursor:pointer;display:flex;align-items:center;justify-content:center;text-align:center;-webkit-tap-highlight-color:transparent}
button:focus-visible{outline:5px solid var(--ring,#ffb020);outline-offset:-5px}
small{display:block;font-size:17px;line-height:1.15;color:#ffd58a}
.clock{left:300px;top:0;width:200px;height:55px;font-size:32px;display:grid;place-items:center;font-weight:500}
.tag{left:12px;top:8px;height:40px;padding:0 13px;border-radius:7px;background:var(--ring,#ffb020);color:#111;display:grid;place-items:center;font-size:26px;font-weight:700;z-index:3;pointer-events:none}
.bar{left:0;top:55px;width:800px;height:47px;background:linear-gradient(#34373a,#232527);border-bottom:1px solid #3d4145;padding:0 0 0 30px;display:flex;align-items:center;gap:12px;font-size:27px}
.back{left:719px;top:58px;width:73px;height:42px;background:linear-gradient(#26324a,#141b2a);border:1px solid #3a4866;border-radius:5px}
.box{border:1px solid #2f3337;background:#05080a}
.ico{flex-direction:column;gap:10px;font-size:23px;color:#d6dadd}.ico i{display:grid;place-items:center;width:62px;height:62px;border-radius:12px;background:linear-gradient(#4b4f54,#2c2f33)}.ico.dim{display:flex;align-items:center;color:#53595f;cursor:default}.ico.dim i{opacity:.35}.en .ico{gap:5px}.en .ico i{width:54px;height:54px}
svg{fill:none;stroke:currentColor;stroke-width:2.2;stroke-linecap:round;stroke-linejoin:round;width:36px;height:36px}
.tab{left:0;width:186px;height:73px;justify-content:flex-start;text-align:left;padding-left:14px;font-size:24px;background:#2b2e31;border-bottom:1px solid #101214;color:#cfd4d8}.tab[aria-current]{background:linear-gradient(#f3f4f5,#b9bdc1);color:#111}.tab[aria-current] small{color:#6b4400}
.line{left:215px;width:560px;height:1px;background:#24282b}.lab{left:215px;font-size:24px;color:#dfe3e6}
.meter{left:215px;width:560px;height:10px;background:#2b2f33}.meter i{display:block;height:100%;background:#3d86ea}
.upd{left:372px;top:418px;width:246px;height:50px;background:linear-gradient(#4a4e52,#2e3134);border-radius:7px;font-size:25px}
.key{background:#1b1f24;border:1px solid #2a3037;font-size:32px}.key.go{background:#0f2b48;border-color:#1c4570;font-size:28px}
.field{left:20px;top:113px;width:525px;height:50px;background:#d9dcdf;color:#111;padding:0 12px;display:flex;align-items:center;font-size:29px;letter-spacing:3px}
.row{left:0;width:800px;height:65px;justify-content:flex-start;padding-left:16px;border-bottom:1px solid #1d2124;font-size:27px}
.veil{inset:0;background:rgba(0,0,0,.62)}
.pop{left:65px;top:132px;width:670px;height:270px;background:#0d1218;border:1px solid #39424c;border-radius:8px;box-shadow:0 12px 40px #000}
.pop p{position:absolute;left:20px;right:20px;top:74px;margin:0;font-size:23px;line-height:1.5;letter-spacing:-.6px;text-align:center}.pop b{position:absolute;left:0;right:0;top:16px;text-align:center;font-size:36px;color:#31b7dd}
.pop button{position:absolute;top:208px;height:54px;background:#1a2129;border:1px solid #333d47;font-size:26px}
.ft{left:0;top:103px;width:198px;height:62px;background:linear-gradient(#e4e6e8,#a9adb0);color:#0b0c0d;font-size:24px}
.send{left:219px;top:103px;height:50px;display:flex;gap:21px}.send span{box-sizing:border-box;min-width:50px;padding:0 4px;background:#161c1a;color:#8d9a94;font-size:24px;display:flex;align-items:center;white-space:pre}.send button,.win .main{position:relative}.send button{width:118px;height:49px;background:linear-gradient(#26324a,#141b2a);border:1px solid #3a4866;border-radius:4px;font-size:26px}
.kb{left:0;top:230px;width:800px;height:250px;background:#01050c;border-top:1px solid #2c3138}.k{background:#171b21;font-size:32px}.k.f{background:#10151c;border:1px solid #232a32;font-size:23px}.k.on{color:#38b6ff}.k.go{background:#0a2136;font-size:25px}
.b{word-break:keep-all;border-radius:12px;background:#101418;color:#f3f1ec;font-size:16px}.b.t2{background:#202023}.b.pill{border-radius:19px}.b.fit{font-size:14px}.b.red{color:#ef4b45}.b.app{flex-direction:column;font-size:12px;color:#a8a59e;gap:2px}.b.app svg{width:28px;height:28px}.b.card{background:#a5dbef;color:#000;flex-direction:column;align-items:flex-start;justify-content:center;padding-left:20px;font-size:30px;font-weight:700}.b.card span{font-size:14px;font-weight:400}
.set{border-radius:12px;background:#101418;flex-direction:column;align-items:flex-start;justify-content:center;gap:5px;padding-left:14px;font-size:16px;font-weight:700;text-align:left}.set em{font-style:normal;font-weight:400;font-size:12.5px;letter-spacing:-.4px;white-space:nowrap;color:#a8a59e}.set.del{align-items:center;padding:0;font-weight:400;font-size:15px;color:#a8a59e}.set em.y{color:#5fe07f}.set::after{content:"";position:absolute;right:10px;bottom:11px;width:44px;height:24px;border-radius:12px;background:radial-gradient(circle at 12px 50%,#a8a59e 0 8px,transparent 9px) #2b2b2f}.set.on::after{background:radial-gradient(circle at 32px 50%,#0b0b0c 0 8px,transparent 9px) #a5dbef}.set.no::after{display:none}
.win{left:196px;top:146px;width:408px;height:254px;border-radius:20px;background:#161618;padding:14px 12px 12px;color:#f3f1ec;box-shadow:0 10px 50px #000}.win h6{margin:0 6px 10px;font-size:18px;font-weight:400}.win .r{position:relative;width:100%;height:44px;border-radius:12px;background:#202023;margin-bottom:6px;font-size:18px;justify-content:space-between;padding:0 16px}.win .r[aria-checked=true]{background:#2f3c43}.win .r::after{content:"";width:16px;height:16px;border-radius:50%;border:2px solid #6b6964}.win .r[aria-checked=true]::after{border:5px solid #a5dbef;width:10px;height:10px;background:#161618}.win div{display:flex;gap:8px;margin-top:14px}.win div button{flex:1;height:42px;border-radius:21px;background:#202023;font-size:16px}.win div .main{background:#a5dbef;color:#000}
.edge{right:-26px;top:205px;width:74px;height:74px;border-radius:50%;background:#12161a;box-shadow:0 0 0 2px #6e767d;justify-content:flex-start;padding-left:9px}
.hit{background:transparent}
.t::before{content:"";position:absolute;border:5px solid var(--ring,#ffb020);border-radius:12px;inset:0;pointer-events:none;animation:p 1.1s ease-in-out infinite alternate}
.edge.t::before{border-radius:50%;inset:-8px}
.hit.t::before{inset:auto;width:60px;height:60px;bottom:0;border-radius:50%;background:rgba(255,176,32,.3)}.hit.l::before{left:0}.hit.r::before{right:0}
@keyframes p{to{opacity:.35}}
.n{width:60px;height:60px;top:420px;border-radius:50%;background:var(--ring,#ffb020);color:#111;display:grid;place-items:center;font-size:36px;font-weight:800;pointer-events:none;box-shadow:0 0 0 6px #0008}
.sec{left:197px;top:474px;height:6px;background:var(--ring,#ffb020);width:603px;transform-origin:0 0;pointer-events:none}
.sec.go{animation:s 3s linear forwards}@keyframes s{to{transform:scaleX(0)}}
.dot{width:74px;height:74px;margin:-37px 0 0 -37px;border-radius:50%;background:#fff5;border:5px solid #fff;z-index:9;pointer-events:none;transition:left .4s ease,top .4s ease,transform .12s;box-shadow:0 4px 18px #000a}.dot.d{transform:scale(.68);background:#fffa}
@media (prefers-reduced-motion:reduce){.t::before{animation:none}.dot{transition:none}}`;
const at = (x, y, w, h) => `style="left:${x}px;top:${y}px;width:${w}px;height:${h}px"`;
const btn = (a, x, y, w, h, html, cls = "", more = "") => `<button type="button" data-a="${a}" class="${cls}" ${more} ${at(x, y, w, h)}>${html}</button>`;
/** The stock unit speaks Korean: on the English page its words carry a small translation. */
const L = (ko, en) => EN ? `<span>${ko}<small>${en}</small></span>` : `<span>${ko}</span>`;
const I = {grid: `<path d="M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z"/>`, back: `<path d="M9 7 4 11l5 4M4 11h12a4 4 0 0 1 0 8h-4"/>`, star: `<path d="M4 7h6l2 2h8v10H4z"/>`, gear: `<circle cx="12" cy="12" r="3.4"/><path d="M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.2 2.2M16.2 16.2l2.2 2.2M18.4 5.6l-2.2 2.2M7.8 16.2l-2.2 2.2"/>`, info: `<circle cx="12" cy="12" r="8.5"/><path d="M12 11v5M12 7.6v.2"/>`, map: `<path d="m12 4 5 15-5-3.4L7 19z"/>`, snd: `<path d="M5 10v4h3l5 4V6L8 10zM16.5 9.5a4 4 0 0 1 0 5"/>`, dev: `<rect x="7" y="3.5" width="10" height="17" rx="2"/>`, mic: `<rect x="9" y="4" width="6" height="10" rx="3"/><path d="M6 11.5a6 6 0 0 0 12 0M12 17.5V20"/>`, scr: `<rect x="4" y="5" width="16" height="12" rx="1.5"/><path d="M9 20h6"/>`, tap: `<path d="M9 12V6.5a1.7 1.7 0 0 1 3.4 0V11l4.6 1a2 2 0 0 1 1.5 2.3L17.6 20H10l-4-5.5"/>`, dial: `<path d="M4.5 17a9 9 0 1 1 15 0M12 13l4-4.5"/>`, up: `<path d="M12 5 5 12h4v7h6v-7h4z"/>`, plus: `<path d="M12 5v14M5 12h14"/>`, del: `<path d="M9 6h11v12H9l-6-6zM12 9.5l5 5M17 9.5l-5 5"/>`};
const svg = n => `<svg viewBox="0 0 24 24" aria-hidden="true">${I[n]}</svg>`, ic = n => `<i>${svg(n)}</i>`;
const head = (ko, en) => `<div class="bar">${en && EN ? `${ko}<small>${en}</small>` : ko}</div>` + btn("back", 719, 58, 73, 42, svg("back"), "back", `aria-label="${t("뒤로", "Back")}"`);
const icon = (a, x, y, n, ko, en) => btn(a, x, y, 180, 120, ic(n) + L(ko, en), "ico");
const gone = (x, y, n = "grid") => `<div class="ico dim" ${at(x, y, 180, 120)}>${ic(n)}</div>`;
const KEYS = {ko: ["ㅂㅈㄷㄱㅅㅛㅕㅑㅐㅔ", "ㅁㄴㅇㄹㅎㅗㅓㅏㅣ", "ㅋㅌㅊㅍㅠㅜㅡ"], abc: ["qwertyuiop", "asdfghjkl", "zxcvbnm"], num: ["1234567890", "'\":;()_&$", ".,?!-/@"]};
/** What to press now, in the order of the car. */
export const SAY = {on: t("위쪽에 시각이 나오면 다 켜진 것입니다.", "The time at the top: it has started."), home: t("전체 메뉴를 누릅니다.", "Press 전체 메뉴 (all menus)."), menu: t("설정을 누릅니다.", "Press 설정 (settings)."), settings: t("시스템 정보를 누릅니다.", "Press 시스템 정보 (system info)."), info: t("왼쪽 목록에서 저장 공간을 누릅니다.", "In the left list, press 저장 공간 (storage)."),
  store: t("내용 칸 왼쪽 아래를 5번 누릅니다.", "Tap the bottom left of the content area 5 times."), store5: t("멈추고, 오른쪽 아래를 1번 누릅니다.", "Stop. Now tap the bottom right once."), agree: t("책임 안내 창입니다. 확인을 누릅니다.", "The responsibility notice. Press 확인 (OK)."), eng: t("맨 아래 줄의 Diagnosis를 누릅니다.", "Press Diagnosis, the bottom row."),
  hub: t("바로가기 버튼을 누릅니다.", "Press Shortcut button."), quick: t("버튼 + 알림을 고르고 저장을 누릅니다.", "Choose Button + notification, then Save."), edge: t("가장자리의 속도계 버튼을 누릅니다.", "Press the speedometer button at the edge.")};
const REACHED = {store: t("저장 공간이 열렸습니다.", "Storage is open."), pass: t("암호 화면이 열렸습니다.", "The password screen is open."), eng: t("엔지니어 모드에 들어왔습니다.", "You are in engineer mode."), diag: t("Factory Test 화면입니다.", "This is the Factory Test screen."),
  sent: t("보냈습니다. 화면은 그대로인 게 정상입니다.", "Sent. The screen not changing is normal."), saved: t("저장됐습니다. 이제 홈에 버튼이 생깁니다.", "Saved. The button now appears on the home screen."), dash: t("계기판이 열립니다.", "The dashboard opens.")};
const LEFT = t("보낸 글자가 남아 있습니다. 지우기 단추로 모두 지웁니다.", "The sent text stays. Delete all of it."), LIST = t("그곳은 목록입니다. 목록 오른쪽, 내용 칸의 왼쪽 아래 끝을 누릅니다.", "That is the list. Tap the bottom left of the content area, to the right of the list.");
const ORDER = ["home", "menu", "settings", "info", "store", "pass", "agree", "eng", "diag"];
export class Unit {
  /** onsay({text, kind: "do"|"bad"|"ok", reached, way}) tells the page what to show; reached: this part of the way is done;
   *  way: the line being sent, which the visitor may have come to without the page's own "next". */
  constructor(host, onsay) {
    this.host = host; this.say = onsay || (() => {}); this.year = thisYear(); this.buf = ""; this.kb = "ko"; this.up = false; this.line = 0; this.wrong = 0;
    const r = this.r = host.attachShadow({mode: "open"}); r.innerHTML = `<style>${CSS}</style><div class="s${EN ? " en" : ""}"></div>`; this.s = r.lastChild;
    host.setAttribute("role", "group"); host.setAttribute("aria-label", t("내비 화면 연습", "Practice on the car's screen"));
    new ResizeObserver(() => { const k = host.clientWidth / 800; if (k) { this.k = k; this.s.style.transform = `scale(${k})`; } }).observe(host);
    this.s.addEventListener("click", e => { const b = e.target.closest("[data-a]"); if (b) this.press(b.dataset.a, b); else if (this.at === "store") this.miss(e); }); this.go("home");
  }
  /** Starts a part of the way (WAYS); what the visitor already reached on this screen stays. still: only to look at (the car has just started). */
  play(way, still = false) {
    this.stopDemo(); this.still = still; const [from, goal, line] = WAYS[way] || ["home", ""], near = {open: ["home", "menu", "settings", "info"], pass: ["pass", "agree"], button: ["hub", "quick"]}[way] || [from];
    if (line !== undefined) { if (this.at !== "diag" || this.line !== line) this.buf = line ? LINES[line - 1] : ""; } this.line = line ?? 0; this.sent = false; if (way === "button" && this.at !== "quick") this.shown = false;
    this.goal = goal; if (near.includes(this.at) && line === undefined) { this.ring(); this.tell(); } else this.go(from);
  }
  reached() { this.tell(REACHED[this.goal], "ok", true); }
  tell(text = this.still && this.at === "home" ? SAY.on : this.at === "pass" ? t(`차 날짜가 ${this.year}년이면 암호는 ${YEARS[this.year]}입니다. 넣고 확인을 누릅니다.`, `If the car's date is ${this.year}, the password is ${YEARS[this.year]}. Enter it and press 확인 (OK).`) : this.at === "diag" ? this.hint() : this.at === "store" && this.left >= 5 ? SAY.store5 : SAY[this.at], kind = "do", reached = false) { this.say({text, kind, reached, at: this.at, way: this.at === "diag" && this.goal === "sent" ? "code" + (this.line + 1) : ""}); }
  /** the thing to press now */
  target() {
    const code = YEARS[this.year], a = {home: "all", menu: "set", settings: "info", info: "store", store: this.left >= 5 ? "R" : "L", pass: this.typed === code ? "ok" : "k" + (code.startsWith(this.typed) ? code[this.typed.length] : "x"), agree: "yes", eng: "e5", diag: this.at === "diag" && this.next(), hub: this.shown ? "" : "quick", quick: this.pickd === 0 ? "save" : "p0", edge: "dash"}[this.at];
    return this.r.querySelector(`[data-a="${CSS_(this.lock ? "lk" : this.pop ? "pop" : a)}"]`); }
  /** still: the car has just started, so the thing to look at is the clock, not a button */
  ring() { for (const b of this.r.querySelectorAll(".t")) b.classList.remove("t"); if (!this.quiet) (this.still && this.at === "home" ? this.r.querySelector(".clock") : this.target())?.classList.add("t"); }
  go(place) {
    clearTimeout(this.timer); const had = this.r.activeElement; this.at = place; this.left = 0; this.pop = this.lock = false; if (place === "pass") this.typed = ""; if (place === "quick") this.pickd = 2; if (place === "eng") { this.buf = ""; this.sent = false; }
    const hit = Math.max(60, Math.min(150, 58 / (this.k || 1)));
    const tabs = cur => [["SW 정보", "Software"], ["메모리 정보", "Memory"], ["저장 공간", "Storage"], ["기본 앱", "Default apps"]].map(([a, b], i) => btn(i === 2 ? "store" : "tab" + i, 0, 103 + i * 74, 186, 73, L(a, b), "tab", i === cur ? 'aria-current="true"' : "")).join("") + `<div style="left:187px;top:103px;width:8px;height:377px;background:#17191b"></div>`;
    const home = () => `<div class="box" ${at(5, 70, 394, 394)}></div><div style="left:36px;top:92px;color:#8f979e;font-size:22px">${t("지도", "Map")}</div><div style="left:172px;top:236px;color:#4fa3ff"><svg viewBox="0 0 24 24" style="width:60px;height:60px" aria-hidden="true">${I.map}</svg></div><div class="box" ${at(406, 70, 389, 262)}></div><div style="left:436px;top:92px;color:#8f979e;font-size:22px">${t("미디어", "Media")}</div><div style="left:466px;top:262px;width:270px;height:5px;background:#30363b"></div>` + `<div class="ico dim" ${at(406, 340, 130, 130)}>${ic("star")}</div>` + btn("all", 536, 340, 130, 130, ic("grid") + L("전체 메뉴", "All menus"), "ico") + btn("my", 666, 340, 130, 130, ic("star") + L("마이 메뉴", "My menu"), "ico");
    const V = {
      home, edge: () => home() + btn("dash", 748, 205, 74, 74, svg("dial"), "edge", `aria-label="${t("계기판 열기", "Open the dashboard")}"`),
      menu: () => head("전체 메뉴", "All menus") + [0, 1, 2, 3, 4, 5, 6].map(i => gone(20 + i % 4 * 194, 134 + (i / 4 | 0) * 164)).join("") + icon("set", 602, 298, "gear", "설정", "Settings"),
      settings: () => head("설정", "Settings") + [["map", "내비게이션", "Navigation"], ["snd", "사운드", "Sound"], ["dev", "기기 연결", "Devices"], ["mic", "음성 인식", "Voice"], ["scr", "화면", "Display"], ["tap", "버튼", "Buttons"]].map(([n, ko, en], i) => icon("no" + i, 26 + i % 4 * 190, 136 + (i / 4 | 0) * 164, n, ko, en)).join("") + icon("info", 406, 300, "info", "시스템 정보", "System info"),
      info: () => head("시스템 정보", "System info") + tabs(0) + ["MODEL", "SW VER.", "FIRMWARE VER.", "NAV APP VER."].map((x, i) => `<div class="lab" style="top:${120 + i * 70}px;color:#aeb5bb">${x}</div><div class="line" style="top:${170 + i * 70}px"></div>`).join("") + btn("update", 372, 418, 246, 50, L("업데이트", "Update"), "upd"),
      store: () => head("시스템 정보", "System info") + tabs(2) + `<div class="lab" style="top:124px">${t("전체 저장 공간", "전체 저장 공간 (total)")}</div><div class="line" style="top:176px"></div><div class="lab" style="top:200px">${t("사용 중인 저장 공간", "사용 중인 저장 공간 (used)")}</div><div class="meter" style="top:248px"><i style="width:44%"></i></div><div class="lab" style="top:296px">${t("음성 메모", "음성 메모 (voice memos)")}</div><div class="meter" style="top:344px"><i style="width:7%"></i></div>`
        + `<button type="button" data-a="L" class="hit l" aria-label="${t("내용 칸 왼쪽 아래 모서리", "Bottom-left corner of the content area")}" style="left:197px;bottom:0;width:${hit}px;height:${hit}px"></button><button type="button" data-a="R" class="hit r" aria-label="${t("내용 칸 오른쪽 아래 모서리", "Bottom-right corner of the content area")}" style="right:0;bottom:0;width:${hit}px;height:${hit}px"></button>`,
      pass: () => head("Input Password") + `<div class="field" aria-live="polite"></div>` + btn("ok", 566, 113, 213, 48, "Verify", "key") + ["1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#"].map((n, i) => btn("k" + n, 13 + i % 3 * 195, 240 + (i / 3 | 0) * 58, 187, 51, n, "key")).join("") + btn("kx", 598, 240, 187, 109, svg("del"), "key", `aria-label="${t("지우기", "Delete")}"`) + btn("ok", 598, 356, 187, 109, L("확인", "OK"), "key go"),
      agree: () => head("Input Password") + `<div class="veil"></div><div class="pop" role="alertdialog" aria-label="${t("책임 안내 창", "Responsibility notice")}"><b>?</b><p>엔지니어링 모드 조작 시 차량이 제대로 작동하지 않을 수 있습니다. 공식 서비스 채널을 통하지 않은 변경에 따른 손상과 피해에 대해 제조사는 책임지지 않습니다.</p>${btn("yes", 8, 208, 323, 54, L("확인", "OK"))}${btn("back", 338, 208, 323, 54, L("취소", "Cancel"))}</div>`,
      eng: () => head("Engineering Mode") + ["All in One Version", "System S/W History", "Version", "USB Copy", "System", "Diagnosis"].map((x, i) => btn("e" + i, 0, 102 + i * 65, 800, 65, x, "row")).join(""),
      diag: () => head("Engineering mode &gt; Diagnosis") + `<div class="ft" style="display:grid;place-items:center">Factory Test</div><div style="left:198px;top:103px;width:1px;height:126px;background:#777d82"></div><div class="send"><span aria-live="polite"></span><button type="button" data-a="send">SEND</button></div><div class="kb"></div><div class="keys"></div>`,
      hub: () => { const c = (x, y, w, h, a, text, cls = "b t2") => btn(a, x, y, w, h, text, cls), row = (x, y, a, name, val, on, cls = "") => btn(a, x, y, 218, 72, `<span>${name}</span><em class="${on ? "y" : ""}">${val}</em>`, "set " + (on ? "on" : "") + cls), off = t("꺼짐", "Off");
        return `<div style="left:0;top:55px;width:800px;height:425px;background:#080808"></div><div style="left:16px;top:73px;font-size:26px;font-weight:700">${t("내 앱", "My Apps")}</div>` + c(414, 68, 110, 38, "x", t("화면 밝기", "Brightness"), "b t2 pill") + c(534, 68, 150, 38, "x", "Language / 언어", "b t2 pill") + c(694, 68, 90, 38, "x", t("닫기", "Close"), "b t2 pill")
          + [t("계기판", "Dashboard"), t("내 앱", "My Apps") + " 1.62", t("바꾼 순정 설정", "Changed settings"), t("USB 디버깅", "USB debugging")].map((x, i) => `<div class="b" style="left:${16 + i * 194}px;top:113px;width:186px;height:40px;padding:9px 10px;font-size:13px;color:#a8a59e">${x}</div>`).join("")
          + c(16, 157, 300, 80, "x", t("계기판", "Dashboard") + `<span>${t("대시보드 열기", "Open the dashboard")}</span>`, "b card") + [t("USB 디버깅", "USB debug"), t("블루투스", "Bluetooth"), t("엔지니어링", "Engineering"), t("USB 업데이트", "USB update"), t("로그 저장", "Save log"), t("강제 재시작", "Restart")].map((x, i) => c(16 + i % 3 * 102.5, i < 3 ? 370 : 424, 95, 46, i === 5 ? "boot" : "x", x, i === 5 ? "b t2 red" : "b t2 fit")).join("") + c(16, 245, 69, 54, "x", svg("grid") + t("기본앱", "Built-in"), "b app") + c(93, 245, 69, 54, "x", svg("plus") + t("목록 편집", "Edit list"), "b app")
          + row(340, 157, "quick", t("바로가기 버튼", "Shortcut button"), this.shown ? t("버튼 + 알림", "Button + notification") : off, this.shown) + row(566, 157, "x", t("계기판에서 숨김", "Hide on the dashboard"), this.shown ? t("끔", "Off") : t("바로가기 버튼 필요", "Turn on Shortcut first")) + row(340, 237, "x", t("☆ 버튼 → 계기판", "☆ button → Dashboard"), off) + row(566, 237, "x", t("계기판에서는 ☆ 원래 기능", "☆ own function"), t("☆ 버튼 → 계기판 필요", "Turn on ☆ first")) + row(340, 317, "x", t("MODE 버튼 → 계기판", "MODE → Dashboard"), off) + row(566, 317, "x", t("MODE 길게 → 내 앱", "Hold MODE → My Apps"), t("MODE 버튼 → 계기판 필요", "Turn on MODE first")) + row(340, 397, "x", t("바꾼 순정 설정", "Changed factory settings"), t("모두 순정 그대로", "None changed"), false, " no") + row(566, 397, "x", t("대시보드 앱 삭제", "Remove the dashboard apps"), "", false, " no del"); },
      quick: () => V.hub() + `<div class="veil"></div><div class="win" role="dialog" aria-label="${t("바로가기 버튼", "Shortcut button")}"><h6>${t("바로가기 버튼", "Shortcut button")}</h6>${[t("버튼 + 알림", "Button + notification"), t("알림만", "Notification only"), t("끄기", "Disable")].map((x, i) => `<button type="button" class="r" role="radio" data-a="p${i}" aria-checked="${i === this.pickd}">${x}</button>`).join("")}<div><button type="button" data-a="cancel">${t("취소", "Cancel")}</button><button type="button" data-a="help">${t("설명", "Help")}</button><button type="button" class="main" data-a="save">${t("저장", "Save")}</button></div></div>`
    };
    this.s.innerHTML = `<div class="clock">12:00</div>${this.quiet ? "" : `<div class="tag" aria-hidden="true">${t("연습", "Practice")}</div>`}` + V[place](); if (place === "diag") this.type(); this.ring(); if (had) this.target()?.focus({preventScroll: true});
    place === this.goal ? this.reached() : this.tell();
  }
  popup(text, sub, a = "pop") { this.s.insertAdjacentHTML("beforeend", `<div class="veil"></div><div class="pop" role="alertdialog" aria-label="${text}"><b>!</b><p>${sub || text}</p>${btn(a, 8, 208, 653, 54, a === "lk" ? t("연습 다시", "Practise again") : "OK")}</div>`); this[a === "lk" ? "lock" : "pop"] = true; this.ring(); }
  redraw() { this.r.querySelector(".field").textContent = "•".repeat(this.typed.length); this.ring(); }
  // ---- Factory Test: a Korean keyboard to begin with; the letters stay after SEND
  /** The key the line needs next. */
  next() { if (this.sent) return this.line < 2 ? "del" : ""; const want = LINES[this.line], buf = this.buf.toUpperCase(); if (buf === want) return "send"; if (!want.startsWith(buf)) return "del"; const c = want[buf.length]; return c === " " ? "sp" : /\d/.test(c) ? this.kb === "num" ? "c" + c : "num" : this.kb !== "abc" ? "lang" : this.up ? "cA" : "shift"; }
  hint() { const n = this.next(), old = this.line && this.buf && LINES[this.line - 1].startsWith(this.buf); return {send: t(`${LINES[this.line]}이 맞으면 SEND를 누릅니다.`, `If it says ${LINES[this.line]}, press SEND.`), del: old ? LEFT : t("글자가 다릅니다. 지우기 단추로 지웁니다.", "That is not the line. Delete it."), sp: t("띄어쓰기를 한 칸 넣습니다.", "Press the space bar once."), num: t("123#을 눌러 숫자 자판으로 바꿉니다.", "Press 123# for the numbers."), lang: this.kb === "num" ? t("한글을 눌러 글자 자판으로 돌아갑니다.", "Press 한글 to go back to the letters.") : t("ABC를 눌러 영어 자판으로 바꿉니다.", "Press ABC for the English letters."), shift: t("화살표를 눌러 대문자로 바꿉니다.", "Press the arrow for capitals."), cA: t("A를 누릅니다.", "Press A.")}[n] || t(`숫자 ${n[1]}${n[1] === "0" ? "(영)" : ""}을 누릅니다.`.replace(/([2459])을/, "$1를"), `Press ${n[1]}${n[1] === "0" ? " (zero)" : ""}.`); }
  type() {
    const f = this.r.querySelector(".send span"), box = this.r.querySelector(".keys"), n = this.kb === "num"; f.textContent = this.buf; box.style.cssText = "left:0;top:0;width:800px;height:480px;pointer-events:none";
    const k = (a, x, y, w, h, html, cls = "k", more = "") => btn(a, x, y, w, h, html, cls, more).replace('style="', 'style="position:absolute;pointer-events:auto;');
    box.innerHTML = KEYS[this.kb].map((r, j) => [...r].map((c, i) => { const s = this.up && this.kb === "abc" ? c.toUpperCase() : c; return k("c" + (s === '"' ? "&quot;" : s), 13 + i * 78, 241 + j * 57, 71, 51, s === "&" ? "&amp;" : s); }).join("")).join("") + k("del", 715, 298, 71, 108, svg("del"), "k f", `aria-label="${t("지우기", "Delete")}"`)
      + k("shift", 13, 414, 71, 51, n ? "2/2" : svg("up"), "k f " + (this.up && !n ? "on" : ""), n ? "" : `aria-label="${t("대문자", "Capitals")}"`) + k("num", 91, 414, 71, 51, "123#", "k f " + (n ? "on" : "")) + k("sp", 169, 414, 305, 51, "⎵", "k f", `aria-label="${t("띄어쓰기", "Space")}"`) + k("lang", 481, 414, 71, 51, this.kb === "ko" ? "ABC" : "한글", "k f") + k("cog", 559, 414, 71, 51, svg("gear"), "k f", `aria-label="${t("자판 설정", "Keyboard settings")}"`) + k("enter", 637, 414, 149, 51, L("확인", "OK"), "k go");
    this.ring();
  }
  key(a) {
    if (a === "send") { if (this.buf.toUpperCase() !== LINES[this.line]) return this.tell(this.buf ? t(`지금 "${this.buf}"입니다. ${LINES[this.line]}과 똑같아야 합니다. 띄어쓰기도 봅니다.`, `It says "${this.buf}". It must be exactly ${LINES[this.line]}, with the space.`) : t("먼저 글자를 넣습니다.", "Type the line first."), "bad"); const again = this.sent; this.goal = "sent"; this.sent = true; this.ring();
      return again ? this.tell(this.line < 2 ? LEFT : t("세 줄을 모두 보냈습니다.", "All three lines are sent."), "ok", true) : this.reached(); }
    if (a === "enter" || a === "cog") return this.tell(t("자판의 확인이 아니라 위쪽의 SEND로 보냅니다.", "Send with SEND at the top, not with this key."), "bad");
    if (this.sent) { this.sent = false; if (this.line < 2) this.line++; }   // any other key after SEND: on to the next line
    if (a === "del") this.buf = this.buf.slice(0, -1); else if (a === "sp") this.add(" "); else if (a === "num") this.kb = this.kb === "num" ? "abc" : "num"; else if (a === "lang") this.kb = this.kb === "ko" ? "abc" : "ko"; else if (a === "shift") { if (this.kb !== "num") this.up = !this.up; } else this.add(a.slice(1));
    const had = this.r.activeElement?.dataset?.a; this.type(); if (had) (this.r.querySelector(`[data-a="${CSS_(had)}"]`) || this.target())?.focus({preventScroll: true}); this.tell();
  }
  add(c) { if (this.buf.length < 12) this.buf += c; }
  miss(e) { const b = this.host.getBoundingClientRect(), x = (e.clientX - b.left) / this.k, y = (e.clientY - b.top) / this.k; if (y > 330 && x < 197) this.tell(LIST, "bad"); }
  press(a) {
    const here = this.at, bad = (ko, en) => this.tell(t(ko, en), "bad");
    if (a === "lk") { this.wrong = 0; return this.go("pass"); } if (a === "pop") { this.pop = false; for (const e of this.s.querySelectorAll(".veil,.pop")) e.remove(); this.typed = ""; this.redraw(); return this.tell(); }
    if (this.lock || this.pop) return;
    if (a === "back") return this.go(here === "diag" ? "eng" : ["agree", "eng", "pass"].includes(here) ? "store" : ORDER[Math.max(0, ORDER.indexOf(here) - 1)]);
    if (here === "diag") return this.key(a);
    if (a === "update") return bad("업데이트는 누르지 않습니다. 내비 소프트웨어 업데이트로 넘어가는 단추입니다.", "Not 업데이트 (update): that starts a head unit software update.");
    if (here === "home" || here === "edge") { if (a === "dash") { return this.reached(); } if (here === "edge") return bad("화면 가장자리의 동그란 속도계 버튼입니다.", "It is the round speedometer button at the edge."); return a === "all" ? this.go("menu") : bad("마이 메뉴가 아니라 전체 메뉴입니다.", "Not My menu: 전체 메뉴 (all menus)."); }
    if (here === "menu") return this.go("settings");
    if (here === "settings") return a === "info" ? this.go("info") : bad("아랫줄의 시스템 정보입니다.", "It is 시스템 정보 (system info), in the bottom row.");
    if (here === "info" || here === "store") {
      if (a === "store") return here === "store" ? this.tell(LIST, "bad") : this.go("store");
      if (a.startsWith("tab")) return a === "tab0" && here === "store" ? this.go("info") : bad("저장 공간을 누릅니다.", "Press 저장 공간 (storage).");
      if (a === "L") return this.count(); if (a === "R") return this.left >= 5 ? this.go("pass") : this.left ? bad(`왼쪽이 아직 ${this.left}번입니다. 5번을 채웁니다.`, `The left side has ${this.left} so far. Make it 5.`) : bad("왼쪽 아래 5번이 먼저입니다.", "First 5 taps at the bottom left.");
    }
    if (here === "pass") {
      if (a === "kx") this.typed = this.typed.slice(0, -1); else if (a[0] === "k") { if (this.typed.length < 6) this.typed += a[1]; }
      else if (a === "ok") { const code = YEARS[this.year]; if (this.typed === code) return this.go("agree"); if (!this.typed) return this.tell(undefined, "bad"); this.wrong++;
        const other = Object.entries(YEARS).find(([y, c]) => c === this.typed && +y !== this.year), n = this.wrong;
        if (n >= 5) { this.popup(t("잠김", "Locked"), t("입력 제한 시간: 60", "입력 제한 시간: 60 (seconds left)"), "lk"); return bad("5번 틀리면 60초 동안 잠깁니다. 다음에는 300초로 늘어납니다. 차에서는 시간이 지날 때까지 기다립니다.", "After 5 wrong tries it locks for 60 seconds, the next time for 300. In the car, wait it out."); }
        this.popup(t(`비밀번호 ${n}회 오류`, `비밀번호 ${n}회 오류 (${n} wrong)`));
        return bad((other ? `${this.typed}은 차 날짜가 ${other[0]}년일 때 씁니다.` : this.typed === "1131" ? "1131은 시계가 --:--일 때 씁니다." : `차 날짜가 ${this.year}년이면 ${code}입니다.`) + ` 5번 틀리면 잠깁니다(지금 ${n}번).`, (other ? `${this.typed} is for a car dated ${other[0]}.` : this.typed === "1131" ? "1131 is for when the clock shows --:--." : `For a car dated ${this.year} it is ${code}.`) + ` It locks after 5 wrong tries (${n} so far).`); }
      this.redraw(); return this.tell();
    }
    if (here === "agree") return this.go("eng");
    if (here === "eng") return a === "e5" ? this.go("diag") : bad("다른 메뉴는 누르지 않습니다. 맨 아래 줄의 Diagnosis입니다.", "Leave the other menus alone. It is Diagnosis, the bottom row.");
    if (here === "hub") return a === "quick" ? this.go("quick") : a === "boot" ? bad("강제 재시작은 누르지 않습니다.", "Not Restart.") : bad("오른쪽 첫 칸의 바로가기 버튼입니다.", "It is Shortcut button, the first box on the right.");
    if (here === "quick") {
      if (a[0] === "p") { this.pickd = +a[1]; for (const [i, b] of this.r.querySelectorAll(".r").entries()) b.setAttribute("aria-checked", i === this.pickd); this.ring(); return this.pickd ? bad("버튼 + 알림을 골라야 홈 화면에 버튼이 생깁니다.", "Only Button + notification puts a button on the home screen.") : this.tell(t("저장을 누릅니다.", "Press Save.")); }
      if (a === "save") { if (this.pickd) return bad("먼저 버튼 + 알림을 고릅니다.", "Choose Button + notification first."); this.shown = true; this.go("hub"); return this.goal === "saved" && this.reached(); }
      if (a === "help") return this.tell(t("짧게 누르면 계기판, 길게 누르면 내 앱이 열리는 작은 버튼입니다.", "A small button: a short press opens the dashboard, a long press My Apps."));
      return this.go("hub");
    }
  }
  /** The real screen starts a 3-second count at the first press; 10 presses and more open other hidden functions. */
  count() {
    if (!this.left) { this.s.insertAdjacentHTML("beforeend", '<div class="sec go"></div>'); clearTimeout(this.timer); this.timer = setTimeout(() => { const n = this.left; this.left = 0; this.clean(); this.ring(); this.tell(n < 5 ? t(`3초 안에 5번이어야 합니다(${n}번). 다시 왼쪽부터 이어서 누릅니다.`, `It has to be 5 within 3 seconds (${n} so far). Start again at the left.`) : t("3초가 지나 다시 셉니다. 5번 누르고 바로 오른쪽 아래를 누릅니다.", "3 seconds are over, so it counts again. 5 taps, then straight to the bottom right."), "bad"); }, 3000); }
    this.left++; this.s.querySelector(".n")?.remove(); this.s.insertAdjacentHTML("beforeend", `<div class="n" style="left:197px">${this.left}</div>`);
    if (this.left >= 10) { clearTimeout(this.timer); this.left = 0; this.clean(); this.ring(); return this.tell(t("멈추세요. 10번부터는 강제 업데이트 같은 다른 숨은 기능이 열립니다. 차에서 다른 창이 뜨면 아무것도 고르지 말고 뒤로 나옵니다.", "Stop. From 10 taps on, other hidden functions open, such as the forced update. If another window opens in the car, choose nothing and go back."), "bad"); }
    this.ring(); this.tell(this.left < 5 ? t(`왼쪽 아래 ${this.left}번. ${5 - this.left}번 더 누릅니다.`, `Bottom left ${this.left}. ${5 - this.left} more.`) : this.left === 5 ? SAY.store5 : t(`${this.left}번입니다. 더 누르지 말고 오른쪽 아래를 1번 누릅니다.`, `That is ${this.left}. No more: tap the bottom right once.`), this.left > 5 ? "bad" : "do");
  }
  clean() { for (const e of this.s.querySelectorAll(".n,.sec")) e.remove(); }
  stopDemo() { this.run = 0; this.dot?.remove(); this.dot = null; }
  /** Shows this part of the way once; any press of the visitor's own ends it. */
  async demo(way) {
    const [from, goal, line] = WAYS[way]; this.at = ""; this.shown = false; if (line !== undefined) this.buf = "", this.kb = "ko", this.up = false; this.play(way); const run = this.run = Date.now(), wait = ms => new Promise(r => setTimeout(r, ms)); this.wrong = 0; let over = false; const say = this.say; this.say = s => { over ||= s.reached; say(s); };
    const mark = (x, y) => { if (!this.dot?.isConnected) { this.dot = document.createElement("div"); this.dot.className = "dot"; this.s.append(this.dot); } this.dot.style.left = x + "px"; this.dot.style.top = y + "px"; };
    let px = 400, py = 300; const own = e => { if (e.isTrusted) this.stopDemo(); }; this.s.addEventListener("pointerdown", own);
    while (this.run === run && !over) { const g = this.target(); if (!g) break; const b = g.getBoundingClientRect(), h = this.host.getBoundingClientRect(), k = h.width / 800, hit = g.classList.contains("hit"); const x = hit ? (g.dataset.a === "L" ? 227 : 770) : (b.left + b.width / 2 - h.left) / k, y = hit ? 450 : (b.top + b.height / 2 - h.top) / k, far = Math.hypot(x - px, y - py) > 20;
      if (far) { mark(px, py); await wait(30); mark(x, y); await wait(470); } px = x; py = y; if (this.run !== run) break; mark(x, y); this.dot.classList.add("d"); await wait(110); this.dot?.classList.remove("d"); if (this.run !== run) break; this.press(g.dataset.a); await wait(far ? 330 : 150); }
    this.s.removeEventListener("pointerdown", own); this.say = say; if (this.run === run) this.stopDemo();
  }
}
/** For [data-a="…"]: some keys are quotes and slashes. */
const CSS_ = s => String(s || "-").replace(/["\\]/g, "\\$&");
