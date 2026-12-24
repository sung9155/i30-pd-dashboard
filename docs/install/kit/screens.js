// The app's screens for the tour: its own names (v1.36.0), what is on them, and the looks a tap goes through (at: the app's own numbers for them, where they are not 0, 1, 2 ...).
import {EN, t} from "./lang.js";
const S = (n, ko, en, about, aboutEn, looks, x) => ({n, name: t(ko, en), about: t(about, aboutEn), looks: looks?.map(l => t(...l)), ...x});
export const SCREENS = [
  S(8, "클래식", "Classic", "계단 모양 RPM과 큰 단수", "Stepped rpm and a big gear", [["기본", "Default"], ["순정", "Stock"], ["입체", "3D"], ["디지털", "Digital"]]),
  S(5, "레이스", "Race", "변속 표시와 스티어링", "Shift lights and steering"),
  S(25, "RPM", "RPM", "큰 원형 RPM과 다운시프트 목표", "A big dial with downshift targets", [["기본", "Default"], ["미니멀 링", "Minimal ring"], ["레이스 바", "Race bar"], ["N 퍼포먼스", "N performance"], ["글래스", "Glass"]]),
  S(40, "트리플 게이지", "Triple Gauge", "바늘 세 개와 최고값", "Three needles and their peaks"),
  S(26, "아날로그", "Analog", "원형 바늘 계기판", "Round needle dials", [["클래식", "Classic"], ["디지털", "Digital"], ["미니멀", "Minimal"], ["아크", "Arc"], ["레이스", "Race"]]),
  S(39, "N앰프", "N Amp", "스펙트럼, 다음 곡, 차량 값", "Spectrum, next tracks and car values", [["기본", "Default"], ["세 칸 앰프", "Three-panel amp"], ["와이드 데크", "Wide deck"], ["둥근 라디오", "Round radio"], ["영상 재생기", "Video player"], ["시네마", "Cinema"]]),
  S(20, "카세트", "Cassette", "돌아가는 테이프와 음량 바늘", "A turning tape and level needles", [["음량", "Sound level"], ["페달과 부스트", "Pedal and boost"]]),
  S(11, "택시", "Taxi", "지역 요금표로 도는 미터기", "A meter with Korean regional fares", [["기본", "Default"], ["Pro-1", "Pro-1"]]),
  S(15, "아케이드", "Arcade", "핸들을 따라 휘는 8비트 길", "An 8-bit road bending as you steer"),
  S(6, "기록", "Records", "제로백과 구간 가속", "0 to 100 and rolling runs"),
  S(32, "레트로 9종", "Retro 9", "옛 디지털 계기판 아홉 가지", "Nine old digital clusters", [["트윈 포드", "Twin pods"], ["그린 아크", "Green arcs"], ["곡선 타코", "Curved tach"], ["LED 매트릭스", "LED matrix"], ["레인보우", "Rainbow"], ["원근 도로", "Perspective road"], ["앰버 트리플", "Amber triple"], ["트윈 서클", "Twin circles"], ["VFD", "VFD"]]),
  S(4, "퍼포먼스", "Perf", "속도, 단수, G를 한 장에", "Speed, gear and G in one place"),
  S(23, "람다", "Lambda", "Λ 모양 RPM과 속도, 레브 매칭", "Λ-shaped rpm, speed, rev matching", [["기본", "Default"], ["원형", "Dial"], ["막대", "Bar"]]),
  S(38, "부스트", "Boost", "부스트 바늘과 그래프", "Boost needle and graph", [["큰 바늘", "Big dial"], ["레이싱 링", "Race ring"], ["큰 반원", "Wide arc"], ["LED 막대", "LED bar"], ["디지털", "Digital"], ["부스트·RPM", "Boost·RPM"]], {at: [0, 2, 6, 8, 10, 1]}),
  S(3, "F1", "F1", "큰 단수와 변속등", "A big gear and shift lights"),
  S(37, "N 에이펙스", "N Apex", "코너, 엔진, 타이어", "Corner, engine and tyres", [["코너", "Corner"], ["엔진", "Engine"], ["타이어", "Tyres"]]),
  S(36, "파워트레인", "Powertrain", "단마다 RPM, 클러치 온도", "Rpm for every gear, clutch heat"),
  S(33, "출력·토크", "Power · Torque", "내 차가 낸 출력과 토크 곡선", "Curves of what your car has made", [["다이노", "Dyno"], ["견인력", "Traction"], ["파워밴드", "Power band"], ["풀가속", "Full throttle"], ["휠 다이노", "Wheel dyno"]]),
  S(18, "드래그", "Drag", "출발 신호등과 구간 기록", "A start tree and split times"),
  S(16, "G 원", "G circle", "가속과 코너의 G", "Acceleration and cornering G"),
  S(7, "쇼", "Show", "가운데 큰 RPM과 부스트", "Big rpm and boost in the middle"),
  S(10, "랠리", "Rally", "하얀 테두리와 큰 숫자", "White frames and big numbers"),
  S(19, "엔진", "Engine", "비행기 엔진 계기판", "Airliner engine dials"),
  S(34, "음악", "Music", "앨범 그림과 가사", "Album art and lyrics"),
  S(12, "80년대", "80s", "초록 형광 디지털", "Green fluorescent digits"),
  S(27, "신스웨이브", "Synthwave", "분홍과 파랑 네온", "Pink and blue neon", [["선셋", "Sunset"], ["미드나잇", "Midnight"]]),
  S(14, "8비트", "8-bit", "옆에서 보는 8비트 도로", "An 8-bit road from the side"),
  S(9, "레트로", "Retro", "주황색 LCD", "An orange LCD"),
  S(29, "네온 드라이브", "Neon Drive", "도트로 그린 저녁 도로", "An evening road in pixels", null, {still: 1}),
  S(17, "야간", "Night", "눈부시지 않은 큰 속도", "A big speed that does not glare", [["기본", "Default"], ["속도만", "Speed only"], ["RPM 선", "RPM line"], ["아주 어둡게", "Extra dark"]]),
  S(13, "HUD", "HUD", "전투기 HUD", "A fighter's HUD"),
  S(21, "워프", "Warp", "별 사이를 달리는 화면", "Driving between the stars"),
  S(24, "에코", "Eco", "연비와 기름값", "Fuel economy and what it costs"),
  S(0, "전체 조망", "Overview", "모든 값을 한눈에", "Every value at a glance"),
  S(1, "게이지", "Gauges", "고른 값 여섯 개", "Six values of your choice"),
  S(2, "그래프", "Graphs", "시간에 따라 그리는 선", "Lines over time"),
  S(22, "서킷", "Circuit", "서킷 지도와 랩 타임", "Track map and lap times"),
  S(30, "정비", "Service", "소모품 교환 주기", "Service intervals", [["교환", "Service"], ["타이어", "Tyres"], ["상태", "Status"]])];
