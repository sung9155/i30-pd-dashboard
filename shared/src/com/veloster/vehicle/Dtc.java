package com.veloster.vehicle;

import com.veloster.i18n.UiText;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Trouble codes: parse the ECU's reply (UDS 59 02, KWP 58, OBD mode 43) and describe each code (Korean; UiText gives the English). No Android:
 * host-tested. Descriptions cover the SAE J2012 generic codes this car can raise; any other code still gets its system
 * and subsystem from the code's structure, plus the UDS failure type byte when the ECU sends one.
 */
public final class Dtc {
    public final String code;      // "P0301"
    public final int failureType;  // UDS 3rd byte (ISO 15031-6 FTB), -1 when the protocol has none
    public final int status;       // UDS/KWP status byte, -1 for OBD mode 03
    /** Also in the engine's OBD mode 0A list: a scan tool cannot clear it; it goes once the engine's own check passes. */
    public boolean permanent;

    public Dtc(String code,int failureType,int status){this.code=code;this.failureType=failureType;this.status=status;}

    /** Two code bytes to the SAE form: top two bits pick P/C/B/U, then four hex digits. */
    public static String code(int hi,int lo){
        return "PCBU".charAt((hi>>6)&3)+Integer.toHexString((hi>>4)&3)+hex(hi&15)+hex((lo>>4)&15)+hex(lo&15);
    }
    private static char hex(int v){return Character.toUpperCase(Character.forDigit(v,16));}

    /** UDS ReadDTCInformation reply: 59 02 mask then [hi mid ftb status] per code. Null when it is not one. */
    public static List<Dtc> parseUds(byte[] r){
        if(r==null||r.length<3||(r[0]&255)!=0x59||(r[1]&255)!=0x02)return null;
        List<Dtc> out=new ArrayList<Dtc>();
        for(int i=3;i+3<r.length;i+=4){
            int hi=r[i]&255,lo=r[i+1]&255;
            if(hi==0&&lo==0&&(r[i+2]&255)==0)continue;
            out.add(new Dtc(code(hi,lo),r[i+2]&255,r[i+3]&255));
        }
        return out;
    }
    /** KWP2000 ReadDTCByStatus reply: 58 count then [hi lo status] per code. */
    public static List<Dtc> parseKwp(byte[] r){
        if(r==null||r.length<2||(r[0]&255)!=0x58)return null;
        List<Dtc> out=new ArrayList<Dtc>();
        for(int i=2;i+2<r.length;i+=3){
            int hi=r[i]&255,lo=r[i+1]&255;
            if(hi==0&&lo==0)continue;
            out.add(new Dtc(code(hi,lo),-1,r[i+2]&255));
        }
        return out;
    }
    /** OBD mode 03/07/0A reply on CAN: 43/47/4A count then [hi lo] per code; 0000 pads are dropped. */
    public static List<Dtc> parseObd(byte[] r){
        if(r==null||r.length<2||((r[0]&255)!=0x43&&(r[0]&255)!=0x47&&(r[0]&255)!=0x4a))return null;
        List<Dtc> out=new ArrayList<Dtc>();
        for(int i=2;i+1<r.length;i+=2){
            int hi=r[i]&255,lo=r[i+1]&255;
            if(hi==0&&lo==0)continue;
            out.add(new Dtc(code(hi,lo),-1,-1));
        }
        return out;
    }

    /** What the code means: the generic description when known, else system + subsystem from its digits. */
    public String description(){String d=table().get(code);return d!=null?UiText.t(d):category(code);}
    /** UDS failure type in words, or null (no FTB or 0x00 = no subtype). */
    public String failureText(){
        if(failureType<=0)return null;
        String d=FTB.get(failureType);
        return d!=null?UiText.t(d):String.format(UiText.t("유형 %02X"),failureType);
    }
    /** ISO 14229-1 status bits that say a fault was seen: 01 now, 02 this cycle, 04 pending, 08 confirmed, 20 since the last clear, 80 lamp. */
    private static final int SEEN=0xAF;
    /**
     * Listed only because its test has not run (10 since the last clear, 40 this cycle): not a fault, so not counted. The mask FF
     * brings these too: an i30 PD's 7DCT unit lists 15 to 55 of them, all 40, fewer as its tests finish (five reads, 2026-11/12).
     * UDS only: KWP's bits mean something else, OBD and the airbag unit (DtcReader) carry no status; those always count,
     * and so does a code in the permanent list, whatever its test says.
     */
    public boolean untested(){return failureType>=0&&status>0&&(status&SEEN)==0&&!permanent;}
    /** The one place that decides what counts as a trouble code: the count, the red mark and the list all go through it. */
    public static List<Dtc> pick(List<Dtc> all,boolean untested){
        List<Dtc> out=new ArrayList<Dtc>();
        for(Dtc d:all)if(d.untested()==untested)out.add(d);
        return out;
    }
    /** Status in words: current, confirmed, pending, warning lamp. Empty when the protocol sends no status. */
    public String statusText(){
        if(status<0)return permanent?UiText.t("영구"):"";
        if(untested())return UiText.t("검사 전");
        StringBuilder s=new StringBuilder();
        if((status&0x01)!=0)s.append(UiText.t("현재 고장"));
        if((status&0x08)!=0)s.append(s.length()>0?" · ":"").append(UiText.t("확정"));
        else if((status&0x04)!=0)s.append(s.length()>0?" · ":"").append(UiText.t("대기(1회 감지)"));
        if((status&0x80)!=0)s.append(s.length()>0?" · ":"").append(UiText.t("경고등 요청"));
        if(permanent)s.append(s.length()>0?" · ":"").append(UiText.t("영구"));
        if(s.length()==0)s.append(UiText.t("과거 기록"));
        return s.toString();
    }
    /** Code line colour: red lit or current, amber confirmed / pending / permanent, grey history. White without a UDS status that
     *  says one of these (airbag, OBD, KWP's own bits). */
    public int color(){
        if(status>=0&&(status&0x81)!=0)return RED;
        if(permanent||status>=0&&(status&0x0c)!=0)return AMBER;
        return failureType>=0&&status>=0?GREY:WHITE;
    }
    static final int RED=0xffff8a80,AMBER=0xffffd54f,GREEN=0xff69f0ae,GREY=0xff90a4ae,BODY=0xffcfd8dc,WHITE=0xffffffff;
    /** Lit/active codes first: warning lamp, then current, then confirmed. */
    public int severity(){
        if(status<0)return 2;
        int s=((status&0x80)!=0?4:0)+((status&0x01)!=0?2:0)+((status&0x08)!=0?1:0);
        return permanent?Math.max(s,2):s;
    }

