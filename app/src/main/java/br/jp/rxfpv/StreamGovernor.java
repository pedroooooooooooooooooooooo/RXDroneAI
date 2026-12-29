package br.jp.rxfpv;

/** Hysteresis: reduce optional work only if phone is falling behind the source. */
final class StreamGovernor {
    private int bad,good;
    private boolean light;
    boolean update(double rx,double decoded,double shown,long ageMs,boolean thermal,boolean paused){
        if(thermal){light=true;bad=0;good=0;return light;}
        if(paused||rx<3){bad=0;good=0;return light;}
        boolean overloaded=decoded<rx*.78||shown<rx*.78||ageMs>120;
        if(overloaded){good=0;if(++bad>=2)light=true;}
        else{bad=0;if(++good>=4){light=false;good=4;}}
        return light;
    }
    void reset(){bad=good=0;light=false;}
}