export const THEMES = [["n", "N", "N", "#a4d9ef"], ["red", "레드", "Red", "#ff3b30"], ["wine", "와인", "Wine", "#c8365e"], ["copper", "코퍼", "Copper", "#e08a52"], ["amber", "앰버", "Amber", "#ff9a1f"], ["champagne", "샴페인", "Champagne", "#d9c08f"], ["lambo", "람보", "Lambo", "#ffc21a"], ["green", "그린", "Green", "#a6e22e"], ["sage", "세이지", "Sage", "#9dbfa6"], ["emerald", "에메랄드", "Emerald", "#12c48a"], ["teal", "틸", "Teal", "#00e0c6"],
  ["neon", "네온", "Neon", "#19f0ff"], ["ice", "아이스", "Ice", "#5ac8fa"], ["graphite", "그라파이트", "Graphite", "#9fb4c8"], ["bmw", "BMW", "BMW", "#4a8fe8"], ["night", "나이트", "Night", "#3f86d9"], ["navy", "네이비", "Navy", "#2f5596"], ["purple", "퍼플", "Purple", "#b072ff"], ["magenta", "마젠타", "Magenta", "#ff4fd8"], ["rose", "로즈", "Rose", "#ff8fb1"], ["mono", "모노", "Mono", "#e6e6e6"]].map(([id, ko, en, c]) => ({id, name: t(ko, en), c}));
export const byN = n => SCREENS.find(s => s.n === n);
const kit = window.I30_KIT || {}, base = new URL(".", import.meta.url).href;
/** A picture of a screen: 400 or (big) 800 pixels wide. 29 has no words on it. */
export const still = (n, big) => { const f = (big ? "big/" : "still/") + n + (EN && n !== 29 ? ".en" : "") + ".webp"; return kit[f] || base + f; };
