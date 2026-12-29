"""Extract contiguous TCP video bytes from the user's RAW-IP PCAP.
Only reads the observed inbound stream (192.168.80.1:2229). No communication."""
import struct,sys
from pathlib import Path
source=Path(sys.argv[1]);outpath=Path(sys.argv[2])
if outpath.exists():raise SystemExit("Escolha um caminho de saída novo.")
chosen=None;parts=[];bytes_out=0
with source.open('rb') as f:
    h=f.read(24)
    if len(h)!=24 or h[:4]!=b'\xd4\xc3\xb2\xa1' or struct.unpack_from('<I',h,20)[0]!=101:raise ValueError("PCAP RAW-IP esperado")
    while h:=f.read(16):
        if len(h)!=16:raise ValueError("PCAP truncado")
        _,_,n,_=struct.unpack('<4I',h)
        if not 1<=n<=65536:raise ValueError("Pacote fora do limite")
        p=f.read(n)
        if len(p)!=n:raise ValueError("PCAP truncado")
        if len(p)<40 or p[0]>>4!=4 or p[9]!=6 or p[12:16]!=bytes([192,168,80,1]):continue
        i=(p[0]&15)*4
        if i<20 or len(p)<i+20:continue
        a,b,seq,ack=struct.unpack_from('!HHII',p,i)
        if a!=2229:continue
        flag=p[i+13];j=i+(p[i+12]>>4)*4;last=struct.unpack_from('!H',p,2)[0]
        if chosen is None:
            if flag&18!=18:continue
            chosen=b;next_seq=(seq+1)&0xffffffff
        if b!=chosen or flag&2 or last==j:continue
        if not i+20<=j<=last<=len(p):raise ValueError("TCP truncado")
        d=(seq-next_seq)&0xffffffff
        if 0<d<0x80000000:raise ValueError("Lacuna TCP")
        overlap=(next_seq-seq)&0xffffffff
        if overlap>=last-j:continue
        v=p[j+overlap:last];parts.append(v);bytes_out+=len(v);next_seq=(next_seq+len(v))&0xffffffff
if not parts:raise ValueError("Nenhum vídeo de entrada observado")
with outpath.open('xb') as o:
    for b in parts:o.write(b)
print(f"{bytes_out} bytes de vídeo reagrupados; nenhum comando analisado.")