    /** Engine OBD mode 01 at read time: lamp (PID 01 A bit 7), km and minutes with the lamp on (21, 4D) and since the
     *  codes were cleared (31, 4E). -1 = the engine did not send it. */
    public static final class Obd { public int mil=-1,milKm=-1,clearKm=-1,milMin=-1,clearMin=-1; }
    /** 41 then [PID data] for each PID the engine supports (one multi-PID request); null when it is not a mode 01 reply. */
    public static Obd parseMode1(byte[] r){
        if(r==null||r.length<3||(r[0]&255)!=0x41)return null;
        Obd o=new Obd();boolean any=false;
        for(int i=1;i<r.length;){
            int pid=r[i]&255,n=pid==0x01?4:pid==0x21||pid==0x31||pid==0x4d||pid==0x4e?2:0;
            if(n==0||i+n>=r.length)break;
            int v=(r[i+1]&255)<<8|(r[i+2]&255);any=true;
            if(pid==0x01)o.mil=(r[i+1]&0x80)!=0?1:0;else if(pid==0x21)o.milKm=v;else if(pid==0x31)o.clearKm=v;else if(pid==0x4d)o.milMin=v;else o.clearMin=v;
            i+=1+n;
        }
        return any?o:null;
    }
    /** The engine's mode 0A list into its codes: marks those it also has, adds the rest. Null = not answered. */
    public static List<Dtc> markPermanent(List<Dtc> codes,List<Dtc> perm){
        if(perm==null||codes==null&&perm.isEmpty())return codes;
        List<Dtc> out=codes==null?new ArrayList<Dtc>():codes;
        for(Dtc p:perm){Dtc hit=null;for(Dtc d:out)if(d.code.equals(p.code)){d.permanent=true;hit=d;}
            if(hit==null){out.add(hit=new Dtc(p.code,-1,-1));hit.permanent=true;}}
        return out;
    }

    /** One ECU's read: name and error are UiText keys, detail the raw refusal. error set = its stored codes were not read (codes
     *  can still hold the engine's permanent ones). lamp (engine only): the lamp, counters and permanent codes were asked. */
    public static final class Ecu {
        public final String name;public final List<Dtc> codes;public final String error,detail;
        public boolean lamp;public Obd obd;public int permanent=-1;   // obd null, permanent -1: refused or no answer
        public Ecu(String name,List<Dtc> codes,String error,String detail){this.name=name;this.codes=codes;this.error=error;this.detail=detail;}
    }
    /** Trouble codes in a read (the untested ones left out), and the ECUs whose codes could not be read. */
    public static int count(List<Ecu> results){int n=0;for(Ecu r:results)if(r.codes!=null)n+=pick(r.codes,false).size();return n;}
    public static int unread(List<Ecu> results){int n=0;for(Ecu r:results)if(r.error!=null)n++;return n;}
    /** The answer in a few words, for the list's head and 정비's card: with ECUs unread, "none" is said of the read ones only. */
    static String found(int codes,int unread,String none,String some){
        return (codes>0?some:UiText.t(unread>0?"읽은 제어기에는 없음":none))+(unread>0?" · "+String.format(UiText.t("%d곳 읽지 못함"),unread):"");
    }
    /** A line of the list: text, size in sp, colour, bold, gap above in dp. */
    public static final class Row {
        public final String text;public final int sp,color,gap;public final boolean bold;
        Row(String text,int sp,int color,boolean bold,int gap){this.text=text;this.sp=sp;this.color=color;this.bold=bold;this.gap=gap;}
    }
    /** The whole list, built once per read (DtcDialog turns each row into a TextView). The untested codes are its fold line. */
    public static List<Row> report(List<Ecu> results){
        List<Row> out=new ArrayList<Row>();int total=count(results),unread=unread(results);boolean lit=false;
        for(Ecu r:results)if(r.obd!=null&&r.obd.mil>0)lit=true;
        if(unread==results.size()&&total==0)out.add(new Row(UiText.t("응답한 제어기 없음 · 시동 켜고 다시"),17,RED,true,0));
        else out.add(new Row(found(total,unread,"저장된 고장코드 없음",UiText.t("고장코드")+" "+total),17,total>0?AMBER:unread>0||lit?WHITE:GREEN,true,0));   // green: every ECU read, nothing in any
        for(Ecu r:results){
            List<Dtc> codes=r.codes==null?new ArrayList<Dtc>():pick(r.codes,false);
            out.add(new Row(UiText.t(r.name)+" — "+(r.error==null?codes.isEmpty()?UiText.t("없음"):codes.size()+"":UiText.t(r.error)+(r.detail==null?"":" ("+r.detail+")")),15,GREY,true,14));
            if(r.lamp){
                Obd o=r.obd==null?new Obd():r.obd;
                out.add(o.mil<0?new Row(UiText.t("엔진 경고등")+" —",15,BODY,true,6):new Row(UiText.t(o.mil>0?"엔진 경고등 켜짐":"엔진 경고등 꺼짐"),15,o.mil>0?RED:GREEN,true,6));
                if(o.mil!=0||o.milKm>0||o.milMin>0)since(out,"경고등 켜진 뒤",o.milKm,o.milMin);
                since(out,"코드 지운 뒤",o.clearKm,o.clearMin);
                out.add(new Row(UiText.t("영구 코드")+" "+(r.permanent<0?"—":r.permanent==0?UiText.t("없음"):r.permanent+""),14,BODY,false,0));
            }
            Collections.sort(codes,new Comparator<Dtc>(){public int compare(Dtc x,Dtc y){return y.severity()-x.severity();}});
            for(Dtc d:codes){
                String state=d.statusText();
                out.add(new Row(d.code+(state.isEmpty()?"":"   "+state),16,d.color(),true,8));
                String ftb=d.failureText();
                out.add(new Row(d.description()+(ftb==null?"":" — "+ftb),15,BODY,false,0));
            }
        }
        out.add(new Row(UiText.t("읽기 전용 · 삭제는 정비소 진단기로"),13,0xff78909c,false,16));
        return out;
    }
    private static void since(List<Row> out,String what,int km,int min){
        StringBuilder s=new StringBuilder(UiText.t(what));
        if(km>=0)s.append(' ').append(String.format(Locale.US,"%,d km",km)).append(km>=65535?"+":"");   // a 2-byte counter stops at 65535
        if(min>=0)s.append(km>=0?" · ":" ").append(duration(min)).append(min>=65535?"+":"");
        if(km<0&&min<0)s.append(" —");
        out.add(new Row(s.toString(),14,BODY,false,0));
    }
    public static String duration(int m){
        if(m<60)return String.format(UiText.t("%d분"),m);
        if(m<1440)return String.format(UiText.t("%d시간 %d분"),m/60,m%60);
        return String.format(UiText.t("%d일 %d시간"),m/1440,m%1440/60);
    }


