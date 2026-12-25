// A report's answer by its number (shared Report.java, scripts/answer.py): the number stays out of the address, only a well-formed one
// is asked for, only under ./answers/, and what comes is put in as text.
{ const form = document.getElementById("ask"), said = document.getElementById("said"), EN = document.documentElement.lang === "en", t = (ko, en) => EN ? en : ko;
  let turn = 0;
  form.addEventListener("submit", async e => {
    e.preventDefault();
    const mine = ++turn, say = s => { if (mine === turn) said.textContent = s; };
    const no = form.elements[0].value.toUpperCase().replace(/[\s\-–—]/g, "").replace(/^(.{4})/, "$1-");
    if (!/^[2-9A-HJKMNP-Z]{4}-[2-9A-HJKMNP-Z]{4}$/.test(no)) return say(t("번호를 다시 확인해 주세요. 예: ABCD-2345", "Check the number. It looks like ABCD-2345"));
    say(t("찾는 중", "Looking"));
    try {
      const r = await fetch(`./answers/${no}.txt`, {cache: "no-store"});
      if (r.status === 404) return say(t("아직 답이 없습니다", "No answer yet"));
      if (!r.ok) throw r;
      const m = /^(\d{4}-\d\d-\d\d)\n([^]+)$/.exec((await r.text()).replace(/\r\n/g, "\n"));
      if (!m) return say(t("아직 답이 없습니다", "No answer yet"));
      const [ko, en] = m[2].split("\n--- en ---\n");
      say(`${m[1]}\n\n${(EN && en || ko).trim()}`);
    } catch { say(t("불러오지 못했습니다. 인터넷 연결을 확인해 주세요.", "Could not load it. Check the internet connection.")); }
  });
}
