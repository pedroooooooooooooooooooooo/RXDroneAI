package br.jp.rxfpv;

import android.content.Context;
import android.media.*;
import android.os.Build;
import android.os.SystemClock;
import android.view.Surface;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.function.BiConsumer;

/** One bounded pending frame, encoding and storage off the viewing/decoder threads. */
final class VideoRecorder {
    final int session,epoch,width,height,fpsHint;
    final boolean replay;
    final VideoOptions options;
    final long started=SystemClock.elapsedRealtime();
    final Context context;
    final BiConsumer<VideoRecorder,String> done;
    final Object lock=new Object();
    Picture pending;
    volatile boolean finishing,ready,success;
    volatile int frames;
    private int replaced,skipped;
    String summary="";
    private final Thread worker;
    private final MediaTimeline timeline;
    VideoRecorder(Context c,Picture first,int epoch,boolean replay,VideoOptions options,int fpsHint,BiConsumer<VideoRecorder,String> done){
        context=c.getApplicationContext();session=first.session;this.epoch=epoch;this.replay=replay;this.options=options;this.done=done;this.fpsHint=VideoOptions.encodingRate(fpsHint);timeline=new MediaTimeline(this.fpsHint);
        // AVC generally requires even dimensions; current camera is 1280x720.
        width=first.bitmap.getWidth();height=first.bitmap.getHeight();
        if(!first.retain())throw new IllegalStateException("Quadro indisponível");pending=first;worker=new Thread(this::run,"RX gravação MP4");
    }
    void start(){worker.start();}
    void offer(Picture frame,int e){
        if(finishing||frame.session!=session||e!=epoch)return;
        if(frame.bitmap.getWidth()!=width||frame.bitmap.getHeight()!=height){finish();return;}
        synchronized(lock){
            if(!finishing&&frame.retain()){Picture previous=pending;pending=frame;if(previous!=null){replaced++;previous.release();}lock.notifyAll();}
        }
    }
    void finish(){synchronized(lock){finishing=true;lock.notifyAll();}}
    Picture next()throws InterruptedException{
        synchronized(lock){
            while(pending==null&&!finishing)lock.wait();
            Picture p=pending;pending=null;return p;
        }
    }
    private static final class Output {
        final MediaCodec codec;final MediaMuxer mux;
        final MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
        boolean started,eos;int track=-1,samples;
        long firstPts=-1,lastPts=-1;
        Output(MediaCodec c,MediaMuxer m){codec=c;mux=m;}
        void drain(boolean wait)throws IOException{
            long until=SystemClock.elapsedRealtime()+(wait?8000:0);
            do{
                int n=codec.dequeueOutputBuffer(info,wait?10000:0);
                if(n==MediaCodec.INFO_TRY_AGAIN_LATER){if(!wait)return;}
                else if(n==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                    if(started)throw new IOException("Formato de vídeo mudou");
                    track=mux.addTrack(codec.getOutputFormat());mux.start();started=true;
                }else if(n>=0){
                    try{
                        if((info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0&&info.size>0){
                            if(!started)throw new IOException("Encoder sem formato de saída");
                            ByteBuffer b=codec.getOutputBuffer(n);if(b==null)throw new IOException("Encoder sem dados");
                            if(info.presentationTimeUs<lastPts)throw new IOException("Tempo de vídeo inconsistente");
                            b.position(info.offset);b.limit(info.offset+info.size);mux.writeSampleData(track,b,info);
                            if(samples==0)firstPts=info.presentationTimeUs;
                            lastPts=info.presentationTimeUs;samples++;
                        }
                        if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0){eos=true;return;}
                    }finally{codec.releaseOutputBuffer(n,false);}
                }
            }while(!wait||SystemClock.elapsedRealtime()<until);
            if(wait&&!eos)throw new IOException("Encoder não terminou a gravação");
        }
    }
    private void run(){
        String msg="Vídeo não salvo";
        MediaCodec codec=null;Surface input=null;EncoderGl gl=null;MediaMuxer mux=null;Output out=null;
        boolean codecStarted=false,muxStopped=false;
        try(MediaFiles.Target target=new MediaFiles.Target(context,true,replay)){
            try{
                if(width<2||height<2||(width%2)!=0||(height%2)!=0)throw new IOException("Resolução de gravação incompatível");
                MediaFormat f=RecordingCodec.format(options,width,height,fpsHint);
                codec=RecordingCodec.create(options,f);
                codec.configure(f,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);
                input=codec.createInputSurface();codec.start();codecStarted=true;
                gl=new EncoderGl(input,width,height);
                mux=target.muxer();out=new Output(codec,mux);
                Picture p;
                while((p=next())!=null){
                    try{
                        long pts=timeline.accept(p.received);if(pts<0){skipped++;continue;}
                        out.drain(false);gl.render(p.bitmap,pts);out.drain(false);frames++;ready=true;
                    }finally{p.release();}
                }
                if(frames<2)throw new IOException("Gravação muito curta; grave ao menos dois quadros");
                codec.signalEndOfInputStream();out.drain(true);
                if(!out.started||out.samples<2||!out.eos)throw new IOException("Vídeo incompleto");
                mux.stop();muxStopped=true;
            }finally{
                // Release all resources before publishing the file.
                if(gl!=null)try{gl.close();}catch(RuntimeException ignored){}
                if(codec!=null){
                    if(codecStarted)try{codec.stop();}catch(RuntimeException ignored){}
                    try{codec.release();}catch(RuntimeException ignored){}
                }
                if(input!=null)try{input.release();}catch(RuntimeException ignored){}
                if(mux!=null){
                    if(!muxStopped&&out!=null&&out.started)try{mux.stop();}catch(RuntimeException ignored){}
                    mux.release();
                }
            }
            String path=target.publish();
            msg="Vídeo salvo · "+path;success=true;
            String rate=out.lastPts>out.firstPts?String.format(java.util.Locale.getDefault(),
                    " · %.1f FPS",(out.samples-1)*1_000_000.0/(out.lastPts-out.firstPts)):"";
            summary=msg+"\n"+width+"×"+height+" · "+out.samples+" quadros no MP4"+rate+
                    "\nSubstituídos na fila de gravação: "+replaced+" · filtrados por tempo: "+skipped;
        }catch(Exception|LinkageError|OutOfMemoryError e){
            String detail=e.getMessage();msg="Vídeo não salvo"+(detail==null?"":": "+detail);
        }finally{
            finish();synchronized(lock){Picture p=pending;pending=null;if(p!=null)p.release();}
            done.accept(this,msg);
        }
    }
}