    static String category(String code){
        char sys=code.charAt(0);int d1=code.charAt(1)-'0';char d2=code.charAt(2);
        boolean oem=sys=='P'?d1==1||(d1==3&&d2<'4'):d1==1||d1==2;
        String owner=oem?"현대 전용 코드":"표준 코드";
        String area;
        switch(sys){
            case 'P':
                if(d1==3&&d2>='4')area="엔진 · 실린더 휴지";
                else if(d2=='A'||d2=='B'||d2=='C')area="하이브리드 구동";
                else switch(d2){
                    case '0':case '1':case '2':area="엔진 · 연료·공기 계량";break;
                    case '3':area="엔진 · 점화 계통 / 실화";break;
                    case '4':area="엔진 · 배출가스 보조 장치";break;
                    case '5':area="차속 · 공회전 제어 · 보조 입력";break;
                    case '6':area="제어기 · 출력 회로";break;
                    case '7':case '8':case '9':area="변속기";break;
                    default:area="파워트레인";
                }
                break;
            case 'C':area="섀시 (제동 · 조향 · 서스펜션)";break;
            case 'B':area="바디 (에어백 · 공조 · 편의장치)";break;
            default:area="네트워크 통신";
        }
        return UiText.t(area)+" ("+UiText.t(owner)+UiText.t(", 상세 설명 없음)");
    }

    private static Map<String,String> table;
    private static synchronized Map<String,String> table(){
        if(table==null){table=new HashMap<String,String>();for(int i=0;i+1<TEXT.length;i+=2)table.put(TEXT[i],TEXT[i+1]);}
        return table;
    }

    private static final Map<Integer,String> FTB=new HashMap<Integer,String>();
    static{
        Object[] f={
            0x01,"전기 계통 고장",0x02,"신호 이상",0x03,"주파수·PWM 신호 이상",0x04,"내부 고장",0x05,"프로그래밍 이상",
            0x06,"판정 로직상 고장",0x07,"기계적 고장",0x08,"통신 신호·메시지 이상",0x09,"부품 고장",
            0x11,"접지 단락",0x12,"전원(배터리) 단락",0x13,"단선",0x14,"접지 단락 또는 단선",0x15,"전원 단락 또는 단선",
            0x16,"전압 낮음",0x17,"전압 높음",0x18,"전류 낮음",0x19,"전류 높음",0x1A,"저항 낮음",0x1B,"저항 높음",
            0x1C,"전압 범위 벗어남",0x1D,"전류 범위 벗어남",0x1E,"저항 범위 벗어남",0x1F,"회로 간헐 불량",
            0x21,"신호 크기 최소 미만",0x22,"신호 크기 최대 초과",0x23,"신호 낮게 고착",0x24,"신호 높게 고착",
            0x25,"신호 파형 이상",0x26,"신호 변화율 낮음",0x27,"신호 변화율 높음",0x28,"영점·바이어스 이상",
            0x29,"신호 무효",0x2F,"신호 불규칙",
            0x31,"신호 없음",0x36,"주파수 낮음",0x37,"주파수 높음",0x38,"주파수 이상",0x39,"펄스 부족",0x3A,"펄스 과다",
            0x41,"체크섬 오류",0x42,"메모리 오류",0x44,"데이터 메모리 오류",0x45,"프로그램 메모리 오류",
            0x46,"보정값 메모리 오류",0x47,"감시 회로(워치독) 오류",0x49,"내부 전자 회로 고장",0x4A,"잘못된 부품 장착",0x4B,"과열",
            0x51,"프로그래밍 안 됨",0x52,"활성화 안 됨",0x53,"비활성화됨",0x54,"보정값 없음",0x55,"구성(코딩) 안 됨",
            0x61,"신호 계산 오류",0x62,"신호 비교 불일치",0x63,"보호 시간 초과",0x64,"신호 타당성 이상",
            0x65,"신호 전환 횟수 부족",0x66,"신호 전환 횟수 과다",0x67,"이벤트 후 신호 이상",
            0x71,"작동기 고착",0x72,"열린 채 고착",0x73,"닫힌 채 고착",0x74,"작동기 미끄러짐",0x75,"비상 위치 도달 불가",
            0x77,"지령 위치 도달 불가",0x78,"정렬·조정 이상",0x79,"기계 연결부 고장",0x7A,"누유·실링 불량",0x7B,"유량(오일) 부족",
            0x81,"잘못된 통신 데이터 수신",0x82,"메시지 카운터 이상",0x83,"메시지 보호값 이상",0x84,"신호 허용 범위 미만",
            0x85,"신호 허용 범위 초과",0x86,"신호 무효",0x87,"메시지 누락",0x88,"버스 오프",0x8F,"신호 불규칙",
            0x92,"성능 저하·작동 이상",0x93,"작동 안 함",0x94,"예상치 못한 작동",0x96,"부품 내부 고장",
            0x97,"작동 방해·막힘",0x98,"과열"};
        for(int i=0;i+1<f.length;i+=2)FTB.put((Integer)f[i],(String)f[i+1]);
    }

