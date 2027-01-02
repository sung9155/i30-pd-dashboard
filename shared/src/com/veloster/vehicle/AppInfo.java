package com.veloster.vehicle;

import java.util.ArrayList;
import java.util.List;

/** 앱 정보 · 라이선스 (owner 12-09): what the dashboard (설정 → 언어 · 단위, the 정보 row's button) and the phone app (설정, the
 *  last row) show, with no internet: the app and its version, the original and this fork, the third-party material that
 *  app's APK really carries (NOTICE.md), the trademark line, GPL-3.0-only from this version on, and LICENSE-MIT.txt's two
 *  copyright lines and MIT text as written (AppInfoTest compares). The GPL's text is the APK's GPL asset, behind a button. Links are shown, never opened. Short phrases, Korean and English. */
public final class AppInfo {
    private AppInfo(){}
    public static final String ORIGINAL="github.com/reikop/veloster-n-dashboard",FORK="github.com/sung9155/i30-pd-dashboard";
    /** LICENSE in every APK (scripts/build.py, with LICENSE-MIT.txt and NOTICE.md beside it), and the button that shows it. */
    public static final String GPL="licenses/LICENSE.txt",GPL_BUTTON="GPL 전문";
    /** LICENSE-MIT.txt, as written: the original's and the earlier contributions' notice, which stays. */
    public static final String MIT="MIT License\n\n"
        +"Copyright (c) 2026 Veloster N Dashboard contributors\n"
        +"Copyright (c) 2026 sung9155 (i30 PD Dashboard, https://github.com/sung9155/i30-pd-dashboard)\n\n"
        +"Permission is hereby granted, free of charge, to any person obtaining a copy\n"
        +"of this software and associated documentation files (the \"Software\"), to deal\n"
        +"in the Software without restriction, including without limitation the rights\n"
        +"to use, copy, modify, merge, publish, distribute, sublicense, and/or sell\n"
        +"copies of the Software, and to permit persons to whom the Software is\n"
        +"furnished to do so, subject to the following conditions:\n\n"
        +"The above copyright notice and this permission notice shall be included in all\n"
        +"copies or substantial portions of the Software.\n\n"
        +"THE SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR\n"
        +"IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,\n"
        +"FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE\n"
        +"AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER\n"
        +"LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,\n"
        +"OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE\n"
        +"SOFTWARE.";

