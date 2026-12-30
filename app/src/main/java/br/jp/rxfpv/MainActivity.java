package br.jp.rxfpv;

import android.app.*;
import android.content.pm.PackageManager;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.opengl.GLSurfaceView;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public final class MainActivity extends Activity {
    static final int BG=0xff081018, PANEL=0xde132633, WHITE=0xffeffbff, MINT=0xff54e4c2, MUTED=0xffaac0cc, GOLD=0xffffc477, RED=0xffff8078;
    final Handler ui=new Handler(Looper.getMainLooper());
    android.net.wifi.WifiManager.WifiLock wifiLock;
    boolean fullscreen;
    volatile boolean previewPaused,adaptiveLight;
    final BitmapPool bitmapPool=new BitmapPool();
    final StreamGovernor governor=new StreamGovernor();
    int preferredFps=25;
    long prevDecoded,prevBytes;
    volatile double rxRate,decodeRate,displayRate,mbps;
    SharedPreferences videoPrefs;
    VideoOptions videoOptions=VideoOptions.defaults();
    volatile boolean hot,destroyed;
    volatile int generation;
    FpvRenderer renderer;GLSurfaceView gl;
    TextView status,stats,center,help,miniStatus;Button start,enhance,exitFull;
    LinearLayout topPanel,bottomPanel;
    Run current;
    long tickAt,prevShown,prevReceived;
    String timingText="";
    int timingEpoch;
    boolean visible=false;
    static final class Encoded{
        final CameraStream.Frame frame;final long time;final int epoch;
        Encoded(CameraStream.Frame f,long t,int e){frame=f;time=t;epoch=e;}
    }
    final class Run {
        final int id; final Uri uri; final boolean playback;
        final AtomicBoolean stop=new AtomicBoolean();
        final AtomicLong received=new AtomicLong(),discarded=new AtomicLong(),decoded=new AtomicLong(),bytes=new AtomicLong();
        final int targetFps;volatile int attemptFps,ackFps,advertisedFps;volatile boolean fellBack;
        final Object lock=new Object();
        volatile Encoded pending;
        volatile CameraCtp session;volatile InputStream file;
        volatile Thread inputThread,decodeThread;volatile String note="";
        volatile long last,begin;volatile int epoch;
        Run(int id,Uri u){this.id=id;uri=u;playback=u!=null;targetFps=playback?15:preferredFps;attemptFps=targetFps;begin=SystemClock.elapsedRealtime();}
        void offer(Encoded f){
            synchronized(lock){if(pending!=null)discarded.incrementAndGet();pending=f;lock.notifyAll();}
        }
        Encoded take()throws InterruptedException{
            synchronized(lock){while(pending==null&&!stop.get())lock.wait();Encoded f=pending;pending=null;return f;}
        }
        void clear(){synchronized(lock){pending=null;lock.notifyAll();}}
        void close(){
            stop.set(true);clear();
            Thread t=inputThread;if(t!=null)t.interrupt();t=decodeThread;if(t!=null)t.interrupt();
            CameraCtp s=session;InputStream f=file;
            new Thread(()->{if(s!=null)s.close();try{if(f!=null)f.close();}catch(IOException ignored){}},"Fechar fonte").start();
        }
    }
    int dp(float x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
    TextView label(String s,int size,int color){TextView v=new TextView(this);v.setText(s);v.setTextColor(color);v.setTextSize(size);v.setGravity(Gravity.CENTER_VERTICAL);v.setPadding(dp(10),dp(4),dp(10),dp(4));return v;}
    GradientDrawable bg(int col,int r){GradientDrawable x=new GradientDrawable();x.setColor(col);x.setCornerRadius(dp(r));return x;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    Button btn(String s,boolean primary,Runnable action){
        Button b=new Button(this);b.setText(s);b.setTextSize(13);b.setAllCaps(false);b.setTextColor(primary?BG:WHITE);b.setBackgroundTintList(ColorStateList.valueOf(primary?MINT:0xff263d4b));b.setMinHeight(dp(44));b.setMinimumWidth(0);b.setMinWidth(0);
        b.setPadding(dp(10),0,dp(10),0);b.setOnClickListener(v->action.run());return b;
    }
    void flex(LinearLayout row,View b){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1f);p.setMargins(dp(3),0,dp(3),0);row.addView(b,p);}
    void immersive(){
        if(Build.VERSION.SDK_INT>=30){
            getWindow().getInsetsController().hide(WindowInsets.Type.systemBars());
            getWindow().getInsetsController().setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }else getWindow().getDecorView().setSystemUiVisibility(5894|1024|512);
    }
    public void onCreate(Bundle b){
        super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout root=new FrameLayout(this);root.setBackgroundColor(BG);
        try{renderer=new FpvRenderer(this);}catch(IOException e){finish();return;}
        videoPrefs=getSharedPreferences("video_options",MODE_PRIVATE);videoOptions=VideoSettingsDialog.load(videoPrefs);renderer.options=videoOptions;
        preferredFps=CameraCtp.requestedRate(videoPrefs.getInt("target_fps",25));
        gl=new GLSurfaceView(this);gl.setEGLContextClientVersion(2);gl.setRenderer(renderer);gl.setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);root.addView(gl,new FrameLayout.LayoutParams(-1,-1));
        center=label("RX DRONE AI\n\nConecte ao Wi-Fi do L900 Pro SE (sem internet).\nInicie a recepção ou abra seu PCAP.",20,WHITE);center.setGravity(Gravity.CENTER);center.setBackgroundColor(0xe5081018);root.addView(center,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout top=row();topPanel=top;top.setPadding(dp(6),dp(4),dp(6),0);top.setBackgroundColor(PANEL);
        status=label("DESCONECTADO",13,MINT);status.setTypeface(null,android.graphics.Typeface.BOLD);top.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        stats=label("HD → FHD",13,WHITE);stats.setMaxLines(2);stats.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);top.addView(stats,new LinearLayout.LayoutParams(0,-2,1));
        FrameLayout.LayoutParams tp=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP);root.addView(top,tp);
        LinearLayout bottom=new LinearLayout(this);bottomPanel=bottom;bottom.setOrientation(LinearLayout.VERTICAL);bottom.setPadding(dp(6),dp(3),dp(6),dp(5));bottom.setBackgroundColor(PANEL);
        help=label("Bancada • controle físico • somente comandos de câmera",12,GOLD);bottom.addView(help);
        LinearLayout controls=row();bottom.addView(controls);
        start=btn("Conectar",true,()->{if(current!=null)stop("Sessão encerrada");else consent();});flex(controls,start);
        enhance=btn(scaleLabel(),false,()->applyVideo(videoOptions.withScale(videoOptions.scale==VideoOptions.NATIVE?VideoOptions.ADAPTIVE:VideoOptions.NATIVE)));flex(controls,enhance);
        flex(controls,btn("Vídeo",false,this::showVideoOptions));
        flex(controls,btn("Controles",false,this::showControls));
        flex(controls,btn("Tela cheia",false,()->setFullscreen(true)));
        root.addView(bottom,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        exitFull=btn("Sair tela cheia",false,()->setFullscreen(false));exitFull.setVisibility(View.GONE);
        FrameLayout.LayoutParams ep=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END);
        ep.setMargins(dp(6),dp(6),dp(8),dp(8));root.addView(exitFull,ep);
        miniStatus=label("",13,WHITE);miniStatus.setBackground(bg(0xc9081018,8));miniStatus.setVisibility(View.GONE);
        FrameLayout.LayoutParams mp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.START);mp.setMargins(dp(8),dp(8),dp(8),dp(4));root.addView(miniStatus,mp);
        setContentView(root);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets p=i.getInsets(WindowInsets.Type.displayCutout());v.setPadding(p.left,p.top,p.right,p.bottom);return i;});
        immersive();
    }
    void acquireWifiLock(){
        android.net.wifi.WifiManager wifi=getApplicationContext().getSystemService(android.net.wifi.WifiManager.class);
        if(wifi==null)return;
        try{
            int mode=Build.VERSION.SDK_INT>=29?android.net.wifi.WifiManager.WIFI_MODE_FULL_LOW_LATENCY:
                    android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF;
            wifiLock=wifi.createWifiLock(mode,"RXDroneAI:camera");
            wifiLock.acquire();
        }catch(SecurityException e){wifiLock=null;}
    }
    void releaseWifiLock(){
        if(wifiLock!=null && wifiLock.isHeld())wifiLock.release();
        wifiLock=null;
    }
    String scaleLabel(){
        return videoOptions.scale==VideoOptions.NATIVE?"FHD: off":videoOptions.scale==VideoOptions.BILINEAR?"FHD: lin":"FHD: auto";
    }
    void applyVideo(VideoOptions next){
        videoOptions=next;renderer.options=next;VideoSettingsDialog.save(videoPrefs,next);
        if(enhance!=null)enhance.setText(scaleLabel());gl.requestRender();
    }
    void showVideoOptions(){
        boolean fresh=current!=null && renderer.hasRecentFrame(current.id,current.epoch,SystemClock.elapsedRealtime());
        VideoSettingsDialog.show(this,videoOptions,fresh?renderer.shownW:0,fresh?renderer.shownH:0,this::applyVideo);
    }
    void setFullscreen(boolean enabled){
        fullscreen=enabled;topPanel.setVisibility(enabled?View.GONE:View.VISIBLE);
        bottomPanel.setVisibility(enabled?View.GONE:View.VISIBLE);
        exitFull.setVisibility(enabled?View.VISIBLE:View.GONE);
        updateMiniStatus();immersive();gl.requestRender();
    }
    void updateMiniStatus(){
        if(miniStatus==null)return;
        if(!fullscreen){miniStatus.setVisibility(View.GONE);return;}
        Run r=current;
        String note=r==null?"":r.playback?"REPLAY":Math.round(rxRate)+" RX · "+Math.round(displayRate)+" tela FPS";
        if(previewPaused){if(!note.isEmpty())note+="  |  ";note+="Prévia pausada";}
        if(hot){if(!note.isEmpty())note+="  |  ";note+="Temperatura alta";}
        miniStatus.setText(note);miniStatus.setTextColor(hot?GOLD:WHITE);
        miniStatus.setVisibility(note.isEmpty()?View.GONE:View.VISIBLE);
    }
    @Override public void onBackPressed(){if(fullscreen)setFullscreen(false);else super.onBackPressed();}
    String connectionLine(Run r){
        if(r.playback)return "Replay · não ao vivo · "+r.discarded.get()+" descartes";
        return "Meta "+r.targetFps+" · câmera "+(r.ackFps>0?r.ackFps+" FPS":"não informou")+(r.fellBack?" · retorno a 15":"")+" · "+r.discarded.get()+" descartes locais";
    }
    void setPreviewPaused(boolean pause){
        if(current==null)return;
        previewPaused=pause;renderer.paused=pause;renderer.latest.set(null);
        center.setVisibility(View.VISIBLE);center.setText(pause?"PRÉVIA PAUSADA\nA câmera continua conectada.":"Retomando vídeo…");
        updateMiniStatus();gl.requestRender();
    }
    void showControls(){OperatorPanel.show(this);}
    void openWifi(){
        if(current!=null)stop("Sessão encerrada");startActivity(new Intent(android.provider.Settings.ACTION_WIFI_SETTINGS));
    }
    void openReplay(){
        if(current!=null)return;
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),10);}
        catch(RuntimeException e){center.setText("Seletor de arquivos indisponível");}
    }
    void setPreferredFps(int fps){
        preferredFps=CameraCtp.requestedRate(fps);
        videoPrefs.edit().putInt("target_fps",preferredFps).apply();
        Toast.makeText(this,"Meta "+preferredFps+" FPS · vale na próxima conexão",Toast.LENGTH_LONG).show();
    }
    void consent(){
        new AlertDialog.Builder(this).setTitle("Recepção experimental do L900")
            .setMessage("Inicia a transmissão pelo protocolo da câmera. Não envia comandos de voo. Internet não é necessária. Feche o RxDrone original e confirme que o Wi-Fi é o da aeronave. Primeiro teste com motores desligados; não use a prévia experimental para pilotar.")
            .setNegativeButton("Cancelar",null).setPositiveButton("Testar vídeo",(d,w)->begin(null)).show();
    }
    public void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==10&&result==RESULT_OK&&data!=null&&data.getData()!=null&&"content".equals(data.getData().getScheme()))begin(data.getData());
    }
    void begin(Uri u){
        if(current!=null||destroyed)return;
        int id=++generation;previewPaused=false;renderer.paused=false;adaptiveLight=false;renderer.light=false;governor.reset();renderer.session=id;renderer.latest.set(null);
        Run r=new Run(id,u);current=r;start.setText("Parar");
        if(!r.playback)acquireWifiLock();
        setFullscreen(true);
        r.note=u==null?"Abrindo canal de vídeo…":"Abrindo captura local…";
        center.setText(r.note);center.setVisibility(View.VISIBLE);
        timingText="";tickAt=SystemClock.elapsedRealtime();prevShown=renderer.drawn;prevReceived=prevDecoded=prevBytes=0;rxRate=decodeRate=displayRate=mbps=0;
        r.decodeThread=new Thread(()->decodeLoop(r),"Decodificação JPEG");
        r.inputThread=new Thread(()->readLoop(r),"Recepção de vídeo");
        r.decodeThread.start();r.inputThread.start();gl.requestRender();
    }
    void readLoop(Run r){
        int retries=0;boolean fallbackUsed=false;
        while(!r.stop.get()){
            long before=r.received.get();boolean mayFallback=false;String end=r.playback?"Fim do replay":"Fonte encerrada";
            try {
                InputStream raw;
                if(r.playback) {
                    InputStream f=getContentResolver().openInputStream(r.uri);if(f==null)throw new IOException("Arquivo indisponível");r.file=f;
                    try{raw=new PcapVideo(f);}catch(IOException e){f.close();throw e;}
                }else{
                    r.note="Localizando Wi-Fi do drone (sem internet)…";
                    CameraCtp s=Net.camera(this);r.session=s;if(r.stop.get()){s.close();return;}
                    raw=s.start(msg->r.note=msg,r.attemptFps);mayFallback=true;r.ackFps=s.acknowledgedFps;r.advertisedFps=s.advertisedFps;
                }
                try(InputStream in=raw){
                    if(r.stop.get())return;
                    CameraStream camera=new CameraStream(in);r.note=r.playback?"REPLAY • não ao vivo":"Aguardando primeiro quadro";
                    while(!r.stop.get()){
                        CameraStream.Frame f=camera.next();if(f==null)break;
                        long t=SystemClock.elapsedRealtime();r.last=t;r.received.incrementAndGet();r.bytes.addAndGet(f.jpeg.length);r.offer(new Encoded(f,t,r.epoch));
                        if(r.playback)Thread.sleep(174);
                    }
                }
            }catch(InterruptedException ex){return;}
            catch(CameraCtp.StreamStartException ex){mayFallback=true;end=ex.getMessage();}
            catch(SocketTimeoutException ex){mayFallback=r.received.get()==before;end=r.session!=null&&r.session.failure!=null?r.session.failure:"Câmera iniciou, mas não entregou quadros no prazo";}
            catch(IOException ex){String m=ex.getMessage();end=r.session!=null&&r.session.failure!=null?r.session.failure:m==null?"Falha de leitura":m;if(r.playback&&r.received.get()>0&&ex instanceof EOFException)end="Fim do replay (registro final incompleto)";}
            catch(RuntimeException|OutOfMemoryError e){end="Falha de recepção";}
            finally{CameraCtp s=r.session;r.session=null;if(s!=null)s.close();r.file=null;}
            if(r.stop.get())return;
            if(!r.playback&&CameraCtp.canFallback(r.attemptFps,fallbackUsed,mayFallback,r.received.get()>before)){
                // Only camera stream negotiation/failure: do not retry rejected APP_ACCESS or other access errors.
                fallbackUsed=true;r.fellBack=true;r.attemptFps=15;r.ackFps=0;
                r.epoch++;r.clear();
                renderer.latest.set(null);r.last=0;r.begin=SystemClock.elapsedRealtime();r.note="Taxa experimental indisponível; tentando 15 FPS compatível…";gl.requestRender();
                try{Thread.sleep(900);}catch(InterruptedException e){return;}continue;
            }
            if(!r.playback&&r.received.get()>before&&retries++<2){
                r.epoch++;r.clear();renderer.latest.set(null);gl.requestRender();r.last=0;r.begin=SystemClock.elapsedRealtime();r.note="Reconectando vídeo…";
                try{Thread.sleep(1700);}catch(InterruptedException e){return;}continue;
            }
            final String msg=end;
            ui.post(()->{if(current==r)stop(msg);});return;
        }
    }
    void decodeLoop(Run r){
        try{android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY);}catch(RuntimeException ignored){}
        while(!r.stop.get()){
            Picture p=null;
            try{
                Encoded x=r.take();if(x==null||r.stop.get())return;
                if(previewPaused)continue;
                if(SystemClock.elapsedRealtime()-x.time>220){r.discarded.incrementAndGet();continue;}
                CameraStream.Frame f=x.frame;Bitmap b=bitmapPool.decode(f);
                if(b==null||b.getWidth()!=f.width||b.getHeight()!=f.height){bitmapPool.give(b);r.discarded.incrementAndGet();continue;}
                p=new Picture(b,f.index,x.time,r.id,x.epoch,bitmapPool);
                if(r.stop.get()||x.epoch!=r.epoch||r.id!=generation||SystemClock.elapsedRealtime()-x.time>350){r.discarded.incrementAndGet();continue;}
                r.decoded.incrementAndGet();
                if(!previewPaused){
                    renderer.latest.set(p);
                    if(r.stop.get()||r.id!=generation||x.epoch!=r.epoch||previewPaused){renderer.latest.clearIf(p);continue;}
                    gl.requestRender();
                }
            }catch(InterruptedException e){return;}
            catch(RuntimeException|OutOfMemoryError e){ui.post(()->{if(current==r)stop("Falha no decodificador JPEG");});return;}
            finally{if(p!=null)p.release();}
        }
    }
    void stop(String why){
        releaseWifiLock();setFullscreen(false);previewPaused=false;renderer.paused=false;adaptiveLight=false;renderer.light=false;governor.reset();
        Run r=current;if(r!=null){current=null;r.close();}
        renderer.session=++generation;renderer.latest.set(null);
        start.setText("Conectar");center.setText(why+"\n\nWi-Fi do drone não precisa de internet.\nControle físico independente.");center.setVisibility(View.VISIBLE);
        status.setText("DESCONECTADO");status.setTextColor(GOLD);stats.setText("Sem vídeo");updateMiniStatus();gl.requestRender();
    }
    final Runnable heartbeat=new Runnable(){public void run(){
        if(!visible||destroyed)return;
        long now=SystemClock.elapsedRealtime();
        if(Build.VERSION.SDK_INT>=29){hot=getSystemService(PowerManager.class).getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_SEVERE;if(renderer.thermal!=hot){renderer.thermal=hot;gl.requestRender();}}
        Run r=current;
        if(r!=null){
            int epoch=r.epoch;
            boolean fresh=!previewPaused&&renderer.hasRecentFrame(r.id,epoch,now);
            center.setVisibility(fresh?View.GONE:View.VISIBLE);
            if(previewPaused){center.setText("PRÉVIA PAUSADA\n\n"+(r.last>0&&now-r.last<1500?"A câmera está enviando quadros.":"Sem quadros recentes da câmera.")+"\nRetome em Controles.");}
            else if(!fresh){center.setText(!renderer.ready&&!renderer.fault.isEmpty()?renderer.fault:r.last==0?r.note:"SEM IMAGEM RECENTE");gl.requestRender();}
            status.setText(previewPaused?"PRÉVIA PAUSADA":r.playback?"REPLAY · CAPTURA":fresh?"VÍDEO DIRETO · BANCADA":"AGUARDANDO VÍDEO");
            status.setTextColor(fresh?MINT:GOLD);
            if(now-tickAt>=1000){
                long dt=now-tickAt,d=renderer.drawn,rec=r.received.get(),dec=r.decoded.get(),bytes=r.bytes.get();
                rxRate=Math.max(0,(rec-prevReceived)*1000.0/dt);
                decodeRate=Math.max(0,(dec-prevDecoded)*1000.0/dt);
                displayRate=Math.max(0,(d-prevShown)*1000.0/dt);
                mbps=Math.max(0,(bytes-prevBytes)*8.0/dt/1000);
                adaptiveLight=governor.update(rxRate,decodeRate,displayRate,fresh?renderer.localMs:0,hot,previewPaused);
                if(renderer.light!=adaptiveLight){renderer.light=adaptiveLight;gl.requestRender();}
                FrameTiming.Snapshot latency=renderer.timing.snapshot(r.id,epoch);
                timingEpoch=epoch;
                timingText=fresh&&latency.count>=5?" · local p95 "+latency.p95+" ms":"";
                stats.setText((fresh?renderer.shownW+"×"+renderer.shownH+" → "+renderer.outputW+"×"+renderer.outputH:"Sem prévia")+"\n"+
                    Math.round(rxRate)+" rx · "+Math.round(decodeRate)+" dec · "+Math.round(displayRate)+" tela FPS");
                prevShown=d;prevReceived=rec;prevDecoded=dec;prevBytes=bytes;tickAt=now;
            }
            help.setText(hot?"Carga térmica alta • filtros e FHD em pausa":!renderer.fault.isEmpty()?renderer.fault:adaptiveLight?"Modo fluidez · resolução original":connectionLine(r)+(fresh&&timingEpoch==epoch?timingText:""));
            if(now-(r.last>0?r.last:r.begin)>(r.last>0?10000:30000))stop("Tempo excedido: "+r.note);
        }
        updateMiniStatus();ui.postDelayed(this,150);
    }};
    @Override public void onWindowFocusChanged(boolean yes){super.onWindowFocusChanged(yes);if(yes)immersive();}
    @Override public void onResume(){super.onResume();if(gl!=null){gl.onResume();visible=true;ui.post(heartbeat);}}
    @Override public void onPause(){visible=false;ui.removeCallbacks(heartbeat);if(current!=null)stop("Sessão encerrada em segundo plano");if(gl!=null)gl.onPause();super.onPause();}
    @Override public void onDestroy(){destroyed=true;if(current!=null)stop("Encerrado");bitmapPool.close();super.onDestroy();}
}
