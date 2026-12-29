package br.jp.rxfpv;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public final class PerformanceTest {
    static int checks;
    static void check(boolean v,String msg){if(!v)throw new AssertionError(msg);checks++;}
    static final class TestFrame extends FrameOwnership {
        final AtomicInteger freed;final AtomicBoolean done=new AtomicBoolean();
        TestFrame(AtomicInteger f){freed=f;}
        @Override protected void onReleased(){if(!done.compareAndSet(false,true))throw new AssertionError("freed twice");freed.incrementAndGet();}
    }
    public static void main(String[] args)throws Exception{
        StreamGovernor g=new StreamGovernor();
        for(int i=0;i<10;i++)check(!g.update(7,7,7,15,false,false),"slow source alone not overload");
        check(!g.update(30,30,10,50,false,false),"hysteresis");
        check(g.update(30,30,10,50,false,false),"activate light");
        for(int i=0;i<3;i++)check(g.update(30,30,30,20,false,false),"stable recovery wait");
        check(!g.update(30,30,30,20,false,false),"recover after four windows");
        check(g.update(30,30,30,20,true,false),"thermal");
        g.reset();check(!g.update(30,0,0,0,false,true),"intentional pause");
        MediaTimeline sixty=new MediaTimeline(60);
        check(sixty.accept(1000)==0&&sixty.accept(1016)==16000&&sixty.accept(1033)==33000,"60 timing, no manufactured frames");
        AtomicInteger freed=new AtomicInteger();FrameOwnership.Slot<TestFrame> slot=new FrameOwnership.Slot<>();
        TestFrame first=new TestFrame(freed);slot.set(first);
        TestFrame held=slot.acquire();first.release();slot.set(null);
        check(!held.done.get(),"active reader protects resource");held.release();
        check(held.done.get()&&!held.retain(),"freed exactly when last reference gone");
        int n=10000;
        ExecutorService ex=Executors.newFixedThreadPool(4);AtomicBoolean done=new AtomicBoolean();
        Future<?>[] readers=new Future<?>[4];
        for(int i=0;i<4;i++)readers[i]=ex.submit(()->{
            while(!done.get()){
                TestFrame f=slot.acquire();if(f!=null){if(f.done.get())throw new AssertionError("use after release");f.release();}
                Thread.yield();
            }
        });
        for(int i=0;i<n;i++){
            TestFrame f=new TestFrame(freed);slot.set(f);
            if(i%5==0)slot.clearIf(f);
            f.release();
        }
        slot.set(null);done.set(true);for(Future<?> f:readers)f.get(10,TimeUnit.SECONDS);ex.shutdownNow();
        check(freed.get()==n+1,"all resources released");
        System.out.println("Fluidez: "+checks+" verificações; "+n+" quadros simulados com 4 leitores concorrentes; sem uso após liberação.");
    }
}
