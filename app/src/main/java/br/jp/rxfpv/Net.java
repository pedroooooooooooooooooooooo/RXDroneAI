package br.jp.rxfpv;
import android.content.Context;
import android.net.*;
import java.net.*;
import java.io.*;

/** Select local Wi-Fi by subnet, regardless of Android Internet validation. */
final class Net {
    static final String IP="192.168.80.1"; static final int PORT=2229;
    static int ip(byte[] b){return (b[0]&255)<<24|(b[1]&255)<<16|(b[2]&255)<<8|(b[3]&255);}
    static boolean sameSubnet(byte[] a,int prefix,byte[] b){
        if(a.length!=4||b.length!=4||prefix<1||prefix>30)return false;
        int mask=-1<<(32-prefix), x=ip(a),y=ip(b);
        return x!=y&&(x&mask)==(y&mask)&&(y&~mask)!=0&&(y&~mask)!=~mask;
    }
    static Network wifi(Context ctx)throws IOException {
        ConnectivityManager m=ctx.getSystemService(ConnectivityManager.class);
        byte[] remote=new byte[]{(byte)192,(byte)168,80,1};
        Network pick=null;
        for(Network n:m.getAllNetworks()){
            NetworkCapabilities c=m.getNetworkCapabilities(n);LinkProperties p=m.getLinkProperties(n);
            if(c==null||p==null||!c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)||c.hasTransport(NetworkCapabilities.TRANSPORT_VPN))continue;
            for(LinkAddress a:p.getLinkAddresses()){
                if(!sameSubnet(a.getAddress().getAddress(),a.getPrefixLength(),remote))continue;
                if(pick!=null&&!pick.equals(n))throw new IOException("Mais de uma rede compatível");
                pick=n;
            }
        }
        if(pick==null)throw new IOException("Conecte ao Wi-Fi do L900 (sub-rede 192.168.80.1)");
        return pick;
    }
    static String signal(Context ctx,Network n){
        if(n==null || android.os.Build.VERSION.SDK_INT<29)return "";
        NetworkCapabilities caps=ctx.getSystemService(ConnectivityManager.class).getNetworkCapabilities(n);
        if(caps==null)return "";
        int dbm=caps.getSignalStrength();
        return dbm>=-127 && dbm<0?" · sinal "+dbm+" dBm":"";
    }
    static CameraCtp camera(Network n)throws IOException {
        return new CameraCtp(()->n.getSocketFactory().createSocket(),
            InetAddress.getByAddress(new byte[]{(byte)192,(byte)168,80,1}));
    }
}
