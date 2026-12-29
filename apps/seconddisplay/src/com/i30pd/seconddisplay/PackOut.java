package com.i30pd.seconddisplay;

import com.veloster.vehicle.BtUpdate;
import com.veloster.vehicle.EnginePackIn;
import com.veloster.vehicle.ModelPack;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** A release file the phone fetches and sends to the car, which has no internet: 녹음 엔진음 음원팩 (from upstream 1fbe28d3, 설정 →
 *  소리: NEMESIS recordings, AGPL-3.0, its license and SOURCE.json inside) and 벨로스터 3D 모델 (ModelPack, 설정 → 화면 · 밤: CC
 *  BY-NC-SA 4.0, used on this phone too). Neither is in this app. Kept only when it is the pinned size and SHA-256, sent over
 *  the link (PackIn has the protocol and the car's checks), one part at a time. Nothing is fetched or sent without a tap. */
final class PackOut {
    static final PackOut ENGINE=new PackOut("pack","vn-engine-nemesis-v1.zip",EnginePackIn.SHA,EnginePackIn.SIZE,new String[]{EnginePackIn.URL},"녹음 엔진음 음원팩",
        "받기 · 2.1 MB","NEMESIS 녹음 6종 · 2.1 MB\nAGPL-3.0 · 원작 릴리스에서 받기\n인터넷 필요","음원팩 받음","차에 음원팩 넣음"),
        MODEL=new PackOut("model",ModelPack.NAME,ModelPack.SHA,ModelPack.SIZE,ModelPack.URLS,"벨로스터 3D 모델",
        "받기 · 2.0 MB","Ddiaz Design · CC BY-NC-SA 4.0 (비영리)\n앱과 별도 라이선스 · 폰과 차에서 사용\n2.0 MB · 인터넷 필요","3D 모델 받음","차에 3D 모델 넣음");
    static final int PART=6144;
    private final String cmd,file,sha,title,get,about,got,sent;private final int size;private final String[] urls;
    private PackOut(String cmd,String file,String sha,int size,String[] urls,String title,String get,String about,String got,String sent){
        this.cmd=cmd;this.file=file;this.sha=sha;this.size=size;this.urls=urls;this.title=title;this.get=get;this.about=about;this.got=got;this.sent=sent;}
    /** What the row says while something runs ("" idle). */
    volatile String busy="";
    /** The car's answer to ask: 1 has it, 0 not, -1 not known (no car yet, or an older car that does not answer). */
    volatile int carHas=-1;
    private final LinkedBlockingQueue<Map<String,Object>> acks=new LinkedBlockingQueue<Map<String,Object>>();
    /** Another car linked: neither answer is known. */
    static void linked(){ENGINE.carHas=MODEL.carHas=-1;}
    /** The car's answer, when v is one. */
    static boolean answer(MainActivity a,Map<String,Object> v){
        PackOut p=v==null?null:"pack".equals(v.get("ack"))?ENGINE:"model".equals(v.get("ack"))?MODEL:null;if(p!=null)p.ack(a,v);return p!=null;}

    File file(MainActivity a){return new File(a.getFilesDir(),file);}
    boolean kept(MainActivity a){return file(a).length()==size;}   // its sha256 was checked before it was kept
    /** The row's value. */
    String state(MainActivity a){
        if(!busy.isEmpty())return busy;
        if(!kept(a)&&(this==MODEL||carHas!=1))return get;   // the model: for this phone's own 내 차 too
        if(carHas==1)return "차에 있음";
        return a.link!=null?"차로 보내기":"폰에 있음 · 연결 시 보내기";
    }
    /** Ask the car whether it has the pack (when the row is built with a car). */
    void ask(MainActivity a){if(a.link!=null&&busy.isEmpty())a.send("{\"cmd\":\""+cmd+"\",\"a\":\"ask\"}");}
    /** {"ack":"pack",..} from the car (the reader thread). */
    void ack(final MainActivity a,Map<String,Object> v){
        if(!busy.isEmpty()){acks.offer(v);return;}
        if("idle".equals(v.get("r"))){Object h=v.get("have");int was=carHas;carHas=h instanceof Number&&((Number)h).intValue()==1?1:0;
            if(was!=carHas)refresh(a);}
    }
    /** The open 설정 group again (its rows only: the scroll stays). */
    static void refresh(final MainActivity a){a.runOnUiThread(new Runnable(){public void run(){if(a.screen!=null)a.screen.refresh();if(a.board!=null)a.board.invalidate();}});}
    private void progress(MainActivity a,String what,long done){String was=busy;busy=what+" "+done*100/size/5*5+" %";if(!busy.equals(was))refresh(a);}
    void tap(final MainActivity a){
        if(!busy.isEmpty()){a.toast(busy);return;}
        if(!kept(a)){
            a.dlg(title).setMessage(about)
                .setNegativeButton("취소",null).setPositiveButton("받기",new android.content.DialogInterface.OnClickListener(){
                    public void onClick(android.content.DialogInterface x,int w){fetch(a);}}).show();return;}
        if(a.link==null){a.toast("차 연결 시 보내기");return;}
        if(carHas==1){a.dlg(title).setMessage("차에 있음").setNegativeButton("닫기",null)
            .setPositiveButton("다시 보내기",new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface x,int w){send(a);}}).show();return;}
        send(a);
    }
    private void fetch(final MainActivity a){
        if(!a.online()){a.toast("인터넷 필요");return;}
        busy="받는 중";refresh(a);
        new Thread(cmd+"-get"){public void run(){String said;
            try{byte[] b=null;
                for(int i=0;b==null;i++)try{b=get(a,urls[i]);if(b.length!=size||!sha.equals(sha(b)))throw new IOException("sha256");}   // the next address, the last one's failure
                    catch(IOException e){b=null;if(i==urls.length-1)throw e;}
                File t=new File(a.getFilesDir(),file+".new");FileOutputStream o=new FileOutputStream(t);try{o.write(b);}finally{o.close();}
                if(!t.renameTo(file(a)))throw new IOException("rename");
                if(PackOut.this==MODEL)ModelPack.use(a.getFilesDir());   // 내 차 on this phone
                said=got;}
            catch(IOException|RuntimeException e){android.util.Log.i(MainActivity.TAG,cmd+" get: "+e);said="받기 실패";}
            busy="";a.toast(said);refresh(a);}}.start();
    }
    private byte[] get(MainActivity a,String url)throws IOException{
        java.net.HttpURLConnection c=(java.net.HttpURLConnection)new java.net.URL(url).openConnection();
        try{c.setConnectTimeout(10000);c.setReadTimeout(20000);c.setInstanceFollowRedirects(true);
            if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());
            InputStream in=c.getInputStream();java.io.ByteArrayOutputStream o=new java.io.ByteArrayOutputStream(size);byte[] b=new byte[16384];int n;
            try{while((n=in.read(b))>0){o.write(b,0,n);if(o.size()>size)throw new IOException("too big");
                progress(a,"받는 중",o.size());}}finally{in.close();}
            return o.toByteArray();}
        finally{c.disconnect();}
    }
    static String sha(byte[] b){
        try{StringBuilder s=new StringBuilder();for(byte v:java.security.MessageDigest.getInstance("SHA-256").digest(b))s.append(String.format(java.util.Locale.US,"%02x",v&255));return s.toString();}
        catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    /** One part, then its answer: the car says how far it has (a resume, or back to it after a gap). */
    private void send(final MainActivity a){
        busy="보내는 중";acks.clear();refresh(a);
        new Thread(cmd+"-send"){public void run(){String said="보내기 실패";
            try{RandomAccessFile f=new RandomAccessFile(file(a),"r");
                try{Map<String,Object> v=say(a,"{\"cmd\":\""+cmd+"\",\"a\":\"begin\",\"sha\":\""+sha+"\",\"size\":"+size+"}",8);
                    byte[] b=new byte[PART];long at=got(v);
                    while(v!=null&&"recv".equals(v.get("r"))&&at<size&&a.link!=null){
                        int n=(int)Math.min(PART,size-at);f.seek(at);f.readFully(b,0,n);
                        v=say(a,"{\"cmd\":\""+cmd+"\",\"a\":\"part\",\"o\":"+at+",\"d\":\""+BtUpdate.b64(b,0,n)+"\"}",10);at=got(v);
                        progress(a,"보내는 중",Math.max(0,at));}
                    if(at==size){busy="차에서 확인 중";refresh(a);v=say(a,"{\"cmd\":\""+cmd+"\",\"a\":\"end\"}",60);}
                    if(v!=null&&"done".equals(v.get("r"))){carHas=1;said=sent;}
                    else android.util.Log.i(MainActivity.TAG,cmd+" send: "+v);}
                finally{f.close();}}
            catch(IOException|InterruptedException|RuntimeException e){android.util.Log.i(MainActivity.TAG,cmd+" send: "+e);}
            busy="";a.toast(said);refresh(a);}}.start();
    }
    private Map<String,Object> say(MainActivity a,String line,int seconds)throws InterruptedException{
        acks.clear();a.send(line);return acks.poll(seconds,TimeUnit.SECONDS);
    }
    private static long got(Map<String,Object> v){Object g=v==null?null:v.get("got");return g instanceof Number?((Number)g).longValue():-1;}
}
