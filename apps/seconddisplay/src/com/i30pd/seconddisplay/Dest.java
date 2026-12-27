package com.i30pd.seconddisplay;

import android.app.Dialog;
import android.content.DialogInterface;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;

/** 내비 목적지 (from upstream 7c68a868, its N Web destination page): ⚙ → 내비 목적지. 찾기: connected, the car's stock
 *  navigation searches first (내비 검색, from upstream 3a23e795); else or nothing there, online, Photon (on the phone) lists the places; always: 내비에서 검색 sends the words for the stock navigation to search
 *  itself, and 최근 · 즐겨찾기 (kept on the phone) go again without a network. A pick → 보내기 → the car (CarOutlet "dest" →
 *  NaviDest), stopped only; its answer as a toast. No car yet (owner 12-15): 보내기 keeps it as 보낼 목적지, offered at the
 *  next connection with one tap (or sent by itself: 연결 시 자동 보내기). */
final class Dest {
    private Dest(){}
    static final String RECENT="dest_recent",STARS="dest_stars",PENDING="dest_pending",AUTO="dest_auto";
    private static volatile String waiting;   // the id sent, until the car answers
    private static final Places.Once offered=new Places.Once();   // the 보낼 목적지 offered at a connection: once per run, not again at each reconnect

    static List<Places.Place> stars(MainActivity a){return Places.load(a.prefs.getString(STARS,null),Places.STARS);}
    static List<Places.Place> recent(MainActivity a){return Places.load(a.prefs.getString(RECENT,null),Places.RECENT);}
    static Places.Place pending(MainActivity a){List<Places.Place> l=Places.load(a.prefs.getString(PENDING,null),1);return l.isEmpty()?null:l.get(0);}
    private static void put(MainActivity a,String key,List<Places.Place> l){a.prefs.edit().putString(key,Places.save(l)).apply();}

    static void open(final MainActivity a){
        final boolean online=a.online()||a.link!=null;   // 찾기: the car's navi (내비 검색, connected) or Photon (online)
        final EditText q=new EditText(a);q.setSingleLine();q.setInputType(InputType.TYPE_CLASS_TEXT);q.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        q.setHint(online?"장소 · 주소":"검색어");
        final Sheet s=a.dlg("내비 목적지");final Dialog[] d=new Dialog[1];
        LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);
        final Places.Place pend=pending(a);
        if(pend!=null){box.addView(s.row("## 보낼 목적지",null,true));
            box.addView(s.row(pend.name+" — "+(a.link!=null?"보내기":"연결 대기")+Sheet.OPENS,new View.OnClickListener(){public void onClick(View v){d[0].dismiss();offer(a,pend);}},false));}
        if(voice(a)){   // 음성 입력 (owner 12-16): the phone's own recognizer, Korean; no recognizer, no button
            LinearLayout row=new LinearLayout(a);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.addView(q,new LinearLayout.LayoutParams(0,-2,1));
            View mic=new Mic(a);mic.setContentDescription(com.veloster.vehicle.PhoneText.tr("음성 입력"));
            mic.setOnClickListener(new View.OnClickListener(){public void onClick(View v){
                voiceBox=q;voiceDlg=d[0];
                try{a.startActivityForResult(voiceIntent(),REQ_VOICE);}catch(RuntimeException e){voiceBox=null;voiceDlg=null;}}});   // gone since: quietly
            LinearLayout.LayoutParams ml=new LinearLayout.LayoutParams(s.px(48),s.px(48));ml.leftMargin=s.px(8);row.addView(mic,ml);box.addView(row);}

