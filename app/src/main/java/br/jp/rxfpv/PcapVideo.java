package br.jp.rxfpv;
import java.io.*;
/** Offline, strictly scoped RAW-IP classic PCAP reader. It never interprets control payloads. */
final class PcapVideo extends InputStream {
    final InputStream in;
    final byte[] header=new byte[16];
    byte[] payload=new byte[0];int pos;
    long next=-1;int sourcePort=-1;boolean finished;
    PcapVideo(InputStream raw)throws IOException{
        in=new BufferedInputStream(raw,65536);
        byte[] h=new byte[24];
        CameraStream.readFully(in,h,h.length,false);
        if(CameraStream.u32(h,0)!=0xa1b2c3d4L||CameraStream.u32(h,20)!=101)
            throw new IOException("Selecione PCAP clássico RAW-IP do PCAPdroid");
    }
    static int u16(byte[] p,int i){return ((p[i]&255)<<8)|(p[i+1]&255);}
    static long seq(byte[] p,int i){return ((long)u16(p,i)<<16)|u16(p,i+2);}
    boolean load()throws IOException{
        if(finished)return false;
        while(CameraStream.readFully(in,header,16,true)>=0){
            long size=CameraStream.u32(header,8);
            if(size<1||size>65536)throw new IOException("PCAP fora dos limites");
            byte[] p=new byte[(int)size];CameraStream.readFully(in,p,p.length,false);
            if(p.length<40||(p[0]>>>4&15)!=4||p[9]!=6)continue;
            int ih=(p[0]&15)*4;if(ih<20||p.length<ih+20)continue;
            if((p[12]&255)!=192||(p[13]&255)!=168||(p[14]&255)!=80||p[15]!=1||u16(p,ih)!=2229)continue;
            int cp=u16(p,ih+2),flags=p[ih+13]&255;
            if(sourcePort<0){
                if((flags&18)!=18)continue; sourcePort=cp;next=(seq(p,ih+4)+1)&0xffffffffL;
            }
            if(cp!=sourcePort)continue;
            int th=(p[ih+12]>>>4&15)*4, start=ih+th,end=u16(p,2);
            if(th<20||start>end||end>p.length)throw new IOException("Pacote de vídeo truncado");
            if((flags&2)!=0||start==end)continue;
            long s=seq(p,ih+4),diff=(s-next)&0xffffffffL;
            if(diff!=0 && diff<0x80000000L)throw new EOFException("Lacuna TCP na gravação");
            long overlap=(next-s)&0xffffffffL;
            if(overlap>=end-start)continue;
            start+=(int)overlap;
            payload=java.util.Arrays.copyOfRange(p,start,end);pos=0;
            next=(next+payload.length)&0xffffffffL;return true;
        }
        finished=true;return false;
    }
    public int read()throws IOException{if(pos==payload.length&&!load())return -1;return payload[pos++]&255;}
    public int read(byte[] b,int off,int len)throws IOException{
        if(len==0)return 0;
        if(pos==payload.length&&!load())return -1;
        int n=Math.min(len,payload.length-pos);System.arraycopy(payload,pos,b,off,n);pos+=n;return n;
    }
    public void close()throws IOException{in.close();}
}
