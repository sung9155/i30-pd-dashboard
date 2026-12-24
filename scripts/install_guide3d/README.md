# 설치 안내 3D 그림

`docs/install/guide3d.js`의 원본입니다. three.js 0.188.0(MIT)에서 쓰는 부분만 esbuild 0.28.2로 한 파일에 묶습니다. 외부 CDN은 쓰지 않습니다.

```
cd scripts/install_guide3d
npm ci
npm run build
```

- 모양은 모두 코드로 만든 것입니다. 받아 온 모델·사진·상표 그림은 없습니다.
- 장면은 네 가지입니다: `cable`(고르기), `chain`(A–C 케이블에 젠더를 끼워 차와 기기를 잇는 순서), `connect`(차와 기기에 꽂기), `finish`(빼기).
- A–C 케이블일 때만 젠더에 색이 있습니다: 차 쪽은 호박색, 폰이나 노트북 쪽은 파랑. 글과 이름표의 색도 같습니다(`page.css`의 `.tocar .todev`).
- 쓰는 곳은 설치 안내의 `docs/install/kit/car.js`입니다 (`scripts/install_page/README.md`).
- 3D가 안 되는 곳에서는 `docs/install/kit/pic/*.webp`(이 3D를 찍은 그림)가 그대로 보입니다. 모양을 바꾸면 이 그림도 다시 찍습니다: `scripts/install_page/tools/solid.mjs`, 콘솔 그림은 `poster.mjs`와 `console.py`.

## 치수의 근거

| 부분 | 근거 |
| --- | --- |
| USB-A 플러그 · 단자 | USB 2.0 규격 그림 6-7(암) · 6-9(수): 플러그 12.00 × 4.50 mm, 노출 11.75 mm, 구멍 12.50 × 5.12 mm |
| USB-C 플러그 · 단자 | USB Type-C 규격 R2.0 그림 3-1 · 3-3: 플러그 8.25 × 2.40 mm, 구멍 8.34 × 2.56 mm |
| 차 수납칸 | 국내 i30 PD N Line(좌핸들, 7단 DCT) 실내 사진과 비례를 맞춤. 가운데 칸은 왼쪽 USB-A, 오른쪽 AUX, 글자는 구멍 위(실차 확인 2026-12-22) |
| 화면 · 송풍구 · 공조 · 기어 | 같은 차 실내 사진의 비례. 화면은 8인치. 실측값은 아님 |
| 노트북 · 폰 · 젠더 · USB 메모리 | 특정 제품이 아닌 일반 모양 |
