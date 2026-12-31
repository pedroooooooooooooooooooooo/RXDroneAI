package br.jp.rxfpv;
import java.io.IOException;
/** Shared media timestamp/format helpers, independent of Android, testable on JVM. */
final class MediaTimeline {
    private final int fps;
    private long origin=-1,last=-1,nextSlot;
    MediaTimeline(){this(30);}
    MediaTimeline(int fps){
        if(fps<=0||fps>120)throw new IllegalArgumentException("FPS inválido");
        this.fps=fps;
    }
    long accept(long ms){
        if(ms<0||ms<=last)return -1;
        if(origin<0)origin=ms;
        long elapsed=ms-origin;
        // One period is 1000 ticks. Allow a quarter-period of arrival jitter.
        // After an interruption restart pacing at this frame, without accumulating credit.
        long ticks=elapsed*fps;
        if(ticks+250<nextSlot)return -1;
        nextSlot=Math.max(nextSlot,ticks)+1000;
        last=ms;
        return elapsed*1000L;
    }
    static int jpegEnd(byte[] jpeg)throws IOException{
        if(jpeg.length<4||(jpeg[0]&255)!=255||(jpeg[1]&255)!=216)throw new IOException("JPEG inválido");
        for(int i=jpeg.length-2;i>=2;i--)if((jpeg[i]&255)==255&&(jpeg[i+1]&255)==217)return i+2;
        throw new IOException("JPEG sem fim de imagem");
    }
}