    /** Line kinds: a heading, an item's name, its detail, a link (shown only), the licence text. */
    public static final char HEAD='h',NAME='n',DETAIL='d',LINK='l',TEXT='x';
    static final String CAR="c",PHONE="p",BOTH="cp";
    /** {apps, name ko, name en, detail ko, detail en (null: as ko), link}: only what that app's APK carries (scripts/build.py:
     *  the dashboard has all of shared/, its fonts, raw pictures and dexlib2; the phone the shared classes its sources reach and
     *  the 3D car's assets, no fonts). */
    private static final String[][] ITEMS={
        {CAR,"3D 모델 \"hyundai i30 n\"","3D model \"hyundai i30 n\"","amogusstrikesback2 · CC BY 4.0 · 내 차 3D · 도트 · 에코 차 그림으로 변환 · 비공식 모델",
            "amogusstrikesback2 · CC BY 4.0 · converted for the 3D, pixel and Eco cars · unofficial model","sketchfab.com/3d-models/hyundai-i30-n-90c3bd24390b46299cf01c16d5e8091f"},
        {PHONE,"3D 모델 \"hyundai i30 n\"","3D model \"hyundai i30 n\"","amogusstrikesback2 · CC BY 4.0 · 내 차 3D · 도트 · 네온 드라이브 차 그림으로 변환 · 비공식 모델",
            "amogusstrikesback2 · CC BY 4.0 · converted for the 3D, pixel and Neon Drive cars · unofficial model","sketchfab.com/3d-models/hyundai-i30-n-90c3bd24390b46299cf01c16d5e8091f"},
        {BOTH,"3D 모델 \"2022 Hyundai Veloster N\"","3D model \"2022 Hyundai Veloster N\"","Ddiaz Design · CC BY-NC-SA 4.0 (비영리) · 벨로스터의 내 차 3D · 앱에 없음, 따로 받는 파일 · 원작이 변환 · 면 줄임 · 비공식 모델",
            "Ddiaz Design · CC BY-NC-SA 4.0 (non-commercial) · My Car 3D on a Veloster · not in the app, a separate download · converted by the original, faces reduced · unofficial model","sketchfab.com/3d-models/2022-hyundai-veloster-n-d85ea2322d814899ad5905210f2c0e5a"},
        {BOTH,"서킷 · 와인딩 지도","Circuit and road maps","© OpenStreetMap 기여자 · 이 자료는 GPL이 아니라 ODbL 1.0 · CircuitData · WindingData (scripts/circuits.py · winding.py)",
            "© OpenStreetMap contributors · this data is under the ODbL 1.0, not the GPL · CircuitData · WindingData (scripts/circuits.py · winding.py)","openstreetmap.org/copyright"},
        {BOTH,"택시 사업구역 경계","Taxi zone borders","통계청 SGIS 행정구역 (공공누리 제1유형) · vuski/admdongkor 가공 · CC BY 4.0",
            "Statistics Korea SGIS boundaries (KOGL Type 1) · processed by vuski/admdongkor · CC BY 4.0","github.com/vuski/admdongkor"},
        {BOTH,"택시 요금표","Taxi fares","전국개인택시운송사업조합연합회 시 · 도별 요금현황 (2026-11-04)","Korea Private Taxi Association fare table (2026-11-04)","gntx.kr/information/information_02_1.php"},
        {BOTH,"CAN 신호 정의 참고","CAN signal definitions (reference)","commaai/opendbc · MIT",null,"github.com/commaai/opendbc"},
        {BOTH,"진단 요청 정의 참고","Diagnostic request definitions (reference)","OBDb/Hyundai-i30 · CC BY-SA 4.0",null,"github.com/OBDb/Hyundai-i30"},
        {BOTH,"출력 · 토크 계산 참고","Power · torque calculation (reference)","Linuchan5468/i30-pd-dashboard · MIT",null,"github.com/Linuchan5468/i30-pd-dashboard"},
        {BOTH,"엔진 사운드 물리 모델 재생","Engine sound physical model playback","jihoon-seo/de22ev-ves · Copyright (c) 2026 Jihoon Seo · MIT · 소리: DasEtwas/enginesound 모델 · CC0",
            "jihoon-seo/de22ev-ves · Copyright (c) 2026 Jihoon Seo · MIT · sound: DasEtwas/enginesound model · CC0","github.com/jihoon-seo/de22ev-ves"},
        {BOTH,"엔진 사운드 안내 · 통화 양보","Engine sound yielding to guidance · calls","jihoon-seo/de22ev-ves · Copyright (c) 2026 Jihoon Seo · MIT",null,"github.com/jihoon-seo/de22ev-ves"},
        {PHONE,"앨범 아트","Album art","Apple iTunes Search API · 아트 권리는 각 권리자","Apple iTunes Search API · artwork © its owners","itunes.apple.com/search"},
        {PHONE,"가사","Lyrics","LRCLIB · 가사 권리는 각 권리자","LRCLIB · lyrics © their owners","lrclib.net"},
        {CAR,"앨범 아트","Album art","폰 앱이 Apple iTunes Search API에서 찾아 보냄 · 아트 권리는 각 권리자","Sent by the phone app, from Apple iTunes Search API · artwork © its owners","itunes.apple.com/search"},
        {CAR,"가사","Lyrics","폰 앱이 LRCLIB에서 찾아 보냄 · 가사 권리는 각 권리자","Sent by the phone app, from LRCLIB · lyrics © their owners","lrclib.net"},
        {PHONE,"날씨","Weather","Open-Meteo.com · CC BY 4.0 · 차의 0.1° 칸만 보냄","Open-Meteo.com · CC BY 4.0 · only the car's 0.1° cell is sent","open-meteo.com"},
        {CAR,"날씨","Weather","폰 앱이 Open-Meteo.com에서 받아 보냄 · CC BY 4.0","Sent by the phone app, from Open-Meteo.com · CC BY 4.0","open-meteo.com"},
        {CAR,"기어 음성","Gear voice","Qwen3-TTS 0.6B (Sohee)로 만든 합성 음성 · Copyright 2026 Alibaba Cloud · Apache License 2.0","Synthetic speech made with Qwen3-TTS 0.6B (Sohee) · Copyright 2026 Alibaba Cloud · Apache License 2.0","github.com/QwenLM/Qwen3-TTS"},
        {CAR,"글꼴 Asta Sans","Font Asta Sans","Copyright 2024 The Asta Sans Project Authors · SIL OFL 1.1",null,"github.com/42dot/Asta-Sans"},
        {CAR,"글꼴 프리텐다드","Font Pretendard","Copyright (c) 2021 Kil Hyung-jin · SIL OFL 1.1",null,"github.com/orioncactus/pretendard"},
        {CAR,"글꼴 갈무리","Font Galmuri","Copyright © 2019–2025 Lee Minseo · SIL OFL 1.1",null,"github.com/quiple/galmuri"},
        {CAR,"글꼴 Chakra Petch","Font Chakra Petch","Copyright 2018 The Chakra Petch Project Authors · SIL OFL 1.1",null,"github.com/m4rc1e/Chakra-Petch"},
        {CAR,"내비 패치 dexlib2 2.5.2","Navi patch: dexlib2 2.5.2","Copyright (c) 2010 Ben Gruver 외 · BSD 3-Clause","Copyright (c) 2010 Ben Gruver et al. · BSD 3-Clause","github.com/JesusFreke/smali"},
        {CAR,"내비 패치 Guava 27.1 · failureaccess 1.0.1","Navi patch: Guava 27.1 · failureaccess 1.0.1","Copyright Google · Apache License 2.0",null,"github.com/google/guava"},
    };

