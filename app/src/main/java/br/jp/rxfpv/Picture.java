package br.jp.rxfpv;
import android.graphics.Bitmap;
final class Picture extends FrameOwnership {
    final Bitmap bitmap;final long index,received;final int session,epoch;
    private final BitmapPool pool;
    Picture(Bitmap b,long k,long at,int session,int epoch,BitmapPool pool){bitmap=b;index=k;received=at;this.session=session;this.epoch=epoch;this.pool=pool;}
    @Override protected void onReleased(){pool.give(bitmap);}
}
