package br.jp.rxfpv;
import java.io.*;

/** Observed, revision-specific, read-only video records, not a vendor API. */
final class CameraStream {
    static final int HEADER=20, MAX_JPEG=2*1024*1024, MAX_PIXELS=9000000;
    static long u32(byte[] b,int i) {
        return ((long)b[i]&255)|(((long)b[i+1]&255)<<8)|(((long)b[i+2]&255)<<16)|(((long)b[i+3]&255)<<24);
    }
    static int readFully(InputStream in,byte[] a,int n,boolean boundary)throws IOException{
        int p=0;
        while(p<n){
            int k=in.read(a,p,n-p);
            if(k<0){if(boundary&&p==0)return -1;throw new EOFException("Registro incompleto");}
            if(k==0)throw new IOException("Leitura sem progresso");
            p+=k;
        }
        return n;
    }
    static final class Frame {
        final long index;final byte[] jpeg;final int width,height;
        Frame(long k,byte[] b,int w,int h){index=k;jpeg=b;width=w;height=h;}
    }
    private final InputStream in;
    private final byte[] head=new byte[HEADER];
    CameraStream(InputStream in){this.in=in;}
    Frame next()throws IOException{
        if(readFully(in,head,HEADER,true)<0)return null;
        long len=u32(head,8);
        if(u32(head,0)!=2 || len<16 || len>MAX_JPEG || u32(head,12)!=0 || u32(head,16)!=0)
            throw new IOException("Formato de quadro diferente da captura L900");
        byte[] b=new byte[(int)len];
        readFully(in,b,b.length,false);
        int[] dim=dimensions(b);
        return new Frame(u32(head,4),b,dim[0],dim[1]);
    }
    static int[] dimensions(byte[] b)throws IOException{
        if(b.length<16||(b[0]&255)!=255||(b[1]&255)!=216)throw new IOException("JPEG inválido");
        int p=2,w=0,h=0;boolean eoi=false;
        for(int i=b.length-2;i>=2;i--){if((b[i]&255)==255&&(b[i+1]&255)==217){eoi=true;break;}}
        if(!eoi)throw new IOException("JPEG incompleto");
        while(p+3<b.length){
            if((b[p++]&255)!=255)break;
            while(p<b.length&&(b[p]&255)==255)p++;
            if(p>=b.length)break;
            int m=b[p++]&255;
            if(m==218||m==217)break;
            if(m==1||(m>=208&&m<=215))continue;
            if(p+2>b.length)break;
            int n=((b[p]&255)<<8)|(b[p+1]&255);
            if(n<2||p+n>b.length)break;
            if(m==192||m==193||m==194){
                if(n<8)break;
                h=((b[p+3]&255)<<8)|(b[p+4]&255);w=((b[p+5]&255)<<8)|(b[p+6]&255);
                if(w<1||h<1||w>4096||h>4096||(long)h*w>MAX_PIXELS)break;
                return new int[]{w,h};
            }
            p+=n;
        }
        throw new IOException("Dimensões JPEG inválidas ou não suportadas");
    }
}
