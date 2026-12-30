package br.jp.rxfpv;
final class FrameTimingTest {
    static int checks;
    static void check(boolean ok){if(!ok)throw new AssertionError("check "+checks);checks++;}
    public static void main(String[] args){
        FrameTiming t=new FrameTiming();
        check(t.snapshot(1,0).count==0);
        check(!t.record(1,0,1,100,99));
        for(int i=1;i<=120;i++)check(t.record(1,0,i,100,100+i));
        check(!t.record(1,0,120,100,220));
        FrameTiming.Snapshot s=t.snapshot(1,0);
        check(s.count==120);check(s.p50==60);check(s.p95==114);
        check(t.record(1,0,121,100,221));
        check(t.snapshot(1,0).p95==115);
        check(t.snapshot(1,1).count==0);
        check(t.record(1,1,1,100,103));check(t.snapshot(1,1).p95==3);
        check(t.record(2,0,1,100,106));check(t.snapshot(2,0).count==1);
        check(!t.record(2,0,1,100,107));
        System.out.println(checks+" verificações aprovadas");
    }
}
