// 설치 안내 페이지 조작(한국어·English 공용). 설치 내용은 모두 HTML에 있고 여기서는 고르기 · 진행 표시 · 3D 그림만 다룬다.
(() => {
  const ko = document.documentElement.lang !== 'en', $ = (s, r = document) => r.querySelector(s), $$ = (s, r = document) => [...r.querySelectorAll(s)];
  const el = (tag, props = {}, ...kids) => { const e = Object.assign(document.createElement(tag), props); for (const k in props) if (/^(aria|data)-|^(role|for)$/.test(k)) e.setAttribute(k, props[k]); e.append(...kids); return e; };
  const T = ko ? {
    env: '내 기기', usbc: '노트북에 작은 USB-C 구멍만 있음', envName: { win: 'Windows', phone: '안드로이드 폰', mac: '맥', linux: '리눅스' },
    copied: s => `"${s}" 복사됨. 차 화면에는 직접 입력합니다.`, nocopy: '이 브라우저는 복사가 안 됩니다. 보이는 그대로 입력하세요.', sent: '보냄',
    next: '다음', nextBar: '다음', done: '설치 끝', zoomIn: '확대', zoomOut: '축소', reset: '처음 모습', load: '3D로 보기', hint: '좌우로 끌면 돌아갑니다. 키보드는 ← →, 확대 + −',
    tryIt: '그림에서 연습', tryLeft: n => `왼쪽 아래 ${n} / 5`, tryRight: '이제 오른쪽 아래 1번', tryOk: '맞습니다. 차에서는 암호 창이 뜹니다. 2026년은 0567', tryMore: '5번에서 멈추고 오른쪽 아래 1번. 다시', tryEarly: '왼쪽 아래 5번이 먼저. 다시', tryWrong: '목록 말고 내용 칸의 왼쪽 아래', tryLate: '3초 지남. 다시', left: '왼쪽 아래', right: '오른쪽 아래',
    lab: { ok: 'A–A 이 케이블', no: 'C–C 안 됨', ad: (p) => p ? 'OTG 젠더' : '변환 젠더', port: '차 USB 단자 →', dev: p => p ? '폰' : '노트북' },
    scr: { carScreen: '차 화면', phoneApp: 'i30 PD 설치', install: '설치', done: '완료' },
    cable: { all: ['둘 비교', '양쪽 다 넓적한 USB-A여야 합니다.'], a: ['USB-A 끝', '넓적한 네모. 안에 흰 플라스틱과 금색 접점 4개.'], c: ['USB-C 끝', '작은 타원형. 이 케이블은 차를 못 알아봅니다.'], ad: ['젠더', 'USB-C 쪽은 기기에, 넓적한 구멍에는 케이블을.'] },
    connect: { start: ['연결 전', '단계를 누르면 꽂는 자리를 보여 줍니다.'], car: ['차에 꽂기', '차의 USB 단자, 평소 폰을 꽂는 곳. 옆의 둥근 AUX 구멍이 아닙니다.'], ad: p => p ? ['폰에 젠더', 'OTG 젠더의 USB-C 쪽을 폰에.'] : ['노트북에 젠더', '변환 젠더의 USB-C 쪽을 노트북에. 아직 해 보지 않은 방법.'], dev: (p, a) => a ? ['젠더에 케이블', '넓적한 USB-A 끝을 젠더에.'] : ['노트북에 꽂기', '케이블의 다른 쪽 끝을 노트북에.'], all: p => ['다 이어짐', p ? '차 화면에 창이 뜨면 [항상 허용].' : '이제 설치기에서 [설치].'] },
    finish: { in: ['꽂힌 상태', '설치가 끝나면 차 화면에 \'내 앱\'이 열려 있습니다.'], out: ['케이블 빼기', '빼도 계기판은 그대로 나옵니다.'] },
    stick: { out: ['꽂기 전', 'USB 메모리도 차의 USB 단자에 꽂습니다.'], in: ['꽂기', '차 화면에서 [설치] → [지금 설치].'] }
  } : {
    env: 'My device', usbc: 'My laptop only has small USB-C ports', envName: { win: 'Windows', phone: 'Android phone', mac: 'Mac', linux: 'Linux' },
    copied: s => `"${s}" copied. On the car screen you type it in.`, nocopy: "This browser can't copy. Type it exactly as shown.", sent: 'Sent',
    next: 'Next', nextBar: 'Next', done: 'All done', zoomIn: 'Zoom in', zoomOut: 'Zoom out', reset: 'Reset view', load: 'View in 3D', hint: 'Drag sideways to turn. Keyboard: ← →, zoom + −',
    tryIt: 'Practise on the picture', tryLeft: n => `Bottom left ${n} / 5`, tryRight: 'Now bottom right, once', tryOk: 'Correct. In the car a password box opens. For 2026: 0567', tryMore: 'Stop at 5, then bottom right once. Again', tryEarly: 'Bottom left 5 times first. Again', tryWrong: 'Not the list: bottom left of the content area', tryLate: '3 seconds passed. Again', left: 'Bottom left', right: 'Bottom right',
    lab: { ok: 'A–A this cable', no: 'C–C no', ad: p => p ? 'OTG adapter' : 'Adapter', port: 'Car USB port →', dev: p => p ? 'Phone' : 'Laptop' },
    scr: { carScreen: 'Car screen', phoneApp: 'i30 PD', install: '설치', done: '완료' },
    cable: { all: ['Compare', 'Both ends must be the wide USB-A.'], a: ['USB-A end', 'Wide rectangle: white plastic and 4 gold contacts inside.'], c: ['USB-C end', "Small oval. With this cable the car isn't detected."], ad: ['Adapter', 'USB-C side into the device, cable into the wide opening.'] },
    connect: { start: ['Before', 'Press a step to see where it plugs in.'], car: ['Into the car', "The car's USB port, where your phone usually goes. Not the round AUX hole next to it."], ad: p => p ? ['Adapter to phone', 'USB-C side of the OTG adapter into the phone.'] : ['Adapter to laptop', 'USB-C side of the adapter into the laptop. Not tried yet.'], dev: (p, a) => a ? ['Cable to adapter', 'Wide USB-A end into the adapter.'] : ['Into the laptop', 'The other end of the cable into the laptop.'], all: p => ['All connected', p ? 'If the car screen asks, choose always allow.' : 'Now press [설치] (Install) in the installer.'] },
    finish: { in: ['Plugged in', "When it's done, '내 앱' (My Apps) is open on the car screen."], out: ['Unplug', 'The dashboard keeps working without the cable.'] },
    stick: { out: ['Before', "The USB stick goes into the car's USB port too."], in: ['Plug in', 'On the car screen: [설치] → [지금 설치].'] }
  };
  const read = (k, d) => { try { return JSON.parse(localStorage.getItem(k)) ?? d; } catch { return d; } }, save = (k, v) => { try { localStorage.setItem(k, JSON.stringify(v)); } catch {} };

  // ---- 진행 표시 ----
  const KEY = 'i30-install-done', done = read(KEY, {}) || {}, boxes = $$('[data-done]'), steps = boxes.map(b => b.dataset.done), stages = [];
  const title = id => $('h2', $('#' + id)).firstChild.textContent.trim();
  const prog = el('progress', { max: steps.length, 'aria-hidden': 'true' }), count = el('b'), goNext = el('a'), bar = el('nav', { className: 'bar', 'aria-label': ko ? '설치 진행' : 'Install progress' }, prog, count, goNext); document.body.append(bar);
  const paint = () => {
    for (const li of $$('#route li')) li.classList.toggle('done', !!done[li.dataset.step]);
    const n = steps.filter(s => done[s]).length, next = steps.find(s => !done[s]);
    prog.value = n; count.textContent = `${n} / ${steps.length}`; goNext.href = '#' + (next || 's5'); goNext.textContent = next ? `${T.nextBar}: ${title(next)}` : T.done;
    for (const s of stages) s.refresh();
  };
  boxes.forEach((b, i) => {
    b.checked = !!done[b.dataset.done]; b.addEventListener('change', () => { done[b.dataset.done] = b.checked; save(KEY, done); paint(); });
    const lab = b.closest('label'), row = el('div', { className: 'nextrow' }); lab.replaceWith(row); row.append(lab); if (steps[i + 1]) row.append(el('a', { className: 'go2', href: '#' + steps[i + 1], textContent: `${T.next}: ${title(steps[i + 1])} →` }));
  });
  if ('IntersectionObserver' in window) {
    const seen = new Set(), io = new IntersectionObserver(es => { for (const e of es) e.isIntersecting ? seen.add(e.target) : seen.delete(e.target); const on = seen.size > 0; bar.classList.toggle('show', on); document.body.classList.toggle('hasbar', on); }, { rootMargin: '0px 0px -30% 0px' });
    for (const id of [...steps, 'help']) io.observe($('#' + id));
  }

  // ---- 내 기기 ----
  const ua = navigator.userAgent, guess = /Android/i.test(ua) ? 'phone' : /Mac OS X/.test(ua) && !/iPhone|iPad/.test(ua) ? 'mac' : /Linux/.test(ua) && !/CrOS/.test(ua) ? 'linux' : 'win';
  const state = { env: T.envName[read('i30-install-env')] ? read('i30-install-env') : guess, usbc: read('i30-install-usbc', false) === true };
  const tabs = $$('[role=tab]'), dl = $('#dl'), envBtns = Object.keys(T.envName).map(k => el('button', { type: 'button', textContent: T.envName[k], onclick: () => pick(k) }));
  const usbcBox = () => { const i = el('input', { type: 'checkbox', className: 'usbcIn', onchange: () => { state.usbc = i.checked; save('i30-install-usbc', state.usbc); show(); } }); return el('label', { className: 'usbc', 'data-env': 'win mac linux' }, i, T.usbc); };
  $('#route').before(el('fieldset', { className: 'envbox' }, el('legend', { textContent: T.env }), el('div', { className: 'row' }, ...envBtns, usbcBox())));
  $('.tabs').after(usbcBox());
  const show = () => {
    for (const t of tabs) { const on = t.id === 't-' + state.env; t.setAttribute('aria-selected', on); t.tabIndex = on ? 0 : -1; $('#' + t.getAttribute('aria-controls')).hidden = !on; }
    envBtns.forEach((b, i) => b.setAttribute('aria-pressed', Object.keys(T.envName)[i] === state.env));
    for (const e of $$('[data-env]')) e.classList.toggle('off', !e.dataset.env.split(' ').includes(state.env));
    for (const i of $$('.usbcIn')) i.checked = state.usbc;
    for (const a of $$('[data-os]', dl)) a.classList.toggle('main', a.dataset.os === state.env); dl.prepend($(`[data-os="${state.env}"]`, dl));
    for (const s of stages) s.refresh();
  };
  const pick = k => { state.env = k; save('i30-install-env', k); show(); };
  tabs.forEach((t, i) => { t.addEventListener('click', () => pick(t.id.slice(2))); t.addEventListener('keydown', e => { const d = { ArrowRight: 1, ArrowLeft: -1 }[e.key]; if (!d) return; e.preventDefault(); const n = tabs[(i + d + tabs.length) % tabs.length]; pick(n.id.slice(2)); n.focus(); }); });

  // ---- 세 줄 복사 · 보냄 표시 ----
  const msg = $('#copied');
  for (const c of $$('#codes .code')) { const b = el('button', { type: 'button', textContent: T.sent, 'aria-pressed': 'false', onclick: () => b.setAttribute('aria-pressed', b.getAttribute('aria-pressed') !== 'true') }); c.append(b); }
  $('#codes').addEventListener('click', async e => {
    const b = e.target.closest('[data-copy]'); if (!b) return;
    try { await navigator.clipboard.writeText(b.dataset.copy); msg.textContent = T.copied(b.dataset.copy); } catch { msg.textContent = T.nocopy; }
  });

  // ---- 엔지니어 모드 누르기 연습 ----
  {
    const svg = $('#s1 svg'), out = el('span', { role: 'status', textContent: T.tryIt }); let n = 0, t0 = 0;
    const hit = where => {
      const now = Date.now(); if (n && now - t0 > 3000) { n = 0; out.textContent = T.tryLate; return; }
      if (where === 'list') { out.textContent = T.tryWrong; return; }
      if (where === 'L') { if (!n) t0 = now; n++; out.textContent = n > 5 ? T.tryMore : n === 5 ? T.tryRight : T.tryLeft(n); if (n > 5) n = 0; return; }
      out.textContent = n === 5 ? T.tryOk : T.tryEarly; n = 0;
    };
    svg.classList.add('tap'); svg.addEventListener('click', e => {
      const r = svg.getBoundingClientRect(), x = (e.clientX - r.left) / r.width * 640, y = (e.clientY - r.top) / r.height * 380;
      if (y < 285) return; x < 170 ? hit('list') : x < 262 ? hit('L') : x > 545 && hit('R');
    });
    svg.parentNode.insertBefore(el('div', { className: 'trybox' }, el('button', { type: 'button', textContent: T.left, onclick: () => hit('L') }), el('button', { type: 'button', textContent: T.right, onclick: () => hit('R') }), out), svg.nextSibling);
  }

  // ---- 3D 그림: 화면에 가까워질 때만 받고, 보일 때만 그린다. 안 되면 그림(img)이 그대로 남는다 ----
  const base = document.currentScript.src.replace(/[^/]*$/, ''), still = matchMedia('(prefers-reduced-motion: reduce)');
  let lib = null; const getLib = () => lib ||= new Promise((ok, no) => { if (window.I30Guide3D) return ok(window.I30Guide3D); const s = el('script', { src: base + 'guide3d.js', onload: () => ok(window.I30Guide3D), onerror: no }); document.head.append(s); });
  const phone = () => state.env === 'phone', uses = () => phone() || state.usbc;
  const seq = { cable: () => uses() ? ['all', 'a', 'c', 'ad'] : ['all', 'a', 'c'], connect: () => phone() ? ['ad', 'dev', 'car', 'all'] : state.usbc ? ['car', 'ad', 'dev', 'all'] : ['car', 'dev', 'all'], finish: () => ['in', 'out'], stick: () => ['out', 'in'] };
  for (const fig of $$('.stage')) {
    const kind = fig.dataset.kind, view = $('.view', fig), img = $('img', view), cap = $('figcaption', fig), note = cap.textContent, st = { step: kind === 'connect' ? 'start' : seq[kind]()[0] };
    const text = k => { const v = T[kind][k]; return typeof v === 'function' ? v(phone(), uses()) : v; };
    const me = { api: null, refresh() {
      if (img.dataset.phone) { const p = phone() ? img.dataset.phone : img.dataset.laptop; if (img.getAttribute('src') !== p) img.src = p; }
      if (!me.api) return; const list = seq[kind](); if (st.step !== 'start' && !list.includes(st.step)) st.step = kind === 'connect' ? 'start' : list[0];
      Object.assign(st, state, { adapter: uses(), done: !!done.s3 }); labels(); draw(); me.api.update(still.matches);
    } }; stages.push(me);
    const labs = {}, labels = () => { for (const k in labs) { const v = T.lab[k]; labs[k].textContent = typeof v === 'function' ? v(phone()) : v; } };
    const ctl = el('div', { className: 'ctl', role: 'group', 'aria-label': ko ? '그림 단계' : 'Picture steps' });
    const draw = () => {
      const list = seq[kind](), focus = ctl.contains(document.activeElement) ? document.activeElement.dataset.k : null, num = kind === 'connect';
      ctl.replaceChildren(...list.map((k, i) => el('button', { type: 'button', 'data-k': k, textContent: (num ? `${i + 1}. ` : '') + text(k)[0], 'aria-pressed': String(st.step === k), onclick: () => { st.step = k; me.refresh(); } })));
      if (focus) $(`[data-k="${focus}"]`, ctl)?.focus();
      cap.textContent = text(st.step)[1]; canvas.setAttribute('aria-label', `${img.alt} ${text(st.step)[0]}. ${text(st.step)[1]}`);
    };
    const canvas = el('canvas', { tabIndex: 0, role: 'img', title: T.hint });
    const off = () => { me.api?.show(false); me.api = null; fig.classList.remove('on'); canvas.remove(); ctl.remove(); tools.remove(); for (const k in labs) labs[k].remove(); cap.textContent = note; };
    const tools = el('div', { className: 'tools' }, ...[['−', T.zoomOut, a => a.zoom(1.25)], ['+', T.zoomIn, a => a.zoom(.8)], ['↺', T.reset, a => a.reset()]].map(([s, n, f]) => el('button', { type: 'button', textContent: s, 'aria-label': n, title: n, onclick: () => me.api && f(me.api) })));
    const start = async () => {
      if (me.started) return; me.started = true;
      try {
        const L = await getLib(); view.append(canvas); cap.setAttribute('aria-live', 'polite');
        Object.assign(st, state, { adapter: uses(), done: !!done.s3 });
        me.api = L.mount(kind, canvas, { state: st, text: T.scr, seq: () => seq[kind](), img: { ...fig.dataset }, onlost: off, label: k => { labs[k] = el('span', { className: 'lab' + ({ ok: ' ok3', no: ' no3' }[k] || ''), 'aria-hidden': 'true' }); view.append(labs[k]); return labs[k]; } });
        labels(); view.after(ctl); view.append(tools); draw(); fig.classList.add('on'); me.api.update(true); me.api.show(!!me.vis); fig.stage3d = me.api;
        let p = null;
        canvas.addEventListener('pointerdown', e => { p = [e.clientX, e.clientY]; canvas.setPointerCapture(e.pointerId); });
        canvas.addEventListener('pointermove', e => { if (!p) return; me.api?.turn((p[0] - e.clientX) * .008, e.pointerType === 'mouse' ? (e.clientY - p[1]) * .006 : 0); p = [e.clientX, e.clientY]; });
        for (const n of ['pointerup', 'pointercancel']) canvas.addEventListener(n, () => p = null);
        canvas.addEventListener('keydown', e => { const f = { ArrowLeft: a => a.turn(.2, 0), ArrowRight: a => a.turn(-.2, 0), '+': a => a.zoom(.8), '=': a => a.zoom(.8), '-': a => a.zoom(1.25), 0: a => a.reset() }[e.key]; if (f && me.api && !e.ctrlKey && !e.metaKey) { e.preventDefault(); f(me.api); } });
        new ResizeObserver(() => me.api?.wake()).observe(view);
      } catch (e) { off(); }
    };
    if (!('IntersectionObserver' in window)) continue;
    const auto = !navigator.connection?.saveData; let b = null;
    if (!auto) view.append(b = el('button', { type: 'button', className: 'load', textContent: T.load, onclick: () => { b.remove(); start(); } }));
    new IntersectionObserver(es => { const e = es[es.length - 1]; me.vis = e.isIntersecting; me.api?.show(me.vis); if (me.vis && auto) start(); }, { rootMargin: '150px' }).observe(view);
  }
  show(); paint();
})();