    /** The lines for one app, in order: {kind, text}. app: the app's name and version (its first line). */
    public static List<String[]> lines(boolean phone,boolean ko,String app){
        List<String[]> l=new ArrayList<String[]>();
        add(l,NAME,app);
        add(l,DETAIL,ko?"원작 · Veloster N Dashboard · reikop":"Original · Veloster N Dashboard · reikop");add(l,LINK,ORIGINAL);
        add(l,DETAIL,ko?"i30 PD 포팅 · sung9155":"i30 PD port · sung9155");add(l,LINK,FORK);
        if(SettingsLayout.TRIAL_SOUNDS)add(l,DETAIL,ko?"엔진 소리 기여: 인치범":"Engine sounds by: Inchibeom");   // the five from SettingsLayout.USER_FIRST on
        if(!phone)add(l,DETAIL,ko?"플로팅 창 끌어서 크기 조절: 동현 님 제안, v1.36.0 MIT 버전 기반":"Sizing the floating window by dragging: proposed by Donghyun, on v1.36.0 (MIT)");
        add(l,DETAIL,ko?"이 버전부터 GPL-3.0 전용 · 이전 버전은 MIT 그대로":"GPL-3.0-only from this version on · earlier versions stay MIT");
        add(l,DETAIL,ko?"고치고 나눠 줄 수 있음 (같은 GPL, 소스 공개) · 보증 없음":"Free to change and share (same GPL, with source) · no warranty");
        add(l,HEAD,ko?"함께 쓴 자료":"Third-party material");
        for(String[] it:ITEMS){if(!it[0].contains(phone?PHONE:CAR))continue;
            add(l,NAME,ko?it[1]:it[2]);add(l,DETAIL,ko||it[4]==null?it[3]:it[4]);add(l,LINK,it[5]);}
        add(l,HEAD,ko?"상표":"Trademarks");
        add(l,DETAIL,ko?"Hyundai · i30 · N은 각 권리자의 상표 · 현대자동차 공식 앱 아님":"Hyundai, i30 and N are trademarks of their owners · not an official Hyundai app");
        add(l,HEAD,ko?"원작 · 이전 기여의 MIT 허가문":"MIT notice of the original and earlier work");
        add(l,TEXT,flow(MIT));
        return l;
    }
    /** The same words, a licence's 80-column breaks joined into paragraphs (a phone is narrower). */
    public static String flow(String s){return s.replace("\r","").trim().replaceAll("(?<!\n)\n(?!\n|Copyright)"," ").replaceAll(" {2,}"," ");}
    private static void add(List<String[]> l,char k,String s){l.add(new String[]{String.valueOf(k),s});}
}
