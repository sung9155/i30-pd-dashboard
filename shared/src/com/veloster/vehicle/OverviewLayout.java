package com.veloster.vehicle;

/** 전체 조망's cards: which show, in what order, at what size (owner 12-13: 사용자 맞춤), placed on a 5 x 4 grid of 155 x 104
 *  units (a 1 x 1 card 147 x 98). Cards go in order, each into the first free place it fits (row by row), so a small card
 *  can fill a hole an earlier big one left; one that fits nowhere is not shown (the list says 자리 없음). Saved as one
 *  string (save / load, pit_vehicle_ui "overview_items", synced with the phone), "" = the default. Plain Java: host-tested. */
public final class OverviewLayout {
    private static final int[] ORDER={7,0,8,9,10,2,1,29,14,13,17,11,12,18,22,26,27,Telemetry.CLUTCH_ODD,Telemetry.DCT_LIFE_ODD,Telemetry.POWER};   // power + torque share one card (the 20th, the grid is full); battery SOC (25) left out: no source on an i30 PD
    public static final String KEY="overview_items";
    public static final int COLS=5,ROWS=4;
    public static final float X0=18,Y0=58,CW=155,CH=104,GX=8,GY=6;
    /** Sizes: 1 x 1, 2 x 1 (wide), 1 x 2 (tall), 2 x 2. */
    public static final int S11=0,S21=1,S12=2,S22=3;
    private static final int[] SW={1,2,1,2},SH={1,1,2,2};
    public static final String[] SIZE_NAMES={"1×1","2×1","1×2","2×2"};
    private final int[] styles=new int[Telemetry.LABELS.length];
    private final int[] order=ORDER.clone(),size=new int[Telemetry.LABELS.length],col=new int[Telemetry.LABELS.length],row=new int[Telemetry.LABELS.length];
    private final boolean[] off=new boolean[Telemetry.LABELS.length],placed=new boolean[Telemetry.LABELS.length];
    private final int[] shown=new int[ORDER.length];private int count;
    /** Bumped on every change of order, 켬 · 끔 or size: the still layer's key, the phone's placement. */
    public int gen;
    private static void check(int i){if(i<0||i>=Telemetry.LABELS.length)throw new IllegalArgumentException("overview signal");}
    public OverviewLayout(){for(int i=0;i<styles.length;i++)styles[i]=2;place();}
    /** Every card the overview offers, shown or not, in its order (the list). */
    public int all(){return order.length;}
    public int item(int k){return order[k];}
    /** Cards shown, in order. */
    public int count(){return count;}
    public int signalAt(int slot){if(slot<0||slot>=count)throw new IllegalArgumentException("overview slot");return shown[slot];}
    private static int base(int signal){check(signal);for(int i=0;i<ORDER.length;i++)if(ORDER[i]==signal)return i;throw new IllegalArgumentException("overview signal");}
    public static boolean offered(int signal){for(int s:ORDER)if(s==signal)return true;return false;}
    public int style(int signal){check(signal);return styles[signal];}
    public void style(int signal,int value){check(signal);if(value<0||value>2)throw new IllegalArgumentException("overview style");styles[signal]=value;}
    /** Number -> bar -> arc -> number; style IDs match the gauge renderer. Only a 1 x 1 card has the choice: a bigger one shows its gauge. */
    public boolean grouped(int signal){return signal==Telemetry.TPMS_FL||signal==Telemetry.TCS||signal==Telemetry.CLUTCH_ODD||signal==Telemetry.DCT_LIFE_ODD||signal==Telemetry.POWER;}
    public void cycle(int signal){if(grouped(signal)||size(signal)!=S11)return;style(signal,style(signal)==2?1:style(signal)==1?0:2);}
    /** The first five (speed, rpm, gear, accel, brake): their own titles and the larger numbers. */
    public boolean headline(int signal){return base(signal)<5;}
    /** A headline card's place among the five (its title), -1 for the rest. */
    public int headIndex(int signal){int b=base(signal);return b<5?b:-1;}
    // ---- 켬 · 끔, size, order ----
    public boolean on(int signal){check(signal);return !off[signal];}
    public void on(int signal,boolean v){base(signal);off[signal]=!v;place();}
    public int size(int signal){check(signal);return size[signal];}
    /** A grouped card (power · torque, tyres, TCS · ESC · ABS, clutch, DCT) keeps its shape: 1 x 1 or 2 x 2. */
    public boolean allowed(int signal,int s){return s>=0&&s<4&&(!grouped(signal)||s==S11||s==S22);}
    public void size(int signal,int s){base(signal);if(!allowed(signal,s))throw new IllegalArgumentException("overview size");size[signal]=s;place();}
    /** The size after s for this card (the edit chip's tap). */
    public int nextSize(int signal){int s=size(signal);do s=(s+1)%4;while(!allowed(signal,s));return s;}
    public int cols(int signal){return SW[size(signal)];}
    public int rows(int signal){return SH[size(signal)];}
    public int index(int signal){base(signal);for(int i=0;i<order.length;i++)if(order[i]==signal)return i;return -1;}
    /** Card signal to place to in the order (the others close up). */
    public void move(int signal,int to){
        int from=index(signal);to=Math.max(0,Math.min(order.length-1,to));if(from==to)return;
        if(from<to)System.arraycopy(order,from+1,order,from,to-from);else System.arraycopy(order,to,order,to+1,from-to);
        order[to]=signal;place();
    }
    /** On but no place left on the grid. */
    public boolean placed(int signal){check(signal);return placed[signal];}
    public void reset(){System.arraycopy(ORDER,0,order,0,ORDER.length);java.util.Arrays.fill(off,false);java.util.Arrays.fill(size,S11);place();}
    public boolean isDefault(){if(!java.util.Arrays.equals(order,ORDER))return false;for(int s:ORDER)if(off[s]||size[s]!=S11)return false;return true;}
    /** First fit, row by row, in order. */
    private void place(){
        boolean[][] used=new boolean[ROWS][COLS];count=0;
        for(int s:order){placed[s]=false;if(off[s])continue;int w=SW[size[s]],h=SH[size[s]];
            find:for(int r=0;r+h<=ROWS;r++)for(int c=0;c+w<=COLS;c++){
                if(!fits(used,r,c,w,h))continue;
                for(int y=r;y<r+h;y++)for(int x=c;x<c+w;x++)used[y][x]=true;
                col[s]=c;row[s]=r;placed[s]=true;shown[count++]=s;break find;}}
        gen++;
    }
    private static boolean fits(boolean[][] used,int r,int c,int w,int h){for(int y=r;y<r+h;y++)for(int x=c;x<c+w;x++)if(used[y][x])return false;return true;}
    /** A grid cell (row r, column c) no card covers: drawn as an empty place while editing. */
    public boolean free(int r,int c){for(int k=0;k<count;k++){int s=shown[k];if(c>=col[s]&&c<col[s]+cols(s)&&r>=row[s]&&r<row[s]+rows(s))return false;}return true;}
    public float left(int signal){check(signal);return X0+col[signal]*CW;}
    public float top(int signal){check(signal);return Y0+row[signal]*CH;}
    public float width(int signal){return cols(signal)*CW-GX;}
    public float height(int signal){return rows(signal)*CH-GY;}
    /** Inter-card gaps and the navigation/header are not touch targets. */
    public int hit(float x,float y){
        for(int k=0;k<count;k++){int s=shown[k];float l=left(s),t=top(s);if(x>=l&&x<l+width(s)&&y>=t&&y<t+height(s))return s;}
        return -1;
    }
    /** The card under (x, y), or the nearest grid place's order index when between or past the cards (a drag dropped there). */
    public int dropIndex(float x,float y){
        int s=hit(x,y);if(s>=0)return index(s);
        int c=Math.max(0,Math.min(COLS-1,(int)((x-X0)/CW))),r=Math.max(0,Math.min(ROWS-1,(int)((y-Y0)/CH)));
        int last=-1;for(int k=0;k<count;k++){int q=shown[k];if(row[q]<r||row[q]==r&&col[q]<=c)last=Math.max(last,index(q));}
        return last+1;
    }
    // ---- 편집's touch places, car px (PitRenderer draws them there) ----
    public static final int CHIP_HIDE=1,CHIP_SIZE=2,CHIP_MAX=3;
    /** CHIP_MAX (owner 12-14): the 출력 · 토크 card's 'MAX 지움' under its name (12-21: was top right, over the PS), the car's only (the phone leaves it false: the
     *  MAX is the car's). Its hold opens 편집 as every card's does; this chip is where the MAX starts over. */
    public static boolean maxChip;
    /** A card's chip: hide at its bottom left, size at its bottom right, MAX under the name (left), {l, t, r, b}. */
    public static float[] chipRect(float x,float y,float w,float h,int which){
        return which==CHIP_HIDE?new float[]{x+5,y+h-35,x+45,y+h-5}:which==CHIP_MAX?new float[]{x+5,y+30,x+95,y+60}:new float[]{x+w-61,y+h-35,x+w-5,y+h-5};}
    /** Whether card s has the MAX chip. */
    public static boolean hasMax(int s){return maxChip&&s==Telemetry.POWER;}
    /** The chip of card s under (x, y): CHIP_HIDE, CHIP_SIZE, CHIP_MAX or 0 (a few px round them count too). */
    public int chip(int s,float x,float y){
        for(int m=0;m<=6;m+=6)for(int k=CHIP_HIDE;k<=CHIP_MAX;k++){if(k==CHIP_MAX&&!hasMax(s))continue;float[] r=chipRect(left(s),top(s),width(s),height(s),k);if(x>=r[0]-m&&x<=r[2]+m&&y>=r[1]-m&&y<=r[3]+m)return k;}   // on a chip first: MAX and ✕ are 3 px apart
        return 0;}
    /** 편집's bar over the header: 1 항목, 2 기본값, 3 완료. */
    public static float[] barRect(int k){return k==1?new float[]{430,7,530,45}:k==2?new float[]{540,7,660,45}:new float[]{670,7,790,45};}
    public static int barAt(float x,float y){for(int k=1;k<=3;k++){float[] r=barRect(k);if(x>=r[0]&&x<=r[2]&&y>=0&&y<=52)return k;}return 0;}
    /** The 항목 list: two columns of ten, in order. */
    public static float[] listRect(int k){float x=k<10?16:408,y=60+(k%10)*41.5f;return new float[]{x,y,x+376,y+36};}
    public static int listAt(float x,float y){for(int k=0;k<ORDER.length;k++){float[] r=listRect(k);if(x>=r[0]&&x<=r[2]&&y>=r[1]-2&&y<=r[3]+2)return k;}return -1;}
    // ---- saved: "7,0:3,8,9!,..." = signal, :size when not 1 x 1, ! when off; "" = the default ----
    public String save(){
        if(isDefault())return "";StringBuilder b=new StringBuilder();
        for(int s:order){if(b.length()>0)b.append(',');b.append(s);if(size[s]!=S11)b.append(':').append(size[s]);if(off[s])b.append('!');}
        return b.toString();
    }
    /** A saved string in; a damaged or unknown one leaves the default. Cards it lacks (a newer build's) come at the end, on. */
    public void load(String v){
        if(v==null)v="";if(v.equals(save()))return;   // the same again (each cfg apply): no new gen, the still layer kept
        reset();if(v.isEmpty()||!ok(v))return;
        int n=0;boolean[] seen=new boolean[Telemetry.LABELS.length];
        for(String t:v.split(",")){boolean o=t.endsWith("!");if(o)t=t.substring(0,t.length()-1);int c=t.indexOf(':');
            int s=Integer.parseInt(c<0?t:t.substring(0,c)),z=c<0?S11:Integer.parseInt(t.substring(c+1));
            if(!offered(s)||seen[s])continue;seen[s]=true;order[n++]=s;off[s]=o;size[s]=allowed(s,z)?z:S11;}
        for(int s:ORDER)if(!seen[s])order[n++]=s;
        place();
    }
    /** The string's form: what the phone may send (RemoteEdits). */
    public static boolean ok(String v){
        if(v==null)return false;if(v.isEmpty())return true;if(v.length()>400)return false;
        for(String t:v.split(",",-1))if(!t.matches("\\d{1,3}(:[0-3])?!?"))return false;
        return true;
    }
    public static void main(String[] a){   // ponytail: the one runnable check (tests/OverviewLayoutTest runs it)
        OverviewLayout o=new OverviewLayout();
        if(o.count()!=20||!o.save().isEmpty()||o.left(7)!=18||o.top(Telemetry.POWER)!=58+3*104)throw new AssertionError("default grid");
        o.size(7,S22);if(o.placed(Telemetry.POWER)||o.count()!=17)throw new AssertionError("2x2 pushes three off the end");
        o.on(0,false);o.on(8,false);o.on(9,false);if(o.count()!=17||!o.placed(Telemetry.POWER))throw new AssertionError("room again");
        o.move(Telemetry.POWER,0);if(o.signalAt(0)!=Telemetry.POWER||o.left(Telemetry.POWER)!=18)throw new AssertionError("moved first");
        String s=o.save();OverviewLayout p=new OverviewLayout();p.load(s);if(!p.save().equals(s)||p.count()!=o.count())throw new AssertionError("round trip "+s);
        if(!ok(s)||ok("7,x")||ok("7:4"))throw new AssertionError("form");
        p.load("7:3,999,7,0!");if(p.size(7)!=S22||p.on(0)||p.all()!=20)throw new AssertionError("unknown and repeated dropped, the rest appended");
        try{o.size(Telemetry.TPMS_FL,S21);throw new AssertionError("grouped 2x1");}catch(IllegalArgumentException e){/* refused */}
        if(o.nextSize(Telemetry.TPMS_FL)!=S22)throw new AssertionError("grouped steps 1x1 -> 2x2");
        o.reset();if(!o.isDefault()||o.dropIndex(790,470)!=20)throw new AssertionError("drop past the end");
        maxChip=true;for(int z:new int[]{S11,S22}){o.size(Telemetry.POWER,z);float x=o.left(Telemetry.POWER),y=o.top(Telemetry.POWER),w=o.width(Telemetry.POWER),h=o.height(Telemetry.POWER);   // 12-21: MAX 지움 clear of the others, below the name
            float[] m=chipRect(x,y,w,h,CHIP_MAX);if(m[1]<y+28)throw new AssertionError("MAX over the name");
            for(int k=CHIP_HIDE;k<CHIP_MAX;k++){float[] r=chipRect(x,y,w,h,k);if(r[0]<m[2]&&m[0]<r[2]&&r[1]<m[3]&&m[1]<r[3])throw new AssertionError("chips overlap "+z);}
            if(o.chip(Telemetry.POWER,m[0]+10,m[3]-1)!=CHIP_MAX)throw new AssertionError("MAX's own edge is MAX");}
        maxChip=false;o.reset();
        System.out.println("PASS OverviewLayout");
    }
}
