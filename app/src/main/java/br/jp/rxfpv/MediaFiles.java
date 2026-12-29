package br.jp.rxfpv;

import android.content.*;
import android.media.MediaMuxer;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;

/** Publish complete media only. No access to other apps' images or recordings. */
final class MediaFiles {
    private MediaFiles(){}
    static final String ALBUM="RX Drone AI";
    static String name(boolean video,boolean replay){
        String date=new SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.US).format(new Date());
        return (replay?"RX_REPLAY_":"RX_")+date+"_"+UUID.randomUUID().toString().substring(0,8)+(video?".mp4":".jpg");
    }
    static String photo(Context c,byte[] jpeg,boolean replay)throws IOException{
        try(Target t=new Target(c,false,replay)){
            // The camera's JPEG may include transport padding after EOI.
            int end=MediaTimeline.jpegEnd(jpeg);
            try(OutputStream out=t.output()){out.write(jpeg,0,end);}
            return t.publish();
        }
    }
    static final class Target implements Closeable{
        final Context context;final boolean video;final String name,mime,folder;
        Uri uri;File partial,finalFile;boolean published;
        Target(Context c,boolean video,boolean replay)throws IOException{
            context=c.getApplicationContext();this.video=video;name=MediaFiles.name(video,replay);
            mime=video?"video/mp4":"image/jpeg";
            folder=(video?Environment.DIRECTORY_MOVIES:Environment.DIRECTORY_PICTURES)+"/"+ALBUM;
            if(Build.VERSION.SDK_INT>=29){
                ContentValues v=new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME,name);v.put(MediaStore.MediaColumns.MIME_TYPE,mime);
                v.put(MediaStore.MediaColumns.RELATIVE_PATH,folder);
                v.put(MediaStore.MediaColumns.IS_PENDING,1);
                Uri collection=video?MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY):
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                uri=context.getContentResolver().insert(collection,v);
                if(uri==null)throw new IOException("Não foi possível criar arquivo na galeria");
            }else{
                File dir=new File(Environment.getExternalStoragePublicDirectory(video?Environment.DIRECTORY_MOVIES:Environment.DIRECTORY_PICTURES),ALBUM);
                if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Pasta de mídia indisponível");
                partial=new File(dir,"."+name+".part");finalFile=new File(dir,name);
                if(!partial.createNewFile())throw new IOException("Arquivo de mídia já existe");
            }
        }
        OutputStream output()throws IOException{
            if(uri==null)return new FileOutputStream(partial);
            OutputStream out=context.getContentResolver().openOutputStream(uri,"w");
            if(out==null)throw new IOException("Armazenamento indisponível");return out;
        }
        MediaMuxer muxer()throws IOException{
            if(uri==null)return new MediaMuxer(partial.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            // MediaMuxer duplicates the FD; the caller can close its descriptor after construction.
            try(ParcelFileDescriptor fd=context.getContentResolver().openFileDescriptor(uri,"rw")){
                if(fd==null)throw new IOException("Armazenamento de vídeo indisponível");
                return new MediaMuxer(fd.getFileDescriptor(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            }
        }
        String publish()throws IOException{
            if(uri!=null){
                ContentValues v=new ContentValues();v.put(MediaStore.MediaColumns.IS_PENDING,0);
                if(context.getContentResolver().update(uri,v,null,null)!=1)throw new IOException("Não foi possível publicar na galeria");
            }else{
                if(partial.length()==0||!partial.renameTo(finalFile))throw new IOException("Não foi possível concluir arquivo");
                try{MediaScannerConnection.scanFile(context,new String[]{finalFile.getAbsolutePath()},new String[]{mime},null);}catch(RuntimeException ignored){}
            }
            published=true;return folder+"/"+name;
        }
        @Override public void close(){
            if(published)return;
            try{if(uri!=null)context.getContentResolver().delete(uri,null,null);else if(partial!=null)partial.delete();}
            catch(RuntimeException ignored){}
        }
    }
}
