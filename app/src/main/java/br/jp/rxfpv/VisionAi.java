package br.jp.rxfpv;
import android.content.Context;
import android.graphics.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import org.tensorflow.lite.Interpreter;

final class VisionAi implements AutoCloseable {
    static final String[] PT=("pessoa|bicicleta|carro|moto|avião|ônibus|trem|caminhão|barco|semáforo|hidrante|?|placa pare|parquímetro|banco|ave|gato|cão|cavalo|ovelha|vaca|elefante|urso|zebra|girafa|?|mochila|guarda-chuva|?|?|bolsa|gravata|mala|frisbee|esquis|snowboard|bola|pipa|taco|luva|skate|prancha|raquete|garrafa|?|taça|copo|garfo|faca|colher|tigela|banana|maçã|sanduíche|laranja|brócolis|cenoura|cachorro-quente|pizza|rosca|bolo|cadeira|sofá|planta em vaso|cama|?|mesa|?|?|vaso sanitário|?|TV|notebook|mouse|controle remoto|teclado|celular|micro-ondas|forno|torradeira|pia|geladeira|?|livro|relógio|vaso|tesoura|urso de pelúcia|secador|escova").split("[|]");
    final Interpreter interpreter;
    final ByteBuffer model,input=ByteBuffer.allocateDirect(320*320*3).order(ByteOrder.nativeOrder());
    final int[] pix=new int[320*320];
    final Bitmap square=Bitmap.createBitmap(320,320,Bitmap.Config.ARGB_8888);
    final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
    final float[][][] boxes=new float[1][25][4];
    final float[][] cls=new float[1][25],scores=new float[1][25];
    final float[] count=new float[1];
    final Map<Integer,Object> out=new HashMap<>();
    static final class Result {
        final String label;final long at,index;final int session,ms,objects;
        Result(String label,Picture p,int ms,int n){this.label=label;at=p.received;index=p.index;session=p.session;this.ms=ms;objects=n;}
    }
    VisionAi(Context c)throws IOException{
        try(InputStream in=c.getAssets().open("detector.tflite");ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)out.write(b,0,n);
            byte[] bytes=out.toByteArray();model=ByteBuffer.allocateDirect(bytes.length).order(ByteOrder.nativeOrder());model.put(bytes).rewind();
        }
        interpreter=new Interpreter(model,new Interpreter.Options().setNumThreads(2));
        out.put(0,boxes);out.put(1,cls);out.put(2,scores);out.put(3,count);
    }
    Result analyze(Picture p){
        long begin=android.os.SystemClock.elapsedRealtime();
        Bitmap b=p.bitmap;int w=b.getWidth(),h=b.getHeight();
        float k=320f/Math.max(w,h),x=(320-w*k)/2,y=(320-h*k)/2;
        square.eraseColor(Color.rgb(127,127,127));
        new Canvas(square).drawBitmap(b,null,new RectF(x,y,320-x,320-y),paint);
        square.getPixels(pix,0,320,0,0,320,320);
        input.clear();int n=0, sum=0, dark=0;
        for(int i=0;i<pix.length;i++){
            int v=pix[i],r=v>>16&255,g=v>>8&255,bl=v&255;input.put((byte)r).put((byte)g).put((byte)bl);
            int ix=i%320,iy=i/320;if(ix>=x&&ix<320-x&&iy>=y&&iy<320-y){int l=(77*r+150*g+29*bl)>>8;sum+=l;n++;if(l<36)dark++;}
        }
        input.rewind();interpreter.runForMultipleInputsOutputs(new Object[]{input},out);
        StringBuilder s=new StringBuilder();int found=0;
        for(int i=0;i<Math.min(25,count[0]);i++){
            float confidence=scores[0][i];int id=(int)cls[0][i];float[] a=boxes[0][i];
            if(!(confidence>=.5f&&confidence<=1f)||id<0||id>=PT.length||PT[id].equals("?"))continue;
            if(!(a[3]*320>x&&a[1]*320<320-x&&a[2]*320>y&&a[0]*320<320-y))continue;
            if(found++<3){if(s.length()>0)s.append(" • ");s.append(PT[id]).append(' ').append(Math.round(confidence*100)).append('%');}
        }
        if(s.length()==0)s.append("Nenhuma classe acima do limiar");
        if(found>3)s.append(" +").append(found-3);
        if(n>0&&(sum/n<48||dark*100/n>65))s.append(" • imagem escura");
        return new Result(s.toString(),p,(int)(android.os.SystemClock.elapsedRealtime()-begin),found);
    }
    public void close(){interpreter.close();square.recycle();}
}
