package br.jp.rxfpv;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public final class CameraCtpTest {
    static int checks=0;
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);checks++;}
    static void expect(InputStream in,String topic,String body)throws IOException{
        CameraCtp.Message m=CameraCtp.read(in);
        check(m.topic.equals(topic),"unexpected topic "+m.topic);
        check(m.body.equals(body),"unexpected payload "+m.body);
    }
    static void notify(OutputStream out,String topic,String response)throws IOException{
        byte[] bytes=CameraCtp.encode(topic,response);
        // Fragment header, topic, and body as an actual TCP stream may do.
        for(int i=0;i<bytes.length;i+=3)out.write(bytes,i,Math.min(3,bytes.length-i));
        out.flush();
    }
    static void session(byte[] raw,boolean reject,int requested,int acknowledged,boolean rejectStream,boolean waitKeep)throws Exception {
        InetAddress loop=InetAddress.getLoopbackAddress();
        ExecutorService pool=Executors.newSingleThreadExecutor();
        try(ServerSocket ctrl=new ServerSocket(0,1,loop);ServerSocket vid=new ServerSocket(0,1,loop)){
            ctrl.setSoTimeout(8000);vid.setSoTimeout(8000);
            Future<?> server=pool.submit(()->{
                try(Socket c=ctrl.accept()){
                    c.setSoTimeout(15000);InputStream in=c.getInputStream();OutputStream out=c.getOutputStream();
                    expect(in,"APP_ACCESS","{\"op\":\"PUT\",\"param\":{\"ver\":\"53\",\"type\":\"0\"}}");
                    if(reject){notify(out,"APP_ACCESS","{\"op\":\"ERROR\",\"errno\":1}");check(in.read()==-1,"reject must terminate");return;}
                    notify(out,"APP_ACCESS","{\"op\":\"NOTIFY\",\"param\":{\"type\":\"0\",\"ver\":\"53\"}}");
                    notify(out,"VIDEO_PARAM","{\"op\":\"NOTIFY\",\"param\":{\"fps\":\"15\"}}");
                    notify(out,"KEEP_ALIVE_INTERVAL","{\"op\":\"NOTIFY\",\"param\":{\"timeout\":\"60000\"}}");
                    expect(in,"CTP_KEEP_ALIVE","{\"op\":\"PUT\",\"param\":{}}");
                    notify(out,"CTP_KEEP_ALIVE","");
                    expect(in,"VIDEO_CTRL","{\"op\":\"GET\",\"param\":{}}");
                    notify(out,"VIDEO_CTRL","{\"op\":\"NOTIFY\",\"param\":{\"status\":\"0\"}}");
                    try(Socket v=vid.accept()){
                        expect(in,"OPEN_RT_STREAM","{\"op\":\"PUT\",\"param\":{\"format\":\"0\",\"h\":\"720\",\"w\":\"1280\",\"fps\":\""+requested+"\"}}");
                        if(rejectStream){notify(out,"OPEN_RT_STREAM","{\"op\":\"ERROR\",\"errno\":2}");check(in.read()==-1,"rejected stream closes");return;}
                        notify(out,"OPEN_RT_STREAM","{\"op\":\"NOTIFY\",\"param\":{\"format\":\"0\",\"w\":\"1280\",\"h\":\"720\",\"fps\":\""+acknowledged+"\",\"rate\":\"0\"}}");
                        int n=20+java.nio.ByteBuffer.wrap(raw,8,4).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt();
                        v.getOutputStream().write(raw,0,n);v.getOutputStream().flush();
                        if(waitKeep){expect(in,"CTP_KEEP_ALIVE","{\"op\":\"PUT\",\"param\":{}}");notify(out,"CTP_KEEP_ALIVE","");}
                        expect(in,"CLOSE_RT_STREAM","{\"op\":\"PUT\",\"param\":{\"status\":\"1\"}}");
                        check(in.read()==-1,"connection closes");
                    }
                }catch(IOException e){throw new RuntimeException(e);}
            });
            try(CameraCtp camera=new CameraCtp(Socket::new,loop,ctrl.getLocalPort(),vid.getLocalPort())){
                if(reject){
                    try{camera.start(s->{},requested);throw new AssertionError("rejected session accepted");}
                    catch(IOException e){check(e.getMessage().contains("recusou"),"clear refusal");}
                }else if(rejectStream){
                    try{camera.start(s->{},requested);throw new AssertionError("rejected stream accepted");}
                    catch(CameraCtp.StreamStartException e){check(CameraCtp.canFallback(requested,false,true,false),"fallback only rejected camera stream");}
                }else{
                    InputStream video=camera.start(s->{},requested);
                    check(camera.advertisedFps==15&&camera.acknowledgedFps==acknowledged,"advertised/ack rate");
                    CameraStream.Frame f=new CameraStream(video).next();
                    check(f!=null&&f.width==1280&&f.height==720,"captured JPEG on mock camera");
                    if(waitKeep)Thread.sleep(10500);
                    check(camera.failure==null,"connection held");
                }
            }
            server.get(16,TimeUnit.SECONDS);
        }finally{pool.shutdownNow();}
    }
    public static void main(String[] args)throws Exception{
        byte[] raw=Files.readAllBytes(Paths.get(args[0]));
        CameraCtp.Message m=CameraCtp.read(new ByteArrayInputStream(CameraCtp.encode("CTP_KEEP_ALIVE","")));
        check(m.topic.equals("CTP_KEEP_ALIVE")&&m.body.isEmpty(),"empty keepalive reply");
        try{CameraCtp.read(new ByteArrayInputStream(new byte[]{67,84,80,58,(byte)255,127}));throw new AssertionError();}
        catch(IOException e){check(e.getMessage().contains("inválido"),"bounded topic");}
        check(CameraCtp.requestedRate(999)==15,"rate allowlist");
        check(CameraCtp.readFps("{\"fps\":30}")==30,"numeric fps");
        check(CameraCtp.readFps("{\"fps\":\"60\"}")==60,"quoted fps");
        check(CameraCtp.readFps("{\"fps\":999}")==0,"bounded reported fps");
        check(!CameraCtp.canFallback(30,false,false,false),"do not retry app access refusal");
        check(!CameraCtp.canFallback(15,false,true,false)&&!CameraCtp.canFallback(60,true,true,false),"one fallback only");
        check(!CameraCtp.canFallback(25,false,true,true),"reconnect working profile after interrupted video");
        session(raw,false,25,25,false,false);session(raw,false,25,15,false,false);
        session(raw,false,25,0,true,false);session(raw,false,15,15,false,true);session(raw,true,30,0,false,false);
        session(raw,false,30,15,false,false);session(raw,false,60,0,true,false);session(raw,false,15,15,false,false);
        session(raw,false,60,60,false,false);
        System.out.println("CTP: "+checks+" checks passed; loopback camera + supplied JPEG + keepalive + explicit refusal");
    }
}
