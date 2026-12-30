package br.jp.rxfpv;

import android.media.*;
import android.os.Build;
import java.io.IOException;

/** Codec selection concerns local MP4 encoding, never camera negotiation. */
final class RecordingCodec {
    private RecordingCodec(){}
    static MediaFormat format(VideoOptions options,int width,int height){
        return format(options,width,height,15);
    }
    static MediaFormat format(VideoOptions options,int width,int height,int fps){
        String mime=options.codec==VideoOptions.HEVC?MediaFormat.MIMETYPE_VIDEO_HEVC:MediaFormat.MIMETYPE_VIDEO_AVC;
        MediaFormat f=MediaFormat.createVideoFormat(mime,width,height);
        f.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
        f.setInteger(MediaFormat.KEY_BIT_RATE,options.recordingBitrate(width,height,fps));
        f.setInteger(MediaFormat.KEY_FRAME_RATE,fps);f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1);
        if(Build.VERSION.SDK_INT>=29)f.setInteger(MediaFormat.KEY_MAX_B_FRAMES,0);
        return f;
    }
    // HEVC is optional; avoid software encoding on intermediate phones.
    static String hardwareHevc(MediaFormat f){
        if(Build.VERSION.SDK_INT<29)return null;
        try{
            for(MediaCodecInfo info:new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()){
                if(!info.isEncoder()||!info.isHardwareAccelerated())continue;
                for(String type:info.getSupportedTypes()){
                    if(!MediaFormat.MIMETYPE_VIDEO_HEVC.equalsIgnoreCase(type))continue;
                    try{if(info.getCapabilitiesForType(type).isFormatSupported(f))return info.getName();}
                    catch(IllegalArgumentException ignored){}
                }
            }
        }catch(RuntimeException|LinkageError ignored){}
        return null;
    }
    static MediaCodec create(VideoOptions options,MediaFormat f)throws IOException{
        if(options.codec==VideoOptions.AVC)return MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
        String name=hardwareHevc(f);
        if(name==null)throw new IOException("HEVC não disponível para esta resolução/qualidade. Selecione H.264.");
        return MediaCodec.createByCodecName(name);
    }
}
