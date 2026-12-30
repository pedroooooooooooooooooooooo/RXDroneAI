package br.jp.rxfpv;
import java.util.Random;
import java.util.Arrays;

final class VideoOptionsTest {
    static int checks;
    static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;}
    public static void main(String[] args){
        VideoOptions d=VideoOptions.defaults();
        check(d.scale==VideoOptions.ADAPTIVE&&d.codec==VideoOptions.AVC&&d.quality==1&&!d.tinted()&&!d.fill&&d.sharpness==34,"defaults preserve previous version");
        check(Arrays.equals(d.outputSize(1280,720,false),new int[]{1920,1080}),"Full HD");
        check(Arrays.equals(d.outputSize(1280,720,true),new int[]{1280,720}),"thermal fallback");
        check(Arrays.equals(d.withScale(VideoOptions.NATIVE).outputSize(1280,720,false),new int[]{1280,720}),"native");
        check(Arrays.equals(d.outputSize(3840,2160,false),new int[]{3840,2160}),"no downscaling");
        check(Arrays.equals(d.withScale(VideoOptions.BILINEAR).outputSize(1280,720,false),new int[]{1920,1080}),"bilinear FHD");
        check(d.bitrate(1280,720)==3_686_400,"old default bitrate");
        check(d.recordingBitrate(1280,720,30)==5_529_600&&d.recordingBitrate(1280,720,60)==7_372_800,"rate adjusted target bitrate");
        check(d.noise==12&&d.withScale(VideoOptions.NATIVE).noise==12,"noise setting preserved");
        check(VideoOptions.encodingRate(25)==25 && VideoOptions.encodingRate(30)==30,"honor negotiated recording rate");
        VideoOptions max=new VideoOptions(99,99,999,999,999,true,99,99);
        check(max.scale==2&&max.sharpness==70&&max.brightness==20&&max.contrast==130&&max.saturation==150&&max.codec==1&&max.quality==2,"clamp max");
        VideoOptions min=new VideoOptions(-5,-1,-99,-8,-99,false,-5,-4);
        check(min.scale==0&&min.sharpness==0&&min.brightness==-20&&min.contrast==70&&min.saturation==0&&min.codec==0&&min.quality==0,"clamp min");
        check(min.bitrate(1280,720)<d.bitrate(1280,720)&&d.bitrate(1280,720)<max.bitrate(1280,720),"tiers");
        VideoOptions.Viewport fit=VideoOptions.viewport(1280,720,2400,1080,false);
        check(fit.x==240&&fit.y==0&&fit.w==1920&&fit.h==1080&&fit.u==0&&fit.v==0,"fit 20:9");
        VideoOptions.Viewport fill=VideoOptions.viewport(1280,720,2400,1080,true);
        check(fill.w==2400&&fill.h==1080&&fill.u==0&&Math.abs(fill.v-.1f)<.0001,"fill with central crop");
        check(VideoOptions.directScale(fit,1920,1080,false),"single pass at target pixel size");
        check(!VideoOptions.directScale(fill,1920,1080,false),"cropped image retains two passes");
        check(!VideoOptions.directScale(fit,1920,1080,true),"tinted image retains two passes");
        check(!VideoOptions.directScale(fit,1280,720,false),"different viewport retains two passes");
        VideoOptions.Viewport side=VideoOptions.viewport(1920,1080,800,600,true);
        check(side.v==0&&Math.abs(side.u-.125f)<.0001,"horizontal crop");
        Random random=new Random(900);
        for(int i=0;i<1000;i++){
            int w=random.nextInt(4096)+1,h=random.nextInt(4096)+1,vw=random.nextInt(4096)+1,vh=random.nextInt(4096)+1;
            fit=VideoOptions.viewport(w,h,vw,vh,false);fill=VideoOptions.viewport(w,h,vw,vh,true);
            check(fit.x>=0&&fit.y>=0&&fit.w<=vw&&fit.h<=vh&&fit.w>=1&&fit.h>=1,"bounded fit");
            check(fill.x==0&&fill.y==0&&fill.w==vw&&fill.h==vh&&fill.u>=0&&fill.u<.5&&fill.v>=0&&fill.v<.5,"bounded fill");
            double cropped=(w*(1-2.0*fill.u))/(h*(1-2.0*fill.v));
            check(Math.abs(cropped/(vw/(double)vh)-1)<.002,"no stretch");
        }
        System.out.println("Opções de vídeo: "+checks+" verificações aprovadas.");
    }
}
