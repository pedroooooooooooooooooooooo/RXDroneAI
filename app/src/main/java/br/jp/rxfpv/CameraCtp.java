package br.jp.rxfpv;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** Camera-only CTP subset. All outbound topics and arguments fixed to the observed
 * camera session, with documented FPS parameter selectable for bench tests; no flight-control path. */
final class CameraCtp implements Closeable {
    static final int CONTROL=3333, VIDEO=2229;
    interface SocketMaker { Socket make() throws IOException; }
    static final class Message {
        final String topic, body;
        Message(String topic,String body){this.topic=topic;this.body=body;}
    }
    static Message read(InputStream stream)throws IOException {
        DataInputStream in=new DataInputStream(stream);
        if(in.readInt()!=0x4354503a)throw new IOException("Cabeçalho CTP inválido");
        int n=Short.toUnsignedInt(Short.reverseBytes(in.readShort()));
        if(n<1||n>128)throw new IOException("Tópico CTP inválido");
        byte[] topic=new byte[n];in.readFully(topic);
        int size=Integer.reverseBytes(in.readInt());
        if(size<0||size>65536)throw new IOException("Mensagem CTP fora do limite");
        byte[] body=new byte[size];in.readFully(body);
        return new Message(new String(topic,StandardCharsets.US_ASCII),new String(body,StandardCharsets.UTF_8));
    }
    // Test-visible encoder. Production sends only via the fixed private methods below.
    static byte[] encode(String topic,String body)throws IOException{
        byte[] a=topic.getBytes(StandardCharsets.US_ASCII), b=body.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);
        out.writeInt(0x4354503a);out.writeShort(Short.reverseBytes((short)a.length));out.write(a);
        out.writeInt(Integer.reverseBytes(b.length));out.write(b);return bytes.toByteArray();
    }
    private static boolean value(String json,String key,String val){
        return Pattern.compile("\""+Pattern.quote(key)+"\"\\s*:\\s*\""+Pattern.quote(val)+"\"").matcher(json).find();
    }
    private static boolean notify(Message m){return value(m.body,"op","NOTIFY");}
    private static boolean rejected(Message m){
        return value(m.body,"op","ERROR")||Pattern.compile("\"(?:errno|err|code)\"\\s*:\\s*\"?[1-9][0-9]*").matcher(m.body).find();
    }
    static final class StreamStartException extends IOException {
        StreamStartException(String msg,Throwable cause){super(msg,cause);}
    }
    static int requestedRate(int fps){return fps==30||fps==60?fps:15;}
    static boolean canFallback(int attempt,boolean already,boolean streamStage,boolean gotFrames){return attempt>15&&!already&&(streamStage||gotFrames);}
    static int readFps(String body){
        java.util.regex.Matcher m=Pattern.compile("\"fps\"\\s*:\\s*(?:\"([0-9]{1,3})\"|([0-9]{1,3})(?=\\s*[,}]))").matcher(body);
        if(!m.find())return 0;
        int n=Integer.parseInt(m.group(1)!=null?m.group(1):m.group(2));return n>=1&&n<=120?n:0;
    }
    volatile int advertisedFps,acknowledgedFps;
    private final SocketMaker factory;
    private final InetAddress host;
    private final int controlPort, videoPort;
    private final AtomicBoolean closed=new AtomicBoolean();
    private final Object writeLock=new Object();
    private volatile Socket ctl, video;
    private volatile OutputStream out;
    private volatile boolean opened;
    private volatile Thread drain,keep;
    volatile String failure;
    CameraCtp(SocketMaker factory,InetAddress host){this(factory,host,CONTROL,VIDEO);}
    CameraCtp(SocketMaker factory,InetAddress host,int ctlPort,int vidPort){
        this.factory=factory;this.host=host;controlPort=ctlPort;videoPort=vidPort;
    }
    private Socket connect(boolean control)throws IOException{
        Socket s=factory.make();
        if(control)ctl=s;else video=s;
        if(closed.get()){s.close();throw new IOException("Sessão encerrada");}
        try{
            if(!control)try{s.setReceiveBufferSize(256*1024);}catch(SocketException ignored){}
            s.connect(new InetSocketAddress(host,control?controlPort:videoPort),4000);
            s.setSoTimeout(control?6000:6000);
            s.setTcpNoDelay(true);
            return s;
        }catch(IOException e){quiet(s);throw new IOException(control?"Câmera não respondeu na porta 3333":"Porta de vídeo 2229 não respondeu",e);}
    }
    private void send(String topic,String body)throws IOException {
        synchronized(writeLock){
            if(closed.get()||out==null)throw new IOException("Sessão encerrada");
            out.write(encode(topic,body));out.flush();
        }
    }
    private Message await(InputStream in,String topic)throws IOException{
        long deadline=System.nanoTime()+6_000_000_000L;
        for(int i=0;i<256&&System.nanoTime()<deadline;i++){
            Message m;
            try{m=read(in);}catch(SocketTimeoutException e){throw new IOException("Câmera não confirmou "+topic,e);}
            if(m.topic.equals("VIDEO_PARAM")&&notify(m))advertisedFps=readFps(m.body);
            if(m.topic.equals(topic)){
                if(rejected(m))throw new IOException("Câmera recusou "+topic);
                if(notify(m))return m;
            }
        }
        throw new IOException("Câmera não confirmou "+topic);
    }
    InputStream start(Consumer<String> progress)throws IOException{return start(progress,15);}
    InputStream start(Consumer<String> progress,int fps)throws IOException{
        fps=requestedRate(fps);
        progress.accept("Conectando ao serviço local da câmera…");
        try{
            Socket c=connect(true);out=new BufferedOutputStream(c.getOutputStream());
            InputStream in=new BufferedInputStream(c.getInputStream());
            progress.accept("Negociando sessão da câmera…");
            send("APP_ACCESS","{\"op\":\"PUT\",\"param\":{\"ver\":\"53\",\"type\":\"0\"}}");
            Message access=await(in,"APP_ACCESS");
            if(!value(access.body,"type","0"))throw new IOException("Câmera não aceitou o tipo de sessão observado");
            send("CTP_KEEP_ALIVE","{\"op\":\"PUT\",\"param\":{}}");
            send("VIDEO_CTRL","{\"op\":\"GET\",\"param\":{}}");
            progress.accept("Abrindo canal de vídeo local…");
            Socket v=connect(false);
            progress.accept("Solicitando transmissão · "+fps+" FPS…");
            try{
                send("OPEN_RT_STREAM","{\"op\":\"PUT\",\"param\":{\"format\":\"0\",\"h\":\"720\",\"w\":\"1280\",\"fps\":\""+fps+"\"}}");
                Message ack=await(in,"OPEN_RT_STREAM");
                if(!value(ack.body,"format","0"))throw new IOException("Formato da câmera não confirmado");
                acknowledgedFps=readFps(ack.body);
            }catch(IOException e){throw new StreamStartException(e.getMessage(),e);}
            opened=true;
            if(closed.get())throw new IOException("Sessão encerrada");
            c.setSoTimeout(35000);
            drain=new Thread(()->{
                try{while(!closed.get()){
                    Message m=read(in);
                    if(m.topic.equals("OPEN_RT_STREAM")&&rejected(m))throw new IOException("Câmera interrompeu a sessão");
                }}catch(IOException e){lost("Conexão de inicialização da câmera interrompida");}
            },"CTP leitura");drain.setDaemon(true);drain.start();
            keep=new Thread(()->{
                try{while(!closed.get()){Thread.sleep(10000);if(!closed.get())send("CTP_KEEP_ALIVE","{\"op\":\"PUT\",\"param\":{}}");}}
                catch(InterruptedException ignored){}
                catch(IOException e){lost("Falha ao manter sessão da câmera");}
            },"CTP manutenção");keep.setDaemon(true);keep.start();
            return new BufferedInputStream(v.getInputStream(),65536);
        }catch(IOException|RuntimeException e){close();throw e;}
    }
    private void lost(String why){if(!closed.get()){failure=why;quiet(video);quiet(ctl);}}
    private static void quiet(Socket s){if(s!=null)try{s.close();}catch(IOException ignored){}}
    @Override public void close(){
        if(!closed.compareAndSet(false,true))return;
        Thread k=keep;if(k!=null)k.interrupt();
        quiet(video);
        // Best effort, camera close only. This is executed off the UI thread.
        if(opened&&out!=null){
            try{synchronized(writeLock){out.write(encode("CLOSE_RT_STREAM","{\"op\":\"PUT\",\"param\":{\"status\":\"1\"}}"));out.flush();}}
            catch(IOException ignored){}
        }
        quiet(ctl);
        Thread d=drain;if(d!=null)d.interrupt();
    }
}
