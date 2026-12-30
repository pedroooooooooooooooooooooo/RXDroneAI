package br.jp.rxfpv;

/** Immutable, bounded configuration. Only local display and recording are affected. */
final class VideoOptions {
    static final int NATIVE=0,BILINEAR=1,ADAPTIVE=2,AVC=0,HEVC=1;
    final int scale,sharpness,brightness,contrast,saturation,codec,quality,noise;
    final boolean fill;
    VideoOptions(int scale,int sharpness,int brightness,int contrast,int saturation,boolean fill,int codec,int quality){
        this(scale,sharpness,brightness,contrast,saturation,fill,codec,quality,12);
    }
    VideoOptions(int scale,int sharpness,int brightness,int contrast,int saturation,boolean fill,int codec,int quality,int noise){
        this.noise=clamp(noise,0,50);
        this.scale=clamp(scale,0,2);this.sharpness=clamp(sharpness,0,70);
        this.brightness=clamp(brightness,-20,20);this.contrast=clamp(contrast,70,130);this.saturation=clamp(saturation,0,150);
        this.fill=fill;this.codec=clamp(codec,0,1);this.quality=clamp(quality,0,2);
    }
    static VideoOptions defaults(){return new VideoOptions(ADAPTIVE,34,0,100,100,false,AVC,1);}
    static int clamp(int x,int min,int max){return Math.max(min,Math.min(max,x));}
    VideoOptions withScale(int mode){return new VideoOptions(mode,sharpness,brightness,contrast,saturation,fill,codec,quality,noise);}
    boolean tinted(){return brightness!=0||contrast!=100||saturation!=100;}
    int bitrate(int w,int h){
        long pixels=(long)w*h;
        long bits=pixels*(quality==0?2:quality==2?7:4);
        return (int)Math.min(12_000_000L,Math.max(quality==0?1_000_000L:2_000_000L,bits));
    }
    int recordingBitrate(int w,int h,int fps){int base=bitrate(w,h);return (int)Math.min(12_000_000L,fps>=50?base*2L:fps>=25?base*3L/2:base);}
    static int encodingRate(int hint){return hint>=50?60:hint>=30?30:hint>=25?25:15;}
    /** No upscaling above Full HD or reduction when source is already larger. */
    int[] outputSize(int w,int h,boolean thermal){
        double k=Math.min(1920.0/w,1080.0/h);
        if(scale==NATIVE||thermal||k<=1.001)return new int[]{w,h};
        return new int[]{Math.min(1920,(int)Math.round(w*k)),Math.min(1080,(int)Math.round(h*k))};
    }
    static final class Viewport {
        final int x,y,w,h;final float u,v;
        Viewport(int x,int y,int w,int h,float u,float v){this.x=x;this.y=y;this.w=w;this.h=h;this.u=u;this.v=v;}
    }
    // A full, uncropped viewport at the processing resolution needs no intermediate texture.
    static boolean directScale(Viewport v,int w,int h,boolean tint){
        return !tint && v.w==w && v.h==h && v.u==0f && v.v==0f;
    }
    /** Fit uses a bounded viewport. Fill crops texture UV, not an oversized GPU viewport. */
    static Viewport viewport(int w,int h,int vw,int vh,boolean fill){
        if(w<1||h<1||vw<1||vh<1)throw new IllegalArgumentException("Dimensões inválidas");
        if(!fill){
            double k=Math.min(vw/(double)w,vh/(double)h);int x=Math.max(1,(int)(k*w)),y=Math.max(1,(int)(k*h));
            return new Viewport((vw-x)/2,(vh-y)/2,x,y,0,0);
        }
        double source=w/(double)h,screen=vw/(double)vh;
        float u=0,v=0;
        if(source>screen)u=(float)((1-screen/source)*.5);
        else if(source<screen)v=(float)((1-source/screen)*.5);
        return new Viewport(0,0,vw,vh,u,v);
    }
}