    // ponytail: generic SAE J2012 titles for what a 1.6 T-GDi / 1.6 CRDi with DCT or 6MT can raise, not the whole
    // catalogue; anything else falls back to category(). Add a line when an owner reports a code that shows no text.
    private static final String[] TEXT={
        "P0010","흡기 캠 위상(CVVT) 작동기 회로 이상","P0011","흡기 캠 타이밍 과진각 / 성능 이상","P0012","흡기 캠 타이밍 과지각",
        "P0013","배기 캠 위상(CVVT) 작동기 회로 이상","P0014","배기 캠 타이밍 과진각 / 성능 이상","P0015","배기 캠 타이밍 과지각",
        "P0016","크랭크-흡기 캠 위치 상관관계 이상","P0017","크랭크-배기 캠 위치 상관관계 이상",
        "P0030","산소센서 히터 제어 회로 (촉매 앞)","P0031","산소센서 히터 회로 낮음 (촉매 앞)","P0032","산소센서 히터 회로 높음 (촉매 앞)",
        "P0036","산소센서 히터 제어 회로 (촉매 뒤)","P0037","산소센서 히터 회로 낮음 (촉매 뒤)","P0038","산소센서 히터 회로 높음 (촉매 뒤)",
        "P0068","흡기압(MAP)·공기량과 스로틀 위치 불일치",
        "P0087","연료 레일 압력 너무 낮음","P0088","연료 레일 압력 너무 높음","P0089","연료 압력 조절기 성능 이상",
        "P0090","연료 압력 조절기 제어 회로 이상","P0091","연료 압력 조절기 제어 회로 낮음","P0092","연료 압력 조절기 제어 회로 높음",
        "P0101","공기유량센서(MAF) 범위·성능 이상","P0102","공기유량센서(MAF) 회로 낮음","P0103","공기유량센서(MAF) 회로 높음",
        "P0106","흡기압(MAP)·대기압 센서 범위·성능 이상","P0107","흡기압(MAP) 센서 회로 낮음","P0108","흡기압(MAP) 센서 회로 높음",
        "P0111","흡기온 센서 범위·성능 이상","P0112","흡기온 센서 회로 낮음","P0113","흡기온 센서 회로 높음",
        "P0116","냉각수온 센서 범위·성능 이상","P0117","냉각수온 센서 회로 낮음","P0118","냉각수온 센서 회로 높음",
        "P0121","스로틀 위치 센서 A 범위·성능 이상","P0122","스로틀 위치 센서 A 회로 낮음","P0123","스로틀 위치 센서 A 회로 높음",
        "P0128","냉각수 온도가 서모스탯 정상 온도보다 낮음 (서모스탯 열림 고착 의심)",
        "P0130","산소센서 회로 이상 (촉매 앞)","P0131","산소센서 전압 낮음 (촉매 앞)","P0132","산소센서 전압 높음 (촉매 앞)",
        "P0133","산소센서 응답 느림 (촉매 앞)","P0134","산소센서 신호 없음 (촉매 앞)","P0135","산소센서 히터 회로 이상 (촉매 앞)",
        "P0136","산소센서 회로 이상 (촉매 뒤)","P0137","산소센서 전압 낮음 (촉매 뒤)","P0138","산소센서 전압 높음 (촉매 뒤)",
        "P0139","산소센서 응답 느림 (촉매 뒤)","P0140","산소센서 신호 없음 (촉매 뒤)","P0141","산소센서 히터 회로 이상 (촉매 뒤)",
        "P0171","연료 계통 희박 (공기 과다·연료 부족)","P0172","연료 계통 농후 (연료 과다)",
        "P0191","연료 레일 압력 센서 범위·성능 이상","P0192","연료 레일 압력 센서 회로 낮음","P0193","연료 레일 압력 센서 회로 높음",
        "P0201","1번 인젝터 회로 이상","P0202","2번 인젝터 회로 이상","P0203","3번 인젝터 회로 이상","P0204","4번 인젝터 회로 이상",
        "P0221","스로틀·페달 위치 센서 B 범위·성능 이상","P0222","스로틀·페달 위치 센서 B 회로 낮음","P0223","스로틀·페달 위치 센서 B 회로 높음",
        "P0234","터보 과급 압력 과다 (오버부스트)","P0236","터보 부스트 센서 범위·성능 이상","P0237","터보 부스트 센서 회로 낮음",
        "P0238","터보 부스트 센서 회로 높음","P0243","터보 웨이스트게이트 솔레노이드 회로 이상","P0244","터보 웨이스트게이트 솔레노이드 범위·성능 이상",
        "P0245","터보 웨이스트게이트 솔레노이드 회로 낮음","P0246","터보 웨이스트게이트 솔레노이드 회로 높음",
        "P0261","1번 인젝터 회로 낮음","P0262","1번 인젝터 회로 높음","P0264","2번 인젝터 회로 낮음","P0265","2번 인젝터 회로 높음",
        "P0267","3번 인젝터 회로 낮음","P0268","3번 인젝터 회로 높음","P0270","4번 인젝터 회로 낮음","P0271","4번 인젝터 회로 높음",
        "P0299","터보 과급 압력 부족 (언더부스트)",
        "P0300","여러 실린더 / 무작위 실화 감지","P0301","1번 실린더 실화 감지","P0302","2번 실린더 실화 감지",
        "P0303","3번 실린더 실화 감지","P0304","4번 실린더 실화 감지","P0313","연료 부족 상태에서 실화 감지",
        "P0325","노크 센서 회로 이상","P0326","노크 센서 범위·성능 이상","P0327","노크 센서 회로 낮음","P0328","노크 센서 회로 높음",
        "P0335","크랭크 위치 센서 회로 이상","P0336","크랭크 위치 센서 범위·성능 이상",
        "P0340","캠 위치 센서 A(흡기) 회로 이상","P0341","캠 위치 센서 A(흡기) 범위·성능 이상",
        "P0365","캠 위치 센서 B(배기) 회로 이상","P0366","캠 위치 센서 B(배기) 범위·성능 이상",
        "P0380","예열 플러그 회로 이상","P0400","EGR 유량 이상","P0401","EGR 유량 부족","P0403","EGR 제어 회로 이상",
        "P0404","EGR 제어 범위·성능 이상","P0405","EGR 센서 회로 낮음","P0406","EGR 센서 회로 높음",
        "P0420","촉매 효율 저하 (기준 미달)",
        "P0441","증발가스(EVAP) 퍼지 유량 이상","P0442","증발가스(EVAP) 계통 미세 누설","P0443","증발가스 퍼지 밸브 회로 이상",
        "P0444","증발가스 퍼지 밸브 회로 단선","P0445","증발가스 퍼지 밸브 회로 단락","P0446","증발가스 벤트 제어 회로 이상",
        "P0449","증발가스 벤트 밸브 회로 이상","P0450","증발가스 압력 센서 회로 이상","P0451","증발가스 압력 센서 범위·성능 이상",
        "P0452","증발가스 압력 센서 회로 낮음","P0453","증발가스 압력 센서 회로 높음","P0455","증발가스(EVAP) 계통 큰 누설 (주유구 캡 확인)",
        "P0456","증발가스(EVAP) 계통 아주 작은 누설","P0457","증발가스 누설 (주유구 캡 풀림·없음)","P0459","증발가스 퍼지 밸브 회로 높음",
        "P0480","냉각 팬 1 제어 회로 이상",
        "P0500","차속 센서 이상","P0501","차속 센서 범위·성능 이상","P0504","브레이크 스위치 A/B 신호 불일치",
        "P0506","공회전 회전수가 목표보다 낮음","P0507","공회전 회전수가 목표보다 높음",
        "P0544","배기온 센서 회로 이상","P0545","배기온 센서 회로 낮음","P0546","배기온 센서 회로 높음",
        "P0560","배터리(시스템) 전압 이상","P0561","배터리 전압 불안정","P0562","배터리 전압 낮음","P0563","배터리 전압 높음",
        "P0571","브레이크 스위치 회로 이상",
        "P0600","제어기 간 통신 링크 이상","P0601","엔진 제어기 메모리 체크섬 오류","P0602","엔진 제어기 프로그래밍 오류",
        "P0603","엔진 제어기 상시 메모리(KAM) 오류","P0604","엔진 제어기 RAM 오류","P0605","엔진 제어기 ROM 오류",
        "P0606","엔진 제어기 프로세서 이상","P0607","엔진 제어기 성능 이상",
        "P0627","연료 펌프 제어 회로 단선","P0628","연료 펌프 제어 회로 낮음","P0629","연료 펌프 제어 회로 높음",
        "P0638","스로틀 작동기 제어 범위·성능 이상","P0641","센서 기준 전압 A 회로 이상","P0651","센서 기준 전압 B 회로 이상",
        "P0670","예열 플러그 제어 모듈 회로 이상","P0671","1번 예열 플러그 회로 이상","P0672","2번 예열 플러그 회로 이상",
        "P0673","3번 예열 플러그 회로 이상","P0674","4번 예열 플러그 회로 이상",
        "P0700","변속기 제어 계통 고장 (변속기 제어기에 상세 코드 있음)","P0705","변속 레버 위치 센서 회로 이상",
        "P0710","변속기 오일 온도 센서 회로 이상","P0711","변속기 오일 온도 센서 범위·성능 이상","P0712","변속기 오일 온도 센서 회로 낮음",
        "P0713","변속기 오일 온도 센서 회로 높음","P0715","변속기 입력축 속도 센서 회로 이상","P0716","변속기 입력축 속도 센서 범위·성능 이상",
        "P0717","변속기 입력축 속도 센서 신호 없음","P0720","변속기 출력축 속도 센서 회로 이상","P0721","변속기 출력축 속도 센서 범위·성능 이상",
        "P0722","변속기 출력축 속도 센서 신호 없음","P0730","기어비 불일치","P0731","1단 기어비 불일치","P0732","2단 기어비 불일치",
        "P0733","3단 기어비 불일치","P0734","4단 기어비 불일치","P0735","5단 기어비 불일치","P0736","후진 기어비 불일치",
        // Gears and the second clutch: SAE J2012 titles, each found in two lists (Wal33D/dtc-database and fabiovila/OBDIICodes,
        // AutoHex's Hyundai DCT help, Carly or RepairPal). P1910, P1921 and U1103 have no second source: left out.
        "P073E","후진 체결 불가","P073F","1단 체결 불가","P074A","2단 체결 불가","P074B","3단 체결 불가",
        "P074C","4단 체결 불가","P074D","5단 체결 불가","P074E","6단 체결 불가","P074F","7단 체결 불가",
        "P090B","클러치 B 작동기 제어 회로 성능 이상","P0910","게이트 선택 작동기 회로 단선",
        "P0921","변속 전진 작동기 회로 범위·성능 이상","P2766","변속기 입력축 속도 센서 B 범위·성능 이상",
        "P0805","클러치 위치 센서 회로 이상","P0806","클러치 위치 센서 범위·성능 이상","P0807","클러치 위치 센서 회로 낮음",
        "P0808","클러치 위치 센서 회로 높음","P0810","클러치 위치 제어 오류",
        "P0900","클러치 작동기 회로 단선","P0901","클러치 작동기 범위·성능 이상","P0902","클러치 작동기 회로 낮음","P0903","클러치 작동기 회로 높음",
        "P1326","노크 센서 감지 시스템(KSDS) 경고 — 엔진 베어링 손상 의심, 즉시 점검 권장",
        "P2002","DPF 효율 저하 (기준 미달)","P2096","촉매 뒤 연료 보정 희박","P2097","촉매 뒤 연료 보정 농후",
        "P2122","가속 페달 위치 센서 D 회로 낮음","P2123","가속 페달 위치 센서 D 회로 높음",
        "P2127","가속 페달 위치 센서 E 회로 낮음","P2128","가속 페달 위치 센서 E 회로 높음",
        "P2135","스로틀 위치 센서 A/B 전압 불일치","P2138","가속 페달 위치 센서 D/E 전압 불일치",
        "P2187","공회전 시 연료 계통 희박","P2188","공회전 시 연료 계통 농후",
        "P2195","산소센서 신호 희박 쪽 고착 (촉매 앞)","P2196","산소센서 신호 농후 쪽 고착 (촉매 앞)",
        "P242F","DPF 막힘 (재 축적)","P2452","DPF 차압 센서 회로 이상","P2453","DPF 차압 센서 범위·성능 이상",
        "P2454","DPF 차압 센서 회로 낮음","P2455","DPF 차압 센서 회로 높음","P2458","DPF 재생 시간 초과","P2463","DPF 막힘 (매연 축적)",
        "C0035","왼쪽 앞 바퀴속도 센서 회로 이상","C0040","오른쪽 앞 바퀴속도 센서 회로 이상",
        "C0045","왼쪽 뒤 바퀴속도 센서 회로 이상","C0050","오른쪽 뒤 바퀴속도 센서 회로 이상",
        "U0001","고속 CAN 통신 버스 이상","U0100","엔진 제어기(ECM)와 통신 끊김","U0101","변속기 제어기(TCM)와 통신 끊김",
        "U0121","ABS 제어기와 통신 끊김","U0122","차체 자세 제어기(ESC)와 통신 끊김","U0126","조향각 센서와 통신 끊김",
        "U0131","전동 조향(MDPS) 제어기와 통신 끊김","U0140","바디 제어기(BCM)와 통신 끊김","U0146","게이트웨이와 통신 끊김",
        "U0151","에어백 제어기와 통신 끊김","U0155","계기판과 통신 끊김","U0164","공조 제어기와 통신 끊김",
        "U0401","엔진 제어기(ECM)에서 잘못된 데이터 수신","U0402","변속기 제어기(TCM)에서 잘못된 데이터 수신",
        "U0415","ABS 제어기에서 잘못된 데이터 수신","U0416","차체 자세 제어기(ESC)에서 잘못된 데이터 수신",
        "U0428","조향각 센서에서 잘못된 데이터 수신",
        // More generic SAE J2012 codes (12-10; checked 12-28 against the two lists below): short titles by their standard meaning; the engine,
        // DCT / 6MT, diesel and network ones a PD can raise.
        "P0033","터보 바이패스 밸브 회로 이상", "P0034","터보 바이패스 밸브 회로 낮음", "P0035","터보 바이패스 밸브 회로 높음",
        "P0045","터보 부스트 제어 회로 이상", "P0046","터보 부스트 제어 범위·성능 이상", "P0047","터보 부스트 제어 회로 낮음",
        "P0048","터보 부스트 제어 회로 높음", "P0069","흡기압(MAP)·대기압 불일치", "P0070","외기온 센서 회로 이상",
        "P0071","외기온 센서 범위·성능 이상", "P0072","외기온 센서 회로 낮음", "P0073","외기온 센서 회로 높음",
        "P0093","연료 계통 큰 누설 감지", "P0096","흡기온 센서 2 범위·성능 이상", "P0097","흡기온 센서 2 회로 낮음",
        "P0098","흡기온 센서 2 회로 높음", "P0100","공기유량센서(MAF) 회로 이상", "P0104","공기유량센서(MAF) 회로 간헐 불량",
        "P0105","흡기압(MAP) 센서 회로 이상", "P0109","흡기압(MAP) 센서 회로 간헐 불량", "P0110","흡기온 센서 회로 이상",
        "P0114","흡기온 센서 회로 간헐 불량", "P0115","냉각수온 센서 회로 이상", "P0119","냉각수온 센서 회로 간헐 불량",
        "P0120","스로틀 위치 센서 A 회로 이상", "P0124","스로틀 위치 센서 A 간헐 불량", "P0125","냉각수 온도 늦게 오름 (연료 제어 진입 지연)",
        "P0170","연료 보정 이상", "P0180","연료 온도 센서 회로 이상", "P0182","연료 온도 센서 회로 낮음",
        "P0183","연료 온도 센서 회로 높음", "P0190","연료 레일 압력 센서 회로 이상", "P0194","연료 레일 압력 센서 간헐 불량",
        "P0200","인젝터 회로 이상", "P0217","엔진 과열", "P0219","엔진 과회전",
        "P0230","연료 펌프 1차 회로 이상", "P0235","터보 부스트 센서 A 회로 이상", "P0251","연료 계량 밸브 이상",
        "P0263","1번 실린더 기여도 불균형", "P0266","2번 실린더 기여도 불균형", "P0269","3번 실린더 기여도 불균형",
        "P0272","4번 실린더 기여도 불균형", "P0315","크랭크 각 편차 학습 안 됨", "P0324","노크 제어 계통 오류",
        "P0329","노크 센서 간헐 불량", "P0337","크랭크 위치 센서 회로 낮음", "P0338","크랭크 위치 센서 회로 높음",
        "P0339","크랭크 위치 센서 간헐 불량", "P0342","캠 위치 센서 A(흡기) 회로 낮음", "P0343","캠 위치 센서 A(흡기) 회로 높음",
        "P0344","캠 위치 센서 A(흡기) 간헐 불량", "P0350","점화 코일 회로 이상", "P0351","1번 점화 코일 회로 이상",
        "P0352","2번 점화 코일 회로 이상", "P0353","3번 점화 코일 회로 이상", "P0354","4번 점화 코일 회로 이상",
        "P0367","캠 위치 센서 B(배기) 회로 낮음", "P0368","캠 위치 센서 B(배기) 회로 높음", "P0369","캠 위치 센서 B(배기) 간헐 불량",
        "P0381","예열 표시등 회로 이상", "P0402","EGR 유량 과다", "P0421","촉매 예열 효율 저하",
        "P0440","증발가스(EVAP) 계통 이상", "P0447","증발가스 벤트 밸브 회로 단선", "P0448","증발가스 벤트 밸브 회로 단락",
        "P0454","증발가스 압력 센서 간헐 불량", "P0458","증발가스 퍼지 밸브 회로 낮음", "P0460","연료 게이지 센서 회로 이상",
        "P0461","연료 게이지 센서 범위·성능 이상", "P0462","연료 게이지 센서 회로 낮음", "P0463","연료 게이지 센서 회로 높음",
        "P0464","연료 게이지 센서 간헐 불량", "P0481","냉각 팬 2 제어 회로 이상", "P0489","EGR 제어 회로 낮음",
        "P0490","EGR 제어 회로 높음", "P0498","증발가스 벤트 밸브 회로 낮음", "P0499","증발가스 벤트 밸브 회로 높음",
        "P0502","차속 센서 회로 낮음", "P0503","차속 센서 신호 불규칙", "P0505","공회전 제어 계통 이상",
        "P0511","공회전 제어 회로 이상", "P0520","엔진 오일 압력 센서·스위치 회로 이상", "P0524","엔진 오일 압력 너무 낮음",
        "P0530","에어컨 냉매 압력 센서 회로 이상", "P0532","에어컨 냉매 압력 센서 회로 낮음", "P0533","에어컨 냉매 압력 센서 회로 높음",
        "P0564","크루즈 스위치 입력 회로 이상", "P0575","크루즈 입력 회로 이상", "P0610","엔진 제어기 사양(옵션) 오류",
        "P0615","시동 릴레이 회로 이상", "P0616","시동 릴레이 회로 낮음", "P0617","시동 릴레이 회로 높음",
        "P0620","발전기 제어 회로 이상", "P0622","발전기 필드 제어 회로 이상", "P0625","발전기 필드 회로 낮음",
        "P0626","발전기 필드 회로 높음", "P0630","차대번호(VIN) 미기록·불일치", "P0634","제어기 내부 온도 과다",
        "P0642","센서 기준 전압 A 낮음", "P0643","센서 기준 전압 A 높음", "P0645","에어컨 컴프레서 릴레이 회로 이상",
        "P0652","센서 기준 전압 B 낮음", "P0653","센서 기준 전압 B 높음", "P0660","흡기 다기관 조절 밸브 회로 이상",
        "P0685","엔진 제어기 전원 릴레이 회로 이상", "P0686","엔진 제어기 전원 릴레이 회로 낮음", "P0687","엔진 제어기 전원 릴레이 회로 높음",
        "P0691","냉각 팬 1 회로 낮음", "P0692","냉각 팬 1 회로 높음", "P0703","브레이크 스위치 B 회로 이상",
        "P0704","클러치 스위치 입력 회로 이상", "P0706","변속 레버 위치 센서 범위·성능 이상", "P0707","변속 레버 위치 센서 회로 낮음",
        "P0708","변속 레버 위치 센서 회로 높음", "P0811","클러치 미끄러짐 과다", "P0815","업시프트 스위치 회로 이상",
        "P0816","다운시프트 스위치 회로 이상", "P0826","수동 변속(+/−) 스위치 회로 이상", "P0850","P/N 스위치 입력 회로 이상",
        "P0880","변속기 제어기 전원 입력 이상", "P0882","변속기 제어기 전원 입력 낮음", "P0904","게이트 선택 위치 회로 이상",
        "P0909","게이트 선택 제어 오류", "P0914","기어 선택 위치 회로 이상", "P0919","기어 선택 위치 제어 오류",
        "P2031","배기온 센서 2 회로 이상", "P2032","배기온 센서 2 회로 낮음", "P2033","배기온 센서 2 회로 높음",
        "P2080","배기온 센서 1 범위·성능 이상", "P2100","스로틀 모터 회로 이상", "P2101","스로틀 모터 범위·성능 이상",
        "P2102","스로틀 모터 회로 낮음", "P2103","스로틀 모터 회로 높음", "P2104","스로틀 고장 — 공회전 고정",
        "P2105","스로틀 고장 — 엔진 강제 정지", "P2106","스로틀 고장 — 출력 제한", "P2110","스로틀 고장 — 회전수 제한",
        "P2111","스로틀 열린 채 고착", "P2112","스로틀 닫힌 채 고착", "P2118","스로틀 모터 전류 이상",
        "P2119","스로틀 바디 범위·성능 이상", "P2121","가속 페달 위치 센서 D 범위·성능 이상", "P2126","가속 페달 위치 센서 E 범위·성능 이상",
        "P2146","인젝터 전원 그룹 A 회로 이상", "P2149","인젝터 전원 그룹 B 회로 이상", "P2173","스로틀 계통 공기량 과다",
        "P2176","스로틀 공회전 위치 학습 안 됨", "P2177","주행 중 연료 계통 희박", "P2178","주행 중 연료 계통 농후",
        "P2181","냉각 계통 성능 이상", "P2191","고부하 시 연료 계통 희박", "P2192","고부하 시 연료 계통 농후",
        "P2227","대기압 센서 범위·성능 이상", "P2228","대기압 센서 회로 낮음", "P2229","대기압 센서 회로 높음",
        "P2237","산소센서 펌프 전류 회로 이상 (촉매 앞)", "P2243","산소센서 기준 전압 회로 이상 (촉매 앞)", "P2251","산소센서 접지 전류 회로 이상 (촉매 앞)",
        "P2261","터보 바이패스 밸브 기계적 이상", "P2263","터보 과급 계통 성능 이상", "P2269","연료에 물 섞임",
        "P2270","산소센서 신호 희박 쪽 고착 (촉매 뒤)", "P2271","산소센서 신호 농후 쪽 고착 (촉매 뒤)", "P2279","흡기 계통 공기 샘",
        "P2299","브레이크·가속 페달 동시 작동", "P2459","DPF 재생 주기 이상", "P2A00","산소센서 범위·성능 이상 (촉매 앞)",
        "U0002","고속 CAN 통신 성능 이상", "U0073","통신 버스 꺼짐 (버스 오프)", "U0103","변속 레버 제어기와 통신 끊김",
        "U0104","크루즈 제어기와 통신 끊김", "U0128","주차 브레이크 제어기와 통신 끊김", "U0129","제동 제어기와 통신 끊김",
        "U0159","주차 보조 제어기와 통신 끊김", "U0168","도난 방지(스마트키) 제어기와 통신 끊김", "U0184","오디오(헤드유닛)와 통신 끊김",
        "U0198","텔레매틱스와 통신 끊김", "U0199","도어 제어기와 통신 끊김", "U0235","전방 레이더와 통신 끊김",
        "U0300","제어기 소프트웨어 호환 안 됨",
        // Hyundai codes (P1/C1/C2/B1/B2), same number = same meaning across the brake, steering and airbag units. From Hyundai's
        // published code list and the Hyundai/Kia C-MDPS bulletin CHA084 (NHTSA). Only codes those list: no guesses.
        "C1101","배터리 전압 높음", "C1102","배터리 전압 낮음", "C1112","센서 전원 전압 이상 (조향: 토크 센서 전원)", "C1200","왼쪽 앞 바퀴속도 센서 단선·단락",
        "C1201","왼쪽 앞 바퀴속도 센서 범위·성능 이상 (간헐)", "C1202","왼쪽 앞 바퀴속도 센서 신호 없음·무효", "C1203","오른쪽 앞 바퀴속도 센서 단선·단락", "C1204","오른쪽 앞 바퀴속도 센서 범위·성능 이상 (간헐)",
        "C1205","오른쪽 앞 바퀴속도 센서 신호 없음·무효", "C1206","왼쪽 뒤 바퀴속도 센서 단선·단락", "C1207","왼쪽 뒤 바퀴속도 센서 범위·성능 이상 (간헐)", "C1208","왼쪽 뒤 바퀴속도 센서 신호 없음·무효",
        "C1209","오른쪽 뒤 바퀴속도 센서 단선·단락", "C1210","오른쪽 뒤 바퀴속도 센서 범위·성능 이상 (간헐)", "C1211","오른쪽 뒤 바퀴속도 센서 신호 없음·무효", "C1235","브레이크 압력 센서 전기 계통 이상",
        "C1237","브레이크 압력 센서 신호 이상", "C1259","조향각 센서 전기·신호 이상", "C1260","조향각 센서 신호 이상", "C1261","조향각 센서 영점 설정 오류 (영점 보정 필요)",
        "C1282","요레이트·횡가속도 센서 전기 계통 이상", "C1283","요레이트·횡가속도 센서 신호 이상", "C1290","조향 토크 센서 이상", "C1503","TCS/ESC 끄기 스위치 이상", "C1513","브레이크 스위치 회로 이상",
        "C1603","전동 조향(MDPS) 과열 보호 작동 (모터 보호용, 부품 교환 불필요)", "C1604","제어기 내부(하드웨어) 고장", "C1605","CAN 통신 하드웨어 이상", "C1611","엔진 제어기(EMS) CAN 신호 끊김",
        "C1612","변속기 제어기(TCU) CAN 신호 끊김·이상", "C1613","잘못된 CAN 메시지 수신", "C1616","CAN 통신 버스 오프", "C1620","전방 레이더 초기 설정(정렬·보정) 미완료", "C1622","차속 신호 이상",
        "C1623","조향각 센서(SAS) CAN 신호 끊김", "C1628","계기판 신호 이상", "C1646","변속기 제어기(TCU) 신호 이상", "C1647","CAN 하드웨어 이상 (센서 채널)", "C1656","계기판 신호 이상",
        "C1687","차체 자세 제어(VSM) CAN 신호 끊김", "C1688","차체 자세 제어(VSM) 신호 이상", "C1692","차체 자세 제어(VSM) 신호 이상", "C1693","차체 자세 제어(VSM) 신호 이상",
        "C1696","주차 조향 보조(SPAS) 신호 이상", "C1697","주차 조향 보조(SPAS) 신호 이상", "C1704","조향 제어기 안전(페일세이프) 릴레이 고장", "C1705","조향 제어기 하드웨어 고장",
        "C2112","ABS 밸브 릴레이 이상", "C2126","브레이크 진공 펌프 릴레이 회로 단선·단락", "C2227","브레이크 디스크 과열", "C2231","브레이크 진공 펌프 계통 고장", "C2380","ABS/TCS/ESC 밸브 이상",
        "C2400","조향 모터 신호 이상", "C2401","조향 모터 회로 이상", "C2402","ABS 펌프 모터 고장", "C2412","조향 모터 전원 전압 이상", "C2413","조향 제어기 하드웨어 고장", "B1101","배터리 전압 높음",
        "B1102","배터리 전압 낮음", "B1326","운전석 쪽 전방 충돌 센서 접지 단락", "B1327","운전석 쪽 전방 충돌 센서 전원 단락", "B1328","운전석 쪽 전방 충돌 센서 고장",
        "B1329","운전석 쪽 전방 충돌 센서 통신 오류", "B1330","운전석 쪽 전방 충돌 센서 ID 불일치", "B1331","동승석 쪽 전방 충돌 센서 접지 단락", "B1332","동승석 쪽 전방 충돌 센서 전원 단락",
        "B1333","동승석 쪽 전방 충돌 센서 고장", "B1334","동승석 쪽 전방 충돌 센서 통신 오류", "B1335","동승석 쪽 전방 충돌 센서 ID 불일치", "B1341","충돌 센서 회로 간 혼선",
        "B1346","운전석 에어백(1단) 저항 높음", "B1347","운전석 에어백(1단) 저항 낮음", "B1348","운전석 에어백(1단) 회로 접지 단락", "B1349","운전석 에어백(1단) 회로 전원 단락",
        "B1352","동승석 에어백(1단) 저항 높음", "B1353","동승석 에어백(1단) 저항 낮음", "B1354","동승석 에어백(1단) 회로 접지 단락", "B1355","동승석 에어백(1단) 회로 전원 단락",
        "B1361","운전석 벨트 프리텐셔너 저항 높음", "B1362","운전석 벨트 프리텐셔너 저항 낮음", "B1363","운전석 벨트 프리텐셔너 회로 접지 단락", "B1364","운전석 벨트 프리텐셔너 회로 전원 단락",
        "B1367","동승석 벨트 프리텐셔너 저항 높음", "B1368","동승석 벨트 프리텐셔너 저항 낮음", "B1369","동승석 벨트 프리텐셔너 회로 접지 단락", "B1370","동승석 벨트 프리텐셔너 회로 전원 단락",
        "B1378","운전석 사이드 에어백 저항 높음", "B1379","운전석 사이드 에어백 저항 낮음", "B1380","운전석 사이드 에어백 회로 접지 단락", "B1381","운전석 사이드 에어백 회로 전원 단락",
        "B1382","동승석 사이드 에어백 저항 높음", "B1383","동승석 사이드 에어백 저항 낮음", "B1384","동승석 사이드 에어백 회로 접지 단락", "B1385","동승석 사이드 에어백 회로 전원 단락",
        "B1473","운전석 쪽 커튼 에어백 저항 높음", "B1474","운전석 쪽 커튼 에어백 저항 낮음", "B1475","운전석 쪽 커튼 에어백 회로 접지 단락", "B1476","운전석 쪽 커튼 에어백 회로 전원 단락",
        "B1477","동승석 쪽 커튼 에어백 저항 높음", "B1478","동승석 쪽 커튼 에어백 저항 낮음", "B1479","동승석 쪽 커튼 에어백 회로 접지 단락", "B1480","동승석 쪽 커튼 에어백 회로 전원 단락",
        "B1481","운전석 에어백(2단) 저항 높음", "B1482","운전석 에어백(2단) 저항 낮음", "B1483","운전석 에어백(2단) 회로 접지 단락", "B1484","운전석 에어백(2단) 회로 전원 단락",
        "B1485","동승석 에어백(2단) 저항 높음", "B1486","동승석 에어백(2단) 저항 낮음", "B1487","동승석 에어백(2단) 회로 접지 단락", "B1488","동승석 에어백(2단) 회로 전원 단락",
        "B1395","에어백 점화 회로 간 혼선", "B1400","운전석 쪽 측면 충돌 센서 고장", "B1401","운전석 쪽 측면 충돌 센서 회로 접지 단락", "B1402","운전석 쪽 측면 충돌 센서 회로 전원 단락",
        "B1403","동승석 쪽 측면 충돌 센서 고장", "B1404","동승석 쪽 측면 충돌 센서 회로 접지 단락", "B1405","동승석 쪽 측면 충돌 센서 회로 전원 단락", "B1409","운전석 쪽 측면 충돌 센서 통신 오류",
        "B1410","동승석 쪽 측면 충돌 센서 통신 오류", "B1414","운전석 쪽 측면 충돌 센서 ID 불일치", "B1415","동승석 쪽 측면 충돌 센서 ID 불일치", "B1489","동승석 승객 감지 장치(PODS) 제어기 고장",
        "B1490","동승석 승객 감지 장치(PODS) 센서 고장", "B1493","동승석 승객 감지 장치(PODS) 통신 오류", "B1494","동승석 승객 감지 장치(PODS) ID 불일치", "B1495","안전벨트 장력 센서 고장",
        "B1496","동승석 승객 감지 장치(PODS) 보정 안 됨", "B1511","운전석 벨트 버클 스위치 단선·전원 단락", "B1512","운전석 벨트 버클 스위치 접지 단락", "B1513","동승석 벨트 버클 스위치 단선·전원 단락",
        "B1514","동승석 벨트 버클 스위치 접지 단락", "B1515","운전석 벨트 버클 스위치 고장", "B1516","동승석 벨트 버클 스위치 고장", "B1517","운전석 벨트 버클 스위치 신호 불안정",
        "B1518","동승석 벨트 버클 스위치 신호 불안정", "B1620","에어백 제어기 내부 고장 (제어기 교환 필요)", "B1650","전방 충돌 기록 (에어백 1단 전개) — 에어백 제어기 교환 필요",
        "B1651","운전석 사이드 에어백 전개 충돌 기록 — 에어백 제어기 교환 필요", "B1652","동승석 사이드 에어백 전개 충돌 기록 — 에어백 제어기 교환 필요", "B1657","벨트 프리텐셔너만 작동한 충돌 기록",
        "B1658","벨트 프리텐셔너 6회 작동", "B1670","전방 충돌 기록 (에어백 전체 전개) — 에어백 제어기 교환 필요", "B1683","에어백 제어기 코딩 횟수 초과", "B1684","에어백 제어기 구성(사양) 불일치",
        "B1762","에어백 제어기 코딩 오류", "B1738","운전석 쪽 압력식 측면 충돌 센서 ID 불일치", "B1739","운전석 쪽 압력식 측면 충돌 센서 고장", "B1740","운전석 쪽 압력식 측면 충돌 센서 접지 단락",
        "B1741","운전석 쪽 압력식 측면 충돌 센서 전원 단락", "B1742","운전석 쪽 압력식 측면 충돌 센서 통신 오류", "B1744","동승석 쪽 압력식 측면 충돌 센서 ID 불일치", "B1745","동승석 쪽 압력식 측면 충돌 센서 고장",
        "B1746","동승석 쪽 압력식 측면 충돌 센서 접지 단락", "B1747","동승석 쪽 압력식 측면 충돌 센서 전원 단락", "B1748","동승석 쪽 압력식 측면 충돌 센서 통신 오류", "B2500","에어백 경고등 고장",
        "B2502","동승석 에어백 표시등 고장", "P1676","이모빌라이저 — 키 인증 장치(스마트라) 메시지 오류", "P1690","이모빌라이저 — 키 인증 장치(스마트라) 응답 없음", "P1695","이모빌라이저 — 엔진 제어기 메모리 오류",
        "P1696","이모빌라이저 — 키 인증 실패", "P1699","이모빌라이저 — 인증 시도 횟수 초과"};
}
