// 처음 쓰는 법(#first): 그림을 한 장씩 보이고 표시된 곳(.hot · .pick · .win · .act)을 실제 앱처럼 누르거나, 길게 누르거나, 끌면 다음 장.
// 글과 그림은 모두 HTML에 있다. 이 파일이 없으면 전부 순서대로 보인다. 소리 없음.
(() => {
  const root = document.getElementById('first'); if (!root) return;
  const ko = document.documentElement.lang !== 'en';
  const T = ko ? { miss: '표시된 곳을 눌러 보세요', hold: '조금 더 길게 누르세요', drag: '창을 끌어 보세요. 키보드는 화살표', again: '처음부터', done: '끝까지 했습니다', nextTopic: n => `다음: ${n}` }
    : { miss: 'Press the marked place', hold: 'Hold it a little longer', drag: 'Drag the window. Keyboard: arrow keys', again: 'Start over', done: 'Done', nextTopic: n => `Next: ${n}` };
  const topics = [...root.querySelectorAll('.topic')], el = (t, p) => Object.assign(document.createElement(t), p);
  root.classList.add('js');
  const tabs = topics.map((t, i) => el('button', { type: 'button', textContent: `${i + 1}. ${t.querySelector('h3').textContent}`, onclick: () => open(i) }));
  const row = el('div', { className: 'tabs' }); row.append(...tabs); topics[0].before(row);
  const open = i => { topics.forEach((t, k) => t.classList.toggle('off', k !== i)); tabs.forEach((b, k) => { b.setAttribute('aria-pressed', k === i); b.setAttribute('aria-selected', k === i); }); };
  topics.forEach((topic, ti) => {
    const box = topic.querySelector('.try'), figs = [...box.querySelectorAll('figure')]; let at = 0;
    const count = el('b'), say = el('span'), again = el('button', { type: 'button', textContent: T.again, onclick: () => show(0, true) }), bar = el('div', { className: 'trybar' });
    say.setAttribute('role', 'status'); bar.append(count, again);
    if (topics[ti + 1]) bar.append(el('button', { type: 'button', textContent: T.nextTopic(topics[ti + 1].querySelector('h3').textContent), onclick: () => { open(ti + 1); tabs[ti + 1].focus(); } }));
    bar.append(say); box.append(bar);
    const target = f => f.querySelector('button.hot,button.pick,button.win,button.act');
    const show = (i, focus) => {
      at = i; figs.forEach((f, k) => f.classList.toggle('now', k === i)); count.textContent = `${i + 1} / ${figs.length}`;
      const last = i === figs.length - 1; again.disabled = i === 0;
      say.textContent = last ? T.done : ''; if (last) tabs[ti].classList.add('ok3');
      if (focus) (target(figs[i]) || again).focus({ preventScroll: true });
    };
    const next = () => show(at + 1, true);
    figs.forEach((f, i) => {
      const old = f.querySelector('.hot,.pick,.win,.act'); if (!old || i === figs.length - 1) return;
      const b = el('button', { type: 'button', className: old.className }); b.style.cssText = old.style.cssText;
      if (old.tagName === 'IMG') { const im = old.cloneNode(); im.removeAttribute('class'); im.removeAttribute('style'); b.append(im); } else b.innerHTML = old.innerHTML;
      if (old.title) b.setAttribute('aria-label', old.title); old.replaceWith(b);
      const kind = old.dataset.do || 'tap';
      if (kind === 'tap') b.onclick = next;
      if (kind === 'hold') {   // 앱과 같이 0.6초
        let t = 0; const stop = () => { if (!t) return; clearTimeout(t); t = 0; b.classList.remove('holding'); say.textContent = T.hold; };
        const start = () => { if (t) return; b.classList.add('holding'); t = setTimeout(() => { t = 0; b.classList.remove('holding'); next(); }, 600); };
        b.onpointerdown = e => { if (!e.button) start(); }; b.onpointerup = b.onpointerleave = b.onpointercancel = b.onblur = stop;
        b.onkeydown = e => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); start(); } }; b.onkeyup = stop; b.oncontextmenu = e => e.preventDefault();
        b.style.touchAction = 'manipulation';
      }
      if (kind === 'drag') {
        const home = [parseFloat(getComputedStyle(b).getPropertyValue('--x')), parseFloat(getComputedStyle(b).getPropertyValue('--y'))]; let p = home.slice(), d = null;
        const put = (x, y) => { p = [Math.max(0, Math.min(69, x)), Math.max(0, Math.min(73, y))]; b.style.left = p[0] + '%'; b.style.top = p[1] + '%'; }, far = () => Math.abs(p[0] - home[0]) + Math.abs(p[1] - home[1]) > 8;
        const end = () => { const w = figs[i + 1].querySelector('.win'); if (w) { w.style.left = b.style.left; w.style.top = b.style.top; } next(); put(...home); };
        b.onpointerdown = e => { d = [e.clientX, e.clientY, ...p]; b.setPointerCapture(e.pointerId); };
        b.onpointermove = e => { if (!d) return; const r = b.parentNode.getBoundingClientRect(); put(d[2] + (e.clientX - d[0]) / r.width * 100, d[3] + (e.clientY - d[1]) / r.height * 100); };
        b.onpointerup = () => { if (!d) return; d = null; if (far()) end(); else { put(...home); say.textContent = T.drag; } }; b.onpointercancel = () => { d = null; put(...home); };
        b.onkeydown = e => { const v = { ArrowLeft: [-5, 0], ArrowRight: [5, 0], ArrowUp: [0, -5], ArrowDown: [0, 5] }[e.key]; if (v) { e.preventDefault(); put(p[0] + v[0], p[1] + v[1]); if (far()) end(); } };
        b.ondragstart = e => e.preventDefault();
      }
      f.querySelector('.pic').addEventListener('click', e => { if (b.contains(e.target)) return; say.textContent = kind === 'drag' ? T.drag : T.miss; f.classList.remove('miss'); void f.offsetWidth; f.classList.add('miss'); });
    });
    show(0);
  });
  open(0);
})();
