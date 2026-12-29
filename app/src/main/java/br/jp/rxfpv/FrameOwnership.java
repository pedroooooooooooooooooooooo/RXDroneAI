package br.jp.rxfpv;

import java.util.concurrent.atomic.AtomicInteger;

/** A bounded ownership primitive; resource is released exactly once after all consumers are done. */
class FrameOwnership {
    private final AtomicInteger refs=new AtomicInteger(1);
    final boolean retain(){
        int n;
        do{n=refs.get();if(n<=0)return false;}while(!refs.compareAndSet(n,n+1));
        return true;
    }
    final void release(){
        int n=refs.decrementAndGet();
        if(n==0)onReleased();else if(n<0)throw new IllegalStateException("Quadro liberado duas vezes");
    }
    protected void onReleased(){}
    static final class Slot<T extends FrameOwnership>{
        private T value;
        synchronized T acquire(){T v=value;return v!=null&&v.retain()?v:null;}
        void clearIf(T expected){T old; synchronized(this){if(value!=expected)return;old=value;value=null;} if(old!=null)old.release();}
        void set(T v){
            T previous;
            synchronized(this){
                if(v!=null&&!v.retain())return;
                previous=value;value=v;
            }
            if(previous!=null)previous.release();
        }
    }
}
