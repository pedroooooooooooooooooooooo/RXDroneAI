package br.jp.rxfpv;

import android.app.AlertDialog;
import android.graphics.Typeface;
import android.view.View;
import android.view.Window;
import android.widget.*;
import java.util.Locale;

/** Separate operator panel: only proven local/session actions, no flight command widgets. */
final class OperatorPanel {
    private OperatorPanel(){}
    static void show(MainActivity a){
        LinearLayout body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(a.dp(14),0,a.dp(14),a.dp(12));
        ScrollView scroll=new ScrollView(a);scroll.addView(body);
        TextView metrics=a.label("",14,MainActivity.WHITE);body.addView(metrics);
        TextView source=a.label("",12,MainActivity.MUTED);body.addView(source);
        VideoSettingsDialog.heading(a,body,"META DE QUADROS DA CÂMERA");
        RadioGroup rates=new RadioGroup(a);rates.setOrientation(RadioGroup.HORIZONTAL);
        for(int fps:new int[]{15,25,30,60}){
            RadioButton r=new RadioButton(a);r.setId(fps);r.setText(fps+" FPS"+(fps==15?"":" • teste"));r.setTextColor(MainActivity.WHITE);
            r.setTextSize(14);rates.addView(r,new RadioGroup.LayoutParams(0,-2,1));
        }
        rates.check(a.preferredFps);body.addView(rates);
        body.addView(a.label("15 confirmado na captura. 25/30/60 solicitam uma taxa maior; a câmera pode limitar. Teste com motores desligados. A mudança vale na próxima conexão.",12,MainActivity.MUTED));
        VideoSettingsDialog.heading(a,body,"OPERAÇÃO");
        boolean connected=a.current!=null;
        Button pause=a.btn(a.previewPaused?"Retomar prévia":"Pausar prévia",false,()->{});
        pause.setEnabled(connected);
        Button ai=a.btn(a.aiEnabled?"Desligar IA":"Ligar IA",false,()->{});
        LinearLayout first=a.row();a.flex(first,pause);a.flex(first,ai);body.addView(first);
        Button connect=a.btn(connected?"Encerrar vídeo":"Conectar câmera",true,()->{});
        Button wifi=a.btn("Rede Wi-Fi",false,()->{});
        LinearLayout second=a.row();a.flex(second,connect);a.flex(second,wifi);body.addView(second);
        Button replay=a.btn("Reproduzir PCAP",false,()->{});replay.setEnabled(!connected);
        Button point=a.btn("Ponto de pouso",false,()->{});
        LinearLayout third=a.row();a.flex(third,replay);a.flex(third,point);body.addView(third);
        body.addView(a.label("Pausa e encerramento afetam a imagem, não a aeronave. Comandos físicos de voo permanecem no controle original.",12,MainActivity.GOLD));
        android.content.Intent original=a.getPackageManager().getLaunchIntentForPackage("com.rxmap.rxdrone");
        Button manufacturer=null;
        if(original!=null){
            manufacturer=a.btn("Abrir RxDrone do fabricante",false,()->{});
            manufacturer.setEnabled(!connected);body.addView(manufacturer);
            if(connected)body.addView(a.label("Encerre a sessão de vídeo para usar o RxDrone do fabricante.",12,MainActivity.MUTED));
        }
        AlertDialog d=new AlertDialog.Builder(a).setTitle("Central de operação").setView(scroll)
            .setPositiveButton("Salvar meta",(dialog,which)->a.setPreferredFps(rates.getCheckedRadioButtonId()))
            .setNegativeButton("Fechar",null).create();
        if(manufacturer!=null)manufacturer.setOnClickListener(v->{
            d.dismiss();
            try{a.startActivity(original);}catch(android.content.ActivityNotFoundException e){
                Toast.makeText(a,"RxDrone indisponível",Toast.LENGTH_SHORT).show();
            }
        });
        pause.setOnClickListener(v->{d.dismiss();a.setPreviewPaused(!a.previewPaused);});
        ai.setOnClickListener(v->{d.dismiss();a.aiEnabled=!a.aiEnabled;a.report.set(null);Toast.makeText(a,a.aiEnabled?"IA ligada":"IA desligada",Toast.LENGTH_SHORT).show();});
        connect.setOnClickListener(v->{d.dismiss();if(a.current!=null)a.stop("Sessão encerrada");else a.consent();});
        wifi.setOnClickListener(v->{d.dismiss();a.openWifi();});
        replay.setOnClickListener(v->{d.dismiss();a.openReplay();});
        point.setOnClickListener(v->{d.dismiss();a.landing.show();});
        TextView last=a.label("",13,MainActivity.WHITE);body.addView(last);
        Runnable update=new Runnable(){public void run(){
            if(!d.isShowing()||a.destroyed)return;
            String result=a.videoPrefs.getString("last_recording","");
            last.setVisibility(result.isEmpty()?View.GONE:View.VISIBLE);
            if(!result.isEmpty())last.setText("Última gravação\n"+result);
            MainActivity.Run r=a.current;
            if(r==null){
                metrics.setText("Sessão desconectada");source.setText("Conecte-se à rede local criada pelo drone.");
            }else{
                metrics.setText(String.format(Locale.forLanguageTag("pt-BR"),"Recepção %.1f FPS  |  Decodificação %.1f FPS  |  Tela %.1f FPS\nDados JPEG %.2f Mb/s",a.rxRate,a.decodeRate,a.displayRate,a.mbps));
                String lag=a.previewPaused||!a.renderer.hasRecentFrame(r.id,r.epoch,android.os.SystemClock.elapsedRealtime())?"indisponível":a.renderer.localMs+" ms";
                source.setText((r.playback?"REPLAY — não ao vivo":a.connectionLine(r)+Net.signal(a,r.cameraNetwork)+" · anúncio "+(r.advertisedFps>0?r.advertisedFps+" FPS":"não informado"))+
                    "\nTempo local recepção → desenho: "+lag+" (não é latência total)\n"+
                    "Bitmaps reutilizados: "+a.bitmapPool.reused()+" · novos: "+a.bitmapPool.allocated()+
                    (a.adaptiveLight?" · modo fluidez ativo":""));
            }
            pause.setEnabled(r!=null);a.ui.postDelayed(this,500);
        }};
        d.setOnDismissListener(x->a.ui.removeCallbacks(update));
        d.show();a.ui.post(update);
        Window w=d.getWindow();if(w!=null)w.setLayout(Math.min(a.getResources().getDisplayMetrics().widthPixels-a.dp(32),a.dp(670)),-2);
    }
}
