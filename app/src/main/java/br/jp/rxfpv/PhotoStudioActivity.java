package br.jp.rxfpv;

import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Post-processing of a photo explicitly chosen from storage. No connection to live video. */
public final class PhotoStudioActivity extends Activity {
    private static final int PICK=61, SAVE=62;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Bitmap photo;
    private ImageView preview;
    private Grid grid;
    private TextView info;
    private Button open,save;
    private Spinner profiles;
    private CheckBox compare, thirds;
    private boolean busy;
    private volatile boolean destroyed;
    private int exportProfile;
    int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        if(Build.VERSION.SDK_INT<28){
            Toast.makeText(this,"Editor requer Android 9 ou superior.",Toast.LENGTH_LONG).show();finish();return;
        }
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12),dp(12),dp(12),dp(12));root.setBackgroundColor(0xff081018);
        TextView title=new TextView(this);title.setText("RX Drone AI | Estúdio de fotos");title.setTextSize(21);title.setTextColor(0xffeffbff);root.addView(title);
        info=new TextView(this);info.setTextColor(0xffaac0cc);info.setText("Selecione uma foto já salva. Edição local; o original não é alterado.");root.addView(info);
        FrameLayout frame=new FrameLayout(this);
        preview=new ImageView(this);preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        frame.addView(preview,new FrameLayout.LayoutParams(-1,-1));
        grid=new Grid();frame.addView(grid,new FrameLayout.LayoutParams(-1,-1));
        root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));
        profiles=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,new String[]{"Natural","Quente","Frio","Monocromático"});
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);profiles.setAdapter(adapter);
        profiles.setContentDescription("Perfil de cor");root.addView(profiles);
        profiles.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> a,View v,int position,long id){refresh();}
            public void onNothingSelected(AdapterView<?> a){}
        });
        compare=new CheckBox(this);compare.setText("Ver original");compare.setOnCheckedChangeListener((v,c)->refresh());root.addView(compare);
        thirds=new CheckBox(this);thirds.setText("Grade de terços (somente prévia)");thirds.setOnCheckedChangeListener((v,c)->grid.invalidate());root.addView(thirds);
        open=new Button(this);open.setText("Abrir foto");open.setOnClickListener(v->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),PICK));root.addView(open);
        save=new Button(this);save.setText("Salvar nova cópia JPEG");save.setOnClickListener(v->{
            if(photo==null||busy)return;
            exportProfile=profiles.getSelectedItemPosition();
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/jpeg").putExtra(Intent.EXTRA_TITLE,"RX_CINEMA_"+System.currentTimeMillis()+".jpg"),SAVE);
        });root.addView(save);
        setContentView(root);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Insets p=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(dp(12)+p.left,dp(12)+p.top,dp(12)+p.right,dp(12)+p.bottom);return i;
        });
        refresh();
    }
    void refresh(){
        if(preview==null||profiles==null||compare==null||thirds==null||save==null||open==null)return;
        int profile=compare.isChecked()?0:profiles.getSelectedItemPosition();
        preview.setColorFilter(new ColorMatrixColorFilter(PhotoPalette.matrix(profile)));
        save.setEnabled(photo!=null&&!busy);open.setEnabled(!busy);
        profiles.setEnabled(!busy);grid.invalidate();
    }
    void setBusy(boolean value){busy=value;refresh();}
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null||busy)return;
        Uri uri=data.getData();
        if(request==PICK){
            setBusy(true);info.setText("Abrindo foto…");
            worker.execute(()->{
                Bitmap image=null;String failure=null;
                try{
                    image=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),uri),(d,header,src)->{
                        android.util.Size size=header.getSize();
                        int[] target=PhotoPalette.boundedSize(size.getWidth(),size.getHeight());
                        d.setTargetSize(target[0],target[1]);d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    });
                }catch(Exception|OutOfMemoryError e){failure="Não foi possível abrir essa imagem.";}
                Bitmap loaded=image;String error=failure;
                runOnUiThread(()->{
                    if(destroyed)return;
                    if(loaded!=null){photo=loaded;preview.setImageBitmap(photo);compare.setChecked(false);
                        info.setText(photo.getWidth()+" × "+photo.getHeight()+" • cópia limitada a 1600 px no lado maior.");}
                    else info.setText(error==null?"Foto indisponível.":error);
                    setBusy(false);
                });
            });
        }else if(request==SAVE&&photo!=null){
            Bitmap input=photo;int profile=exportProfile;
            setBusy(true);info.setText("Exportando cópia…");
            worker.execute(()->{
                String status="Cópia JPEG salva no local escolhido.";
                Bitmap out=null;
                try{
                    out=Bitmap.createBitmap(input.getWidth(),input.getHeight(),Bitmap.Config.ARGB_8888);
                    Canvas c=new Canvas(out);c.drawColor(Color.BLACK);
                    Paint p=new Paint(Paint.FILTER_BITMAP_FLAG);
                    p.setColorFilter(new ColorMatrixColorFilter(PhotoPalette.matrix(profile)));c.drawBitmap(input,0,0,p);
                    try(OutputStream os=getContentResolver().openOutputStream(uri,"w")){
                        if(os==null||!out.compress(Bitmap.CompressFormat.JPEG,95,os))throw new IOException("Falha ao gravar");
                    }
                }catch(Exception|OutOfMemoryError e){status="Falha ao salvar. O destino pode conter arquivo incompleto.";}
                finally{if(out!=null)out.recycle();}
                String message=status;
                runOnUiThread(()->{if(!destroyed){info.setText(message);setBusy(false);}});
            });
        }
    }
    final class Grid extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Grid(){super(PhotoStudioActivity.this);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas c){
            if(photo==null||thirds==null||!thirds.isChecked()||getWidth()==0||getHeight()==0)return;
            float scale=Math.min(getWidth()/(float)photo.getWidth(),getHeight()/(float)photo.getHeight());
            float w=photo.getWidth()*scale,h=photo.getHeight()*scale,x=(getWidth()-w)/2,y=(getHeight()-h)/2;
            p.setColor(0xbfffffff);p.setStrokeWidth(dp(1));
            for(int i=1;i<3;i++){c.drawLine(x+w*i/3,y,x+w*i/3,y+h,p);c.drawLine(x,y+h*i/3,x+w,y+h*i/3,p);}
        }
    }
    @Override protected void onDestroy(){destroyed=true;worker.shutdown();super.onDestroy();}
}
