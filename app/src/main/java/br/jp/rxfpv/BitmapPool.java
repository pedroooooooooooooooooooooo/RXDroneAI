package br.jp.rxfpv;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.util.ArrayDeque;

/** Reuse only fully released, mutable, same-size bitmaps. No decoder ever rewrites a frame in use. */
final class BitmapPool {
    private final ArrayDeque<Bitmap> free=new ArrayDeque<>();
    private boolean closed;
    private long reused,allocated;
    synchronized Bitmap take(int w,int h){
        java.util.Iterator<Bitmap> i=free.iterator();
        while(i.hasNext()){
            Bitmap b=i.next();
            if(b.getWidth()==w&&b.getHeight()==h){i.remove();return b;}
        }
        return null;
    }
    synchronized void give(Bitmap b){
        if(b==null||b.isRecycled())return;
        if(closed||free.size()>=3||!b.isMutable()||b.getConfig()!=Bitmap.Config.ARGB_8888||(long)b.getWidth()*b.getHeight()>2_100_000){b.recycle();return;}
        free.addLast(b);
    }
    Bitmap decode(CameraStream.Frame f){
        Bitmap candidate=take(f.width,f.height);
        BitmapFactory.Options o=new BitmapFactory.Options();
        o.inScaled=false;o.inMutable=true;o.inPreferredConfig=Bitmap.Config.ARGB_8888;o.inBitmap=candidate;
        Bitmap result;
        try{
            try{result=BitmapFactory.decodeByteArray(f.jpeg,0,f.jpeg.length,o);}
            catch(IllegalArgumentException ex){
                if(candidate==null)throw ex;
                candidate.recycle();candidate=null;o.inBitmap=null;
                result=BitmapFactory.decodeByteArray(f.jpeg,0,f.jpeg.length,o);
            }
        }catch(RuntimeException|OutOfMemoryError ex){
            if(candidate!=null&&!candidate.isRecycled())give(candidate);throw ex;
        }
        if(result!=candidate&&candidate!=null)give(candidate);
        if(result!=null){synchronized(this){if(result==candidate)reused++;else allocated++;}}
        return result;
    }
    synchronized long reused(){return reused;}
    synchronized long allocated(){return allocated;}
    synchronized void close(){closed=true;for(Bitmap b:free)b.recycle();free.clear();}
}