        else box.addView(q);
        if(!online)box.addView(s.row("ⓘ 찾기: 인터넷 또는 차 연결 필요",null,false));   // quietly: no 찾기 button, the lists still go
        final List<Places.Place> st=stars(a),rc=recent(a);
        list(a,s,box,d,"즐겨찾기",st);
        list(a,s,box,d,"최근",rc);
        if(!rc.isEmpty())box.addView(s.row("! 최근 전체 지우기",new View.OnClickListener(){public void onClick(View v){d[0].dismiss();
            a.dlg("최근 전체 지우기").setMessage(rc.size()+"개").setNegativeButton("취소",new DialogInterface.OnClickListener(){public void onClick(DialogInterface x,int w){open(a);}})
                .setPositiveButton("지우기",new DialogInterface.OnClickListener(){public void onClick(DialogInterface x,int w){a.prefs.edit().remove(RECENT).apply();open(a);}}).show();}},false));
        final boolean auto=a.prefs.getBoolean(AUTO,false);
        box.addView(s.row("## 보내기",null,false));
        box.addView(s.row("연결 시 자동 보내기: "+(auto?"켬":"끔"),new View.OnClickListener(){public void onClick(View v){a.prefs.edit().putBoolean(AUTO,!auto).apply();d[0].dismiss();open(a);}},false));
        s.setView(box).setNegativeButton("닫기",null)
            .setNeutralButton("내비에서 검색",new DialogInterface.OnClickListener(){public void onClick(DialogInterface x,int w){
                Places.Place p=Places.words(q.getText().toString());if(p==null)a.toast("검색어 입력");else confirm(a,p);}});
        if(online)s.setPositiveButton("찾기",new DialogInterface.OnClickListener(){public void onClick(DialogInterface x,int w){search(a,q.getText().toString());}});
        d[0]=s.show();
        // the keyboard's 검색 key (12-17: it only closed the keyboard): 찾기, offline 내비에서 검색
        q.setOnEditorActionListener(new android.widget.TextView.OnEditorActionListener(){public boolean onEditorAction(android.widget.TextView v,int id,android.view.KeyEvent e){
            boolean key=e!=null&&e.getKeyCode()==android.view.KeyEvent.KEYCODE_ENTER;
            if(id!=EditorInfo.IME_ACTION_SEARCH&&!key)return false;
            if(key&&e.getAction()!=android.view.KeyEvent.ACTION_DOWN)return true;   // the down did it
            Places.Place p=Places.words(q.getText().toString());if(p==null){a.toast("검색어 입력");return true;}   // the box stays open
            d[0].dismiss();if(online)search(a,p.name);else confirm(a,p);
            return true;}});
    }
    /** 음성 입력: MainActivity hands its result here (REQ_VOICE, above its own codes 2..16). */
    static final int REQ_VOICE=32;
    private static EditText voiceBox;private static Dialog voiceDlg;
    static android.content.Intent voiceIntent(){
        android.content.Intent i=new android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE,"ko-KR");i.putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS,1);
        return i;
    }
    /** A speech recognizer on this phone (the manifest's queries lets Android 11+ see it). */
    static boolean voice(MainActivity a){try{return !a.getPackageManager().queryIntentActivities(voiceIntent(),0).isEmpty();}catch(RuntimeException e){return false;}}
    /** The words heard go in the search box; online they are looked up at once (찾기). Canceled, nothing heard or no network
     *  (the recognizer's own error): nothing, the box as it was. */
    static void heard(MainActivity a,int res,android.content.Intent data){
        EditText q=voiceBox;Dialog d=voiceDlg;voiceBox=null;voiceDlg=null;
        if(res!=android.app.Activity.RESULT_OK||data==null||q==null)return;
        java.util.ArrayList<String> r=data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
        String t=r==null||r.isEmpty()||r.get(0)==null?"":r.get(0).trim();if(t.isEmpty())return;
        q.setText(t);q.setSelection(t.length());
        if((a.online()||a.link!=null)&&d!=null&&d.isShowing()){d.dismiss();search(a,t);}
    }
    private static void list(final MainActivity a,Sheet s,LinearLayout box,final Dialog[] d,String head,List<Places.Place> l){
        if(l.isEmpty())return;
        box.addView(s.row("## "+head,null,false));
        for(final Places.Place p:l)box.addView(s.row(row(p),new View.OnClickListener(){public void onClick(View v){if(d[0]!=null)d[0].dismiss();confirm(a,p);}},false));
    }
    /** A row: the name, under it the address (or what a search is). */
    private static String row(Places.Place p){return p.name+"\n"+where(p);}
    private static String where(Places.Place p){return p.route?(p.addr.isEmpty()?p.lat+", "+p.lon:p.addr):"내비에서 검색";}

    /** 찾기: connected, the car's stock navigation first (내비 검색, from upstream 3a23e795: nearest to the car, with fuel
     *  prices); no car, nothing found there or no answer (an older car): Photon as before. */
    private static void search(final MainActivity a,String text){
        final Places.Place w=Places.words(text);if(w==null){a.toast("검색어 입력");return;}
        if(a.link!=null){navi(a,w);return;}
        photon(a,w);
    }
    private static volatile String naviWait;private static volatile Places.Place naviWords;
    private static void navi(final MainActivity a,final Places.Place w){
        final String id=Long.toHexString(new java.security.SecureRandom().nextLong()|Long.MIN_VALUE);
        naviWords=w;naviWait=id;a.send(Places.naviLine(w.name,id));a.toast("내비 검색 중");
        a.board.postDelayed(new Runnable(){public void run(){if(id.equals(naviWait)){naviWait=null;photon(a,w);}}},8000);   // the car waits up to 5.5 s
    }
    /** {"ack":"navsearch","id","r","l"} from the car (the reader thread): the list, or Photon when it has none. */
    static void naviAck(final MainActivity a,java.util.Map<String,Object> v){
        Object id=v.get("id");if(!(id instanceof String)||!id.equals(naviWait))return;
        naviWait=null;final Places.Place w=naviWords;if(w==null)return;
        final List<String> rows=new ArrayList<String>();final List<Places.Place> l="ok".equals(v.get("r"))?Places.navi(v.get("l"),rows):new ArrayList<Places.Place>();
        android.util.Log.i(MainActivity.TAG,"dest navi search: "+v.get("r")+", "+l.size());
        a.runOnUiThread(new Runnable(){public void run(){if(l.isEmpty())photon(a,w);else results(a,w,l,rows);}});
    }
    private static void photon(final MainActivity a,final Places.Place w){
        if(!a.online()){results(a,w,new ArrayList<Places.Place>(),null);return;}
        new Thread("dest-search"){public void run(){
            List<Places.Place> found=null;
            try{found=Places.photon(get(a,Places.url(w.name)));}catch(java.io.IOException|RuntimeException e){android.util.Log.i(MainActivity.TAG,"dest search: "+e);}
            final List<Places.Place> f=found;
            a.runOnUiThread(new Runnable(){public void run(){results(a,w,f,null);}});}}.start();
    }
    private static String get(MainActivity a,String url)throws java.io.IOException{
        java.net.HttpURLConnection c=(java.net.HttpURLConnection)new java.net.URL(url).openConnection();
        try{String v="";try{v=a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionName;}catch(Exception e){/* none */}
            c.setConnectTimeout(8000);c.setReadTimeout(10000);c.setUseCaches(false);c.setRequestProperty("User-Agent",Polite.ua(v));c.setRequestProperty("Accept-Language","ko");
            if(c.getResponseCode()!=200)throw new java.io.IOException("HTTP "+c.getResponseCode());
            java.io.InputStream in=c.getInputStream();java.io.ByteArrayOutputStream o=new java.io.ByteArrayOutputStream();byte[] b=new byte[8192];int n;
            try{while((n=in.read(b))>0){o.write(b,0,n);if(o.size()>512*1024)throw new java.io.IOException("too big");}}finally{in.close();}
            return new String(o.toByteArray(),"UTF-8");}
        finally{c.disconnect();}
    }
    /** The places (rows: the navi's, with distance and fuel price; null: Photon's); none or no answer: the words to the navi instead. */
    private static void results(final MainActivity a,final Places.Place w,final List<Places.Place> l,List<String> rows){
        Sheet s=a.dlg(rows!=null?w.name+" · 내비":w.name);
        if(l==null||l.isEmpty()){s.setMessage(l==null?"검색 실패":"결과 없음");
            s.setNegativeButton("닫기",null).setPositiveButton("내비에서 검색",new DialogInterface.OnClickListener(){public void onClick(DialogInterface x,int k){confirm(a,w);}}).show();return;}
        String[] it=new String[l.size()];for(int i=0;i<it.length;i++)it[i]=rows!=null?rows.get(i):row(l.get(i));
        s.setItems(it,new DialogInterface.OnClickListener(){public void onClick(DialogInterface x,int k){confirm(a,l.get(k));}}).setNegativeButton("닫기",null).show();
    }
    /** The place: 보내기 (no car: 연결 시 보내기, kept as 보낼 목적지) and what can be done to it in the kept lists. */
    static void confirm(final MainActivity a,final Places.Place p){
        final List<Places.Place> st=stars(a),rc=recent(a);final int at=Places.find(st,p),inRecent=Places.find(rc,p);
        final List<String> it=new ArrayList<String>();final List<Runnable> act=new ArrayList<Runnable>();
        if(at<0){it.add("☆ 즐겨찾기 추가");act.add(new Runnable(){public void run(){
            if(st.size()>=Places.STARS){a.toast("즐겨찾기 가득 · "+Places.STARS+"개");return;}
            List<Places.Place> l=new ArrayList<Places.Place>(st);l.add(p);put(a,STARS,l);a.toast("즐겨찾기 추가");confirm(a,p);}});}   // at the end: 집 · 회사 stay on top
        else{it.add("이름 바꾸기"+Sheet.OPENS);act.add(new Runnable(){public void run(){rename(a,at);}});
            if(at>0){it.add("맨 위로");act.add(move(a,at,0));it.add("위로");act.add(move(a,at,at-1));}
            if(at<st.size()-1){it.add("아래로");act.add(move(a,at,at+1));}
            it.add("★ 즐겨찾기 해제");act.add(new Runnable(){public void run(){List<Places.Place> l=new ArrayList<Places.Place>(st);l.remove(at);put(a,STARS,l);a.toast("즐겨찾기 해제");open(a);}});}
        if(inRecent>=0){it.add("최근에서 지우기");act.add(new Runnable(){public void run(){List<Places.Place> l=new ArrayList<Places.Place>(rc);l.remove(inRecent);put(a,RECENT,l);open(a);}});}
        Sheet s=a.dlg(at>=0?"★ "+p.name:p.name).setMessage(where(p)+"\n정차 중에만")
            .setItems(it.toArray(new String[0]),new DialogInterface.OnClickListener(){public void onClick(DialogInterface x,int w){act.get(w).run();}})
            .setNegativeButton("닫기",null)
            .setPositiveButton(a.link!=null?"보내기":"연결 시 보내기",new DialogInterface.OnClickListener(){public void onClick(DialogInterface x,int w){go(a,p);}});
        if(p.route&&a.link!=null&&com.veloster.vehicle.PhonePage.wayPoints())   // 경유지: only while the car guides a route and says it takes one (an older car never does)
            s.setNeutralButton("경유지",new DialogInterface.OnClickListener(){public void onClick(DialogInterface x,int w){put(a,RECENT,Places.front(recent(a),p,Places.RECENT));send(a,p,true);}});
        s.show();
    }
    private static Runnable move(final MainActivity a,final int from,final int to){return new Runnable(){public void run(){
        List<Places.Place> l=Places.move(stars(a),from,to);put(a,STARS,l);confirm(a,l.get(Math.max(0,Math.min(l.size()-1,to))));}};}
    private static void rename(final MainActivity a,final int at){
        final List<Places.Place> st=stars(a);if(at>=st.size())return;final Places.Place p=st.get(at);
        final EditText e=new EditText(a);e.setSingleLine();e.setInputType(InputType.TYPE_CLASS_TEXT);e.setText(p.name);e.setSelection(p.name.length());e.setHint("예: 집 · 회사");
        a.dlg("이름 바꾸기").setView(e).setNegativeButton("취소",new DialogInterface.OnClickListener(){public void onClick(DialogInterface x,int w){confirm(a,p);}})
            .setPositiveButton("저장",new DialogInterface.OnClickListener(){public void onClick(DialogInterface x,int w){
                Places.Place n=Places.named(p,e.getText().toString());if(n==null){a.toast("이름 입력");confirm(a,p);return;}
                List<Places.Place> l=new ArrayList<Places.Place>(st);l.set(at,n);put(a,STARS,l);confirm(a,n);}}).show();
    }
    /** 보내기: into 최근 at once (sent or kept), then to the car, or kept as 보낼 목적지 until it connects. */
    private static void go(MainActivity a,Places.Place p){
        put(a,RECENT,Places.front(recent(a),p,Places.RECENT));
        if(a.link==null){offered.kept();List<Places.Place> one=new ArrayList<Places.Place>();one.add(p);put(a,PENDING,one);a.toast("연결 시 보내기");return;}
        send(a,p);
    }
    /** The car connected (MainActivity.linkLoop, on the UI thread): 보낼 목적지 offered once, or sent by itself after 3 s (the
     *  car's first lines in, so it knows its speed: NaviDest takes stopped only). */
    static void linked(final MainActivity a){
        final Places.Place p=pending(a);if(!offered.first(p))return;
        if(a.prefs.getBoolean(AUTO,false)){a.board.postDelayed(new Runnable(){public void run(){Places.Place q=pending(a);if(q!=null&&a.link!=null)send(a,q);}},3000);return;}
        offer(a,p);
    }
    /** 보낼 목적지: 보내기 · 나중에 (connected), 지우기. */
    static void offer(final MainActivity a,final Places.Place p){
        Sheet s=a.dlg("보낼 목적지").setMessage(p.name+"\n"+where(p)+"\n"+(a.link!=null?"정차 중에만":"연결 시 보내기"))
            .setNeutralButton("지우기",new DialogInterface.OnClickListener(){public void onClick(DialogInterface x,int w){a.prefs.edit().remove(PENDING).apply();}});
        if(a.link==null){s.setNegativeButton("닫기",null).show();return;}   // no car: nothing to press but 지우기
        s.setNegativeButton("나중에",null).setPositiveButton("보내기",new DialogInterface.OnClickListener(){public void onClick(DialogInterface x,int w){send(a,p);}}).show();
    }
    private static final java.util.Map<String,Places.Place> sent=new java.util.HashMap<String,Places.Place>();
    static void send(MainActivity a,Places.Place p){send(a,p,false);}
    private static void send(final MainActivity a,Places.Place p,boolean way){
        if(a.link==null){a.toast("연결 끊김 · 전송 안 됨");return;}
        final String id=Long.toHexString(new java.security.SecureRandom().nextLong()|Long.MIN_VALUE);
        synchronized(sent){sent.clear();if(!way)sent.put(id,p);}waiting=id;
        a.send(Places.line(p,id,way));
        a.board.postDelayed(new Runnable(){public void run(){if(id.equals(waiting)){waiting=null;a.toast("차 응답 없음");}}},4000);   // an older car answers nothing
    }
    /** {"ack":"dest","id","r"} from the car (the reader thread). Sent: the same 보낼 목적지 is done. */
    static void ack(final MainActivity a,java.util.Map<String,Object> v){
        Object id=v.get("id"),r=v.get("r");if(!(id instanceof String)||!id.equals(waiting))return;
        waiting=null;final Places.Place p;synchronized(sent){p=sent.remove(id);}
        final String said=Places.result(r instanceof String?(String)r:"");
        a.runOnUiThread(new Runnable(){public void run(){
            Places.Place q=pending(a);if(p!=null&&q!=null&&"내비로 보냄".equals(said)&&q.key().equals(p.key()))a.prefs.edit().remove(PENDING).apply();
            if(said!=null)a.toast(said);}});
    }
    /** 음성 입력: B's line microphone on a rounded S2 face (was the stock ic_btn_speak_now). */
    private static final class Mic extends View {
        private final android.graphics.Paint p=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);private final android.graphics.RectF r=new android.graphics.RectF();
        Mic(android.content.Context c){super(c);}
        @Override protected void drawableStateChanged(){super.drawableStateChanged();invalidate();}
        @Override protected void onDraw(android.graphics.Canvas g){
            float w=getWidth(),h=getHeight(),dp=getResources().getDisplayMetrics().density,cx=w/2,cy=h/2;
            p.setStyle(android.graphics.Paint.Style.FILL);p.setColor(isPressed()?com.veloster.vehicle.Look.S3:com.veloster.vehicle.Look.S2);r.set(0,0,w,h);
            g.drawRoundRect(r,com.veloster.vehicle.Look.R_BTN*dp,com.veloster.vehicle.Look.R_BTN*dp,p);
            p.setStyle(android.graphics.Paint.Style.STROKE);p.setStrokeWidth(2*dp);p.setStrokeCap(android.graphics.Paint.Cap.ROUND);p.setColor(Sheet.col(Sheet.BLUE));
            r.set(cx-4*dp,cy-11*dp,cx+4*dp,cy+3*dp);g.drawRoundRect(r,4*dp,4*dp,p);   // the head
            r.set(cx-8*dp,cy-8*dp,cx+8*dp,cy+6*dp);g.drawArc(r,0,180,false,p);   // the holder
            g.drawLine(cx,cy+6*dp,cx,cy+11*dp,p);g.drawLine(cx-4*dp,cy+11*dp,cx+4*dp,cy+11*dp,p);}
    }
}
