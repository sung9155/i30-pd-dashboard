package com.veloster.vehicle;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.SystemClock;

/** Passive subscription to the same OEM broadcasts consumed by the home widget. */
public final class MediaReceiver extends BroadcastReceiver {
    private static final String MODE_CHANGED="com.hkmc.intent.action.MODE_CHANGED";
    /** The stock audio off by its key, or its playing device gone (ModeManager notifyAVOff / notifyAVOn): no MODE_CHANGED comes with the first. */
    private static final String AV_OFF="com.hkmc.intent.action.AV_DISABLED",AV_ON="com.hkmc.intent.action.AV_ENABLED";
    private final MediaState state;
    private Context registered;
    // 카세트 화면이 보이는 동안 (from upstream 348d43ee): 들어올 때·돌아올 때·소스가 바뀔 때 지금 곡을 다시 묻고, 1.5초 안에 제목이
    // 안 오면 한 번 더. 재생 중 주기적으로 묻지는 않음.
    private boolean cassette;
    private android.os.Handler handler;
    private final Runnable retry=new Runnable(){public void run(){if(cassette&&registered!=null&&state.titleMissing())ask(registered);}};
    private void askAgainSoon(){
        if(!cassette||registered==null)return;
        if(handler==null)handler=new android.os.Handler(android.os.Looper.getMainLooper());
        handler.removeCallbacks(retry);handler.postDelayed(retry,1500);
    }
    /** VehicleDash: the 카세트 screen came into view (or left it). */
    public void cassetteVisible(boolean visible){
        if(cassette==visible)return;
        cassette=visible;
        if(handler!=null)handler.removeCallbacks(retry);
        if(visible&&registered!=null){ask(registered);askAgainSoon();}
    }
    public MediaReceiver(MediaState state){this.state=state;}
    // The BT song's name to the car's cluster while 곡 바뀜 알림 is off on the dashboard (MediaControl.clusterSong). song: the last title
    // seen, null: none since we came up or the source changed. The first one then is not sent: the stock app sent that itself.
    private volatile boolean front;private volatile String song;
    private static final long SONG_MS=700,SONG_WAIT_MS=3000;   // the stock band, if any, is up by then · a call or guidance: looked at again
    private Runnable songJob;
    /** VehicleDash: the dashboard is (not) what the driver looks at. */
    void front(boolean on){if(front==on)return;front=on;if(!on)songDrop();}
    private void songDrop(){if(songJob!=null)handler.removeCallbacks(songJob);songJob=null;}
    private void songSeen(Intent i){
        if(i.getBooleanExtra("invisible",false)){if(song!=null)song="";songDrop();return;}   // no track: the stock app cleared the name
        String title=i.getStringExtra("filename");if(title==null||title.trim().isEmpty()||title.equals(song))return;
        boolean known=song!=null;song=title;songDrop();
        if(known&&front)songLater(title,true);
    }
    private void songLater(final String title,final boolean first){
        if(handler==null)handler=new android.os.Handler(android.os.Looper.getMainLooper());
        songJob=new Runnable(){public void run(){final Runnable me=this;TAGS.execute(new Runnable(){public void run(){
            final Context c=registered;if(!front||c==null||!title.equals(song))return;
            try{
                int r=MediaControl.clusterSong(c,title,first);
                if(r==MediaControl.SONG_WAIT)handler.post(new Runnable(){public void run(){if(songJob==me)songLater(title,false);}});
                else if(r==MediaControl.SONG_SENT)android.util.Log.i("VehicleDash","Cluster: BT song name sent");
            }catch(Exception e){android.util.Log.w("VehicleDash","Cluster song name: "+e);}   // not tried again
            catch(LinkageError e){android.util.Log.w("VehicleDash","Cluster song name: "+e);}
        }});}};
        handler.postDelayed(songJob,first?SONG_MS:SONG_WAIT_MS);
    }
    // 카세트 itself in view: the album of each BT song, once, from the stock AVRCP service (its widget update has none).
    private boolean deck;
    public void deckVisible(boolean visible){if(deck==visible)return;deck=visible;if(visible)readTag();}
    private static final java.util.concurrent.ExecutorService TAGS=java.util.concurrent.Executors.newSingleThreadExecutor();
    /** Once what was asked of it is done (tests). */
    static void idle()throws Exception{TAGS.submit(new Runnable(){public void run(){}}).get();}
    /** The read itself (a test's own). */
    interface TagSource{String[] read(Context c)throws Exception;}
    static TagSource tags=new TagSource(){public String[] read(Context c)throws Exception{return MediaControl.bluetoothAlbum(c);}};
    private void readTag(){
        final Context c=registered;if(!deck||c==null)return;
        final long song=state.tagWanted();if(song==0)return;
        TAGS.execute(new Runnable(){public void run(){
            if(!state.tagStill(song))return;   // skipped on while this one waited
            String[] r=null;try{r=tags.read(c);}catch(Exception e){/* no answer: 카세트 waits for the cover */}catch(LinkageError e){/* the same */}
            state.tag(song,r);
        }});
    }
    /** The stations, FM first; null: none saved, or the table cannot be read (the buttons are not shown). */
    private static int[] stations(Context c){
        android.database.Cursor q=null;
        try{
            q=c.getContentResolver().query(android.net.Uri.parse(RadioPresets.TABLE),new String[]{"band","frequency"},null,null,"band, preset_no");
            if(q==null)return null;
            int[][] rows=new int[Math.min(q.getCount(),200)][];int n=0;
            while(n<rows.length&&q.moveToNext())rows[n++]=new int[]{q.getInt(0),RadioPresets.number(q.getString(1))};
            return RadioPresets.pick(rows);
        }catch(RuntimeException e){android.util.Log.i("VehicleDash","Radio presets not read: "+e.getClass().getSimpleName());return null;}
        finally{if(q!=null)q.close();}
    }
    private long presetsAt=-1;
    /** The stock radio's saved stations, read off the main thread when the radio comes on (now) and, as they may be edited
     *  meanwhile, with its own updates at most every PRESETS_MS. Read only. */
    static final long PRESETS_MS=10000;
    private void readPresets(boolean now){
        final Context c=registered;long t=SystemClock.elapsedRealtime();
        if(c==null||!now&&presetsAt>=0&&t-presetsAt<PRESETS_MS)return;
        presetsAt=t;
        try{TAGS.execute(new Runnable(){public void run(){if(MediaState.RADIO==MediaState.sourceOf(state.snapshot(SystemClock.elapsedRealtime()).source))state.presets(stations(c));}});}
        catch(RuntimeException e){/* shut down */}
    }
    public void start(Context context){
        if(registered!=null)return;
        song=null;
        IntentFilter filter=new IntentFilter();for(String action:MediaState.ACTIONS)filter.addAction(action);
        filter.addAction(MODE_CHANGED);filter.addAction(AV_OFF);filter.addAction(AV_ON);
        try{
            context=context.getApplicationContext();   // the floating window keeps it after the activity is gone
            Intent sticky=context.registerReceiver(this,filter);registered=context;
            // If a producer sent its widget update sticky, the last one comes back here: show the current track at once
            // (upstream 51680d7; whether the OEM producers use sticky broadcasts is unverified, for normal ones this is null).
            if(sticky!=null)onReceive(context,sticky);
            for(String action:MediaState.ACTIONS){Intent last=context.registerReceiver(null,new IntentFilter(action));if(last!=null&&last!=sticky)onReceive(context,last);}
            ask(context);askAgainSoon();
            if(avOff(context))state.off();else currentMode(context);
        }
        catch(RuntimeException e){android.util.Log.e("VehicleDash","Media receiver unavailable",e);}
    }
    private void currentMode(Context context){
        try{
            Class<?> type=Class.forName("com.hkmc.mode.ModeManager");
            Object manager=type.getConstructor(Context.class).newInstance(context);
            state.mode(((Integer)type.getMethod("getCurrentMode").invoke(manager)).intValue());readPresets(true);
        }catch(Exception e){android.util.Log.i("VehicleDash","Initial media mode unavailable; waiting for mode broadcast");}
    }
    /** The audio is off now (getCurrentMode goes on naming the last source). Not known: no. */
    private static boolean avOff(Context context){
        try{
            Class<?> type=Class.forName("com.hkmc.power.MicomPowerManager");
            return Boolean.TRUE.equals(type.getMethod("isAvDisabled").invoke(type.getConstructor(Context.class).newInstance(context)));
        }catch(Exception e){return false;}
    }
    /** The stock home's own requests to send the track again (Launcher2 WidgetAvView): BTAudio's MusicService answers the
     *  first with its art, the BT, iPod, USB and DiPO apps the second with the track (music_carplay_probe.md A-3 1). Sent when
     *  the receiver comes up (the dashboard or the window opened mid-track: the widget broadcasts are not sticky) and when the
     *  AV mode changes (a source switched back keeps its track, but its art went with the mode change). */
    static final String[] ASK={"com.android.launcher.request.albumart","com.hkmc.request.widgetupdate"};
    private static void ask(Context c){
        for(String a:ASK)try{c.sendBroadcast(new Intent(a));}catch(RuntimeException e){android.util.Log.w("VehicleDash","Media ask "+a+": "+e);}
        android.util.Log.i("VehicleDash","Media asked the stock apps for the track and its art");
    }
    /** OEM art into the cache off the main thread (a 200 px PNG, tens of KB). */
    private static final java.util.concurrent.ExecutorService SAVE=java.util.concurrent.Executors.newSingleThreadExecutor();
    static void keep(final String key,final byte[] img){
        final ArtCache c=ArtCache.shared;if(c==null||key.isEmpty()||!ArtCache.image(img))return;
        try{SAVE.execute(new Runnable(){public void run(){if(!c.has(key))c.put(key,img);}});}catch(RuntimeException e){/* shut down */}
    }
    public void stop(){
        if(handler!=null)handler.removeCallbacks(retry);
        songDrop();
        if(registered==null)return;
        try{registered.unregisterReceiver(this);}
        catch(RuntimeException e){android.util.Log.e("VehicleDash","Media receiver detach failed",e);}
        finally{registered=null;}
    }
    public void onReceive(Context context,Intent intent){
        if(intent==null)return;
        if(MODE_CHANGED.equals(intent.getAction())){
            if(intent.hasExtra("com.hkmc.mode.EXTRA_MODE_TYPE")){int m=intent.getIntExtra("com.hkmc.mode.EXTRA_MODE_TYPE",-1);state.mode(m);song=null;songDrop();
                readPresets(true);android.util.Log.i("VehicleDash","Media mode 0x"+Integer.toHexString(m));if(context!=null){ask(context);askAgainSoon();}}
            return;
        }
        if(AV_OFF.equals(intent.getAction())){state.off();song=null;songDrop();android.util.Log.i("VehicleDash","Media off");return;}
        if(AV_ON.equals(intent.getAction())){currentMode(context);ask(context);askAgainSoon();return;}
        int source=MediaState.source(intent.getAction());if(source<0)return;
        try{
            if(source==MediaState.RADIO){Object f=intent.getExtras()==null?null:intent.getExtras().get("frq_total");
                if(state.radio(f,intent.getStringExtra("broad_name"),SystemClock.elapsedRealtime()))readPresets(false);return;}
            if(intent.hasExtra("repeat"))state.playMode(source,Math.max(0,intent.getIntExtra("repeat",0)));   // USB, 내 음악: 랜덤 · 반복
            // Android Auto uses start_time/end_time; the other widget producers use audio_*.
            String position=source==4?"start_time":"audio_current_time";long now=SystemClock.elapsedRealtime();
            String duration=source==4?"end_time":"audio_total_time";MediaState.Snapshot was=MediaLog.on?state.snapshot(now):null;
            state.update(source,intent.hasExtra("filename"),intent.getStringExtra("filename"),
                intent.hasExtra("artist"),intent.getStringExtra("artist"),
                intent.hasExtra(position),intent.getLongExtra(position,-1),
                intent.hasExtra(duration),intent.getLongExtra(duration,-1),
                intent.getBooleanExtra("invisible",false),now);
            if(intent.hasExtra("album"))state.album(source,intent.getStringExtra("album"));
            byte[] raw=intent.getByteArrayExtra("artwork_raw_image");
            state.artwork(source,intent.hasExtra("artwork_uri"),intent.getStringExtra("artwork_uri"),raw,intent.getBooleanExtra("default",false));
            if(raw!=null&&!intent.getBooleanExtra("default",false))keep(state.key(source),raw);
            // BT: no play flag. The stock BTAudio (BluetoothPlayerManager) puts playing_state only on its no-track broadcast
            // (invisible, mostly true), which landed on the blank track and stayed 1: a pause ran the time on, back at each
            // 1 s report (owner 12-21). Its play state is the position's (MediaState: climbing = playing, standing = paused).
            if(source==4&&intent.hasExtra("state")){
                int status=intent.getIntExtra("state",0);state.playbackSure(source,status==2?1:status==1?0:-1,now);   // AA's flag is right: a pause stops the clock at once
            }else if(source!=1&&source!=4&&intent.hasExtra("playstate")){
                // OEM partial widget broadcasts use -1 for an omitted field.
                int status=intent.getIntExtra("playstate",-1);if(status==0||status==1)state.playbackSure(source,status,now);
            }
            if(was!=null)MediaLog.note(source,was,state.snapshot(now),intent.hasExtra(position),intent.getLongExtra(position,-1),intent.getIntExtra("update_key",-1),now);
            if(source==1){readTag();songSeen(intent);}
        }catch(RuntimeException e){android.util.Log.e("VehicleDash","Malformed media update",e);}
    }
}
