package br.jp.rxfpv;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.LockSupport;

final class StreamRateTest {
    static void run(byte[] raw,int fps)throws Exception{
        int count=fps*2;List<byte[]> frames=new ArrayList<>();int offset=0;
        for(int i=0;i<count;i++){
            int n=20+(int)CameraStream.u32(raw,offset+8);
            if(offset+n>raw.length)throw new AssertionError("not enough real records");
            frames.add(Arrays.copyOfRange(raw,offset,offset+n));offset+=n;
        }
        InetAddress loop=InetAddress.getLoopbackAddress();ExecutorService sender=Executors.newSingleThreadExecutor();
        try(ServerSocket server=new ServerSocket(0,1,loop);Socket phone=new Socket(loop,server.getLocalPort())){
            phone.setSoTimeout(6000);
            Future<?> writer=sender.submit(()->{
                try(Socket peer=server.accept()){
                    peer.setTcpNoDelay(true);OutputStream out=peer.getOutputStream();long begin=System.nanoTime();
                    for(int i=0;i<count;i++){
                        long deadline=begin+i*1_000_000_000L/fps;
                        while(System.nanoTime()<deadline)LockSupport.parkNanos(deadline-System.nanoTime());
                        out.write(frames.get(i));out.flush();
                    }
                }catch(IOException e){throw new RuntimeException(e);}
            });
            CameraStream parser=new CameraStream(new BufferedInputStream(phone.getInputStream()));
            long first=0,last=0;int total=0;CameraStream.Frame frame;
            while((frame=parser.next())!=null){
                long t=System.nanoTime();if(total==0)first=t;last=t;
                if(frame.width!=1280||frame.height!=720)throw new AssertionError("frame dimensions");
                total++;
            }
            writer.get(6,TimeUnit.SECONDS);
            if(total!=count)throw new AssertionError("missing records");
            double actual=(total-1)*1e9/(last-first);
            System.out.printf(Locale.US,"TCP loopback: %d/%d JPEGs de entrada, meta %d FPS, chegada %.2f FPS (ambiente de teste, não câmera física).%n",total,count,fps,actual);
        }finally{sender.shutdownNow();}
    }
    public static void main(String[] args)throws Exception{
        byte[] raw=Files.readAllBytes(Paths.get(args[0]));run(raw,25);run(raw,30);run(raw,60);
    }
}
