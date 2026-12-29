package br.jp.rxfpv;
import java.io.IOException;
/** Shared media timestamp/format helpers, independent of Android, testable on JVM. */
final class MediaTimeline {
    static final long MIN_INTERVAL_MS=33;
    private long origin=-1,last=-1;private final long minInterval;
    MediaTimeline(){this(30);}
    MediaTimeline(int fps){minInterval=fps>=60?16:MIN_INTERVAL_MS;}
    long accept(long ms){
        if(ms<0 || (last>=0&&(ms<=last||ms-last<minInterval)))return -1;
        if(origin<0)origin=ms;
        last=ms;return (ms-origin)*1000L;
    }
    static int jpegEnd(byte[] jpeg)throws IOException{
        if(jpeg.length<4||(jpeg[0]&255)!=255||(jpeg[1]&255)!=216)throw new IOException("JPEG inválido");
        for(int i=jpeg.length-2;i>=2;i--)if((jpeg[i]&255)==255&&(jpeg[i+1]&255)==217)return i+2;
        throw new IOException("JPEG sem fim de imagem");
    }
}
