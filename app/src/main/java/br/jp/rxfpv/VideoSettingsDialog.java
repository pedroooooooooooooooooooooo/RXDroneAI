package br.jp.rxfpv;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import java.util.function.Consumer;

/** Scrollable settings overlay, without opening another Activity or stopping the FPV session. */
final class VideoSettingsDialog {
    private VideoSettingsDialog(){}
    static VideoOptions load(SharedPreferences p){
        try{return new VideoOptions(p.getInt("scale",2),p.getInt("sharpness",34),p.getInt("brightness",0),
            p.getInt("contrast",100),p.getInt("saturation",100),p.getBoolean("fill",false),p.getInt("codec",0),p.getInt("quality",1),p.getInt("noise",12));}
        catch(ClassCastException e){return VideoOptions.defaults();}
    }
    static void save(SharedPreferences p,VideoOptions o){
        p.edit().putInt("scale",o.scale).putInt("sharpness",o.sharpness).putInt("brightness",o.brightness)
            .putInt("contrast",o.contrast).putInt("saturation",o.saturation).putBoolean("fill",o.fill)
            .putInt("codec",o.codec).putInt("quality",o.quality).putInt("noise",o.noise).apply();
    }
    static void show(MainActivity a,VideoOptions opts,int width,int height,Consumer<VideoOptions> apply){
        boolean measured=width>0&&height>0;
        final int w=measured?width:1280,h=measured?height:720;
        LinearLayout body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(a.dp(18),0,a.dp(18),a.dp(16));
        ScrollView scroll=new ScrollView(a);scroll.setFillViewport(false);scroll.addView(body);
        TextView source=a.label("Entrada: JPEG/MJPEG · "+(measured?w+" × "+h:"resolução ao conectar")+"\nO formato da câmera não será alterado.",13,MainActivity.MUTED);
        body.addView(source);
        heading(a,body,"VISUALIZAÇÃO");
        Spinner scale=choice(a,body,"Resolução de processamento",new String[]{"Original / sem upscaling","Full HD bilinear","Full HD adaptativo"},opts.scale);
        SeekBar sharp=slider(a,body,"Nitidez adaptativa",0,70,opts.sharpness,"%");
        SeekBar noise=slider(a,body,"Redução de ruído (espacial)",0,50,opts.noise,"%");
        scale.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int position,long id){sharp.setEnabled(position==VideoOptions.ADAPTIVE);noise.setEnabled(position==VideoOptions.ADAPTIVE);}
            public void onNothingSelected(AdapterView<?> p){}
        });
        sharp.setEnabled(opts.scale==VideoOptions.ADAPTIVE);noise.setEnabled(opts.scale==VideoOptions.ADAPTIVE);
        Spinner fill=choice(a,body,"Proporção da imagem",new String[]{"Ajustar · mostrar imagem inteira","Preencher · recorte central"},opts.fill?1:0);
        heading(a,body,"COR E LUMINOSIDADE");
        SeekBar bright=slider(a,body,"Brilho digital",-20,20,opts.brightness,"%");
        SeekBar contrast=slider(a,body,"Contraste",70,130,opts.contrast,"%");
        SeekBar sat=slider(a,body,"Saturação",0,150,opts.saturation,"%");
        AlertDialog d=new AlertDialog.Builder(a).setTitle("Opções avançadas de vídeo").setView(scroll)
            .setPositiveButton("Aplicar",null).setNegativeButton("Cancelar",null)
            .setNeutralButton("Restaurar padrão",(dialog,which)->apply.accept(VideoOptions.defaults())).create();
        d.setOnShowListener(dialog->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            VideoOptions result=new VideoOptions(scale.getSelectedItemPosition(),sharp.getProgress(),bright.getProgress()-20,
                contrast.getProgress()+70,sat.getProgress(),fill.getSelectedItemPosition()==1,opts.codec,opts.quality,noise.getProgress());
            apply.accept(result);d.dismiss();
        }));
        d.show();
        // Keep a wide, scrollable native dialog in landscape.
        Window win=d.getWindow();
        if(win!=null){int available=a.getResources().getDisplayMetrics().widthPixels;win.setLayout(Math.min(available-a.dp(32),a.dp(650)),-2);}
    }
    static void heading(MainActivity a,LinearLayout body,String text){
        TextView t=a.label(text,12,MainActivity.MINT);t.setTypeface(null,android.graphics.Typeface.BOLD);t.setPadding(a.dp(10),a.dp(12),a.dp(10),a.dp(4));body.addView(t);
    }
    private static Spinner choice(MainActivity a,LinearLayout body,String title,String[] values,int selected){
        body.addView(a.label(title,14,MainActivity.WHITE));
        Spinner spinner=new Spinner(a,Spinner.MODE_DROPDOWN);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(a,android.R.layout.simple_spinner_item,values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);spinner.setSelection(Math.min(values.length-1,Math.max(0,selected)));
        spinner.setContentDescription(title);spinner.setMinimumHeight(a.dp(44));body.addView(spinner,new LinearLayout.LayoutParams(-1,-2));
        return spinner;
    }
    private static SeekBar slider(MainActivity a,LinearLayout body,String title,int min,int max,int value,String unit){
        TextView t=a.label(title+" · "+value+unit,14,MainActivity.WHITE);body.addView(t);
        SeekBar bar=new SeekBar(a);bar.setMax(max-min);bar.setProgress(value-min);bar.setContentDescription(title);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar seek,int progress,boolean fromUser){t.setText(title+" · "+(min+progress)+unit);}
            public void onStartTrackingTouch(SeekBar seek){}
            public void onStopTrackingTouch(SeekBar seek){}
        });
        body.addView(bar,new LinearLayout.LayoutParams(-1,-2));return bar;
    }
}
