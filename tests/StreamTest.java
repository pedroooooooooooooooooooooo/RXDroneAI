package br.jp.rxfpv;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/** Reads the provided capture without opening any socket to the aircraft. */
public class StreamTest {
 static int checks;
 static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);checks++;}
 static long frames(InputStream in,boolean decode)throws Exception{
    CameraStream s=new CameraStream(in);long count=0,last=-1;
    try{
       CameraStream.Frame f;
       while((f=s.next())!=null){
          if(last>=0)check(f.index==((last+1)&0xffffffffL),"sequência");
          last=f.index;count++;
          check(f.width==1280&&f.height==720,"dimensão");
          if(decode){java.awt.image.BufferedImage b=ImageIO.read(new ByteArrayInputStream(f.jpeg));check(b!=null&&b.getWidth()==1280&&b.getHeight()==720,"JPEG");b.flush();}
       }
    }catch(EOFException e){check("Registro incompleto".equals(e.getMessage()),"apenas último registro parcial");}
    return count;
 }
 static void invalid(byte[] b)throws Exception{
    try{new CameraStream(new ByteArrayInputStream(b)).next();throw new AssertionError("registro inválido");}
    catch(IOException e){check(true,"recusa");}
 }
 public static void main(String[] args)throws Exception{
    Path cap=Paths.get(args[0]),stream=Paths.get(args[1]);
    long t=System.nanoTime();long n;
    try(InputStream f=new PcapVideo(Files.newInputStream(cap))){n=frames(f,true);}
    check(n==253,"253 quadros reais");
    System.out.printf(Locale.ROOT,"PCAP RAW-IP: %d JPEGs decodificados, tempo JVM %.2f s (inclui validação de todos os pixels).%n",n,(System.nanoTime()-t)/1e9);
    byte[] data=Files.readAllBytes(stream);
    CameraStream.Frame first=new CameraStream(new ByteArrayInputStream(data)).next();
    int firstSize=20+first.jpeg.length;
    invalid(new byte[20]);byte[] z=Arrays.copyOf(data,firstSize);z[8]=(byte)255;z[9]=(byte)255;z[10]=(byte)255;z[11]=127;invalid(z);
    invalid(Arrays.copyOf(data,13));invalid(Arrays.copyOf(data,firstSize-1));z=Arrays.copyOf(data,firstSize);z[20]=0;invalid(z);
    byte[] firstBytes=Arrays.copyOf(data,firstSize);
    // Arbitrary TCP chunking: a local server sends the exact video stream. Client never writes payload.
    try(ServerSocket srv=new ServerSocket(0,1,InetAddress.getLoopbackAddress())){
       final Throwable[] error={null};
       Thread server=new Thread(()->{
          try(Socket sock=srv.accept()){
             sock.setSoTimeout(300);OutputStream out=sock.getOutputStream();
             for(int off=0;off<data.length;){int size=Math.min(733,data.length-off);out.write(data,off,size);off+=size;}
             sock.shutdownOutput();
             if(sock.getInputStream().read()!=-1)throw new IOException("payload inesperado");
          }catch(Throwable ex){error[0]=ex;}
       });
       server.start();
       try(Socket sock=new Socket(InetAddress.getLoopbackAddress(),srv.getLocalPort())){
          sock.setSoTimeout(5000);check(frames(new BufferedInputStream(sock.getInputStream()),false)==253,"TCP fragmentado");
       }
       server.join(4000);check(!server.isAlive()&&error[0]==null,"TCP sem payload cliente");
    }
    // Every offset near the header/payload boundary must reject truncation.
    for(int i=1;i<20;i++)invalid(Arrays.copyOf(firstBytes,i));
    for(int i=1;i<30;i++)invalid(Arrays.copyOf(firstBytes,firstSize-i));
    System.out.println("OK: "+checks+" verificações; 253 registros TCP, cliente sem payload, limites, truncamento.");
 }
}
