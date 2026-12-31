package br.jp.rxfpv;
import java.io.*;
import java.util.Arrays;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

final class MediaTest {
    static int checks=0;
    static void check(boolean ok,String s){if(!ok)throw new AssertionError(s);checks++;}
    public static void main(String[] args)throws Exception{
        MediaTimeline t=new MediaTimeline();
        check(t.accept(1000)==0,"recording origin");
        check(t.accept(1000)==-1,"duplicate");
        check(t.accept(999)==-1,"out-of-order");
        check(t.accept(1015)==-1,"rate cap");
        check(t.accept(1033)==33000,"rate cap boundary");
        check(t.accept(1300)==300000,"variable frame rate, no invented frames");
        check(t.accept(2300)==1300000,"real elapsed gap");
        try{MediaTimeline.jpegEnd(new byte[]{(byte)255,(byte)216,0,0});throw new AssertionError("invalid jpg accepted");}catch(IOException e){checks++;}
        MediaTimeline jitter=new MediaTimeline(25);
        for(int i=0;i<=100;i++){
            long arrival=40L*i-(i%2)*8;
            check(jitter.accept(arrival)==arrival*1000,"25 FPS with alternating 32/48 ms gaps");
        }
        check(jitter.accept(9000)==9_000_000,"pause retains elapsed time");
        check(jitter.accept(9001)==-1,"pause does not permit a burst");
        check(jitter.accept(9040)==9_040_000,"cadence resumes");
        int frames=0;
        MediaTimeline actual=new MediaTimeline();
        try(InputStream in=new BufferedInputStream(new FileInputStream(args[0]))){
            CameraStream camera=new CameraStream(in);
            while(true){
                CameraStream.Frame f;
                try{f=camera.next();}catch(EOFException e){break;}
                if(f==null)break;
                int end=MediaTimeline.jpegEnd(f.jpeg);
                check(end>=4&&end<=f.jpeg.length,"bounded EOI");
                byte[] file=Arrays.copyOf(f.jpeg,end);
                check((file[end-2]&255)==255&&(file[end-1]&255)==217,"clean JPG");
                BufferedImage b=ImageIO.read(new ByteArrayInputStream(file));
                check(b!=null&&b.getWidth()==f.width&&b.getHeight()==f.height,"photo retains original camera resolution");
                check(actual.accept(10_000+174L*frames)==174_000L*frames,"timeline monotonic at replay spacing");
                b.flush();frames++;
            }
        }
        check(frames==253,"all complete camera frames processed");
        System.out.println("Mídia: "+checks+" verificações; "+frames+" JPEGs de entrada, timestamps e rejeição de JPEG inválido.");
    }
}
