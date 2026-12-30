package br.jp.rxfpv;
import android.opengl.*;
import android.content.Context;
import android.os.SystemClock;
import java.nio.*;
import java.io.*;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;
import static android.opengl.GLES20.*;

final class FpvRenderer implements GLSurfaceView.Renderer {
    final FrameOwnership.Slot<Picture> latest=new FrameOwnership.Slot<>();
    final String vert,linear,sharp,adjust;
    final FrameTiming timing=new FrameTiming();
    // Locations remain valid until this GL program/context is replaced.
    private Bindings linearBindings,sharpBindings,adjustBindings;
    private static final class Bindings {
        final int tex,position,coord,pixel,sharpness,noise,brightness,contrast,saturation;
        Bindings(int p) {
            tex=glGetUniformLocation(p,"tex");
            position=glGetAttribLocation(p,"position");
            coord=glGetAttribLocation(p,"coord");
            pixel=glGetUniformLocation(p,"pixel");
            sharpness=glGetUniformLocation(p,"sharpness");
            noise=glGetUniformLocation(p,"noiseReduction");
            brightness=glGetUniformLocation(p,"brightness");
            contrast=glGetUniformLocation(p,"contrast");
            saturation=glGetUniformLocation(p,"saturation");
            if(tex<0||position<0||coord<0)throw new IllegalStateException("Pipeline incompleto");
        }
    }
    final FloatBuffer input=buf(-1,-1,0,1, 1,-1,1,1, -1,1,0,0, 1,1,1,0);
    final FloatBuffer output=buf(-1,-1,0,0, 1,-1,1,0, -1,1,0,1, 1,1,1,1);
    final FloatBuffer cropped=buf(-1,-1,0,1, 1,-1,1,1, -1,1,0,0, 1,1,1,0);
    volatile VideoOptions options=VideoOptions.defaults();
    volatile boolean thermal=false,ready,light,paused;
    volatile int session,outputW,outputH,shownW,shownH;
    private volatile int shownSession,shownEpoch;
    volatile long drawn,shownAt=-1,shownIndex=-1,localMs;
    volatile String fault="";
    int vw,vh,srcTex,dstTex,fbo,lp,sp,ap,sw,sh,dw,dh;
    int cachedMode=-1,cachedSharp=-1,cachedNoise=-1;
    // Geometry depends on dimensions and preferences, not on frame identity.
    private int geometrySourceW,geometrySourceH,geometryViewW,geometryViewH;
    private VideoOptions geometryOptions;
    private boolean geometryHot;
    private int[] targetSize;
    private VideoOptions.Viewport targetViewport,nativeViewport;

    private void updateGeometry(VideoOptions opts,boolean hot){
        if(geometryOptions==opts && geometryHot==hot && geometrySourceW==sw &&
                geometrySourceH==sh && geometryViewW==vw && geometryViewH==vh)return;
        targetSize=opts.outputSize(sw,sh,hot);
        nativeViewport=VideoOptions.viewport(sw,sh,vw,vh,opts.fill);
        targetViewport=targetSize[0]==sw && targetSize[1]==sh ? nativeViewport :
                VideoOptions.viewport(targetSize[0],targetSize[1],vw,vh,opts.fill);
        geometryOptions=opts;geometryHot=hot;geometrySourceW=sw;geometrySourceH=sh;
        geometryViewW=vw;geometryViewH=vh;
    }
    boolean fboReady;
    Picture uploaded, enhancedPicture;
    static FloatBuffer buf(float... x){FloatBuffer b=ByteBuffer.allocateDirect(4*x.length).order(ByteOrder.nativeOrder()).asFloatBuffer();b.put(x).position(0);return b;}
    FpvRenderer(Context c)throws IOException{vert=asset(c,"screen.vert");linear=asset(c,"linear.frag");sharp=asset(c,"upscale.frag");adjust=asset(c,"adjust.frag");}
    static String asset(Context c,String name)throws IOException{
        try(InputStream in=c.getAssets().open(name);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);
            return out.toString("UTF-8");
        }
    }
    static int shader(int type,String src){
        int s=glCreateShader(type);glShaderSource(s,src);glCompileShader(s);
        int[] ok={0};glGetShaderiv(s,GL_COMPILE_STATUS,ok,0);
        if(ok[0]==0){glDeleteShader(s);throw new IllegalStateException("Shader incompatível");}return s;
    }
    int program(String fs){
        int p=glCreateProgram(),a=shader(GL_VERTEX_SHADER,vert),b=shader(GL_FRAGMENT_SHADER,fs);
        glAttachShader(p,a);glAttachShader(p,b);glLinkProgram(p);glDeleteShader(a);glDeleteShader(b);
        int[] ok={0};glGetProgramiv(p,GL_LINK_STATUS,ok,0);
        if(ok[0]==0){glDeleteProgram(p);throw new IllegalStateException("Pipeline incompatível");}return p;
    }
    int texture(){
        int[] id=new int[1];glGenTextures(1,id,0);glBindTexture(GL_TEXTURE_2D,id[0]);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);return id[0];
    }
    public void onSurfaceCreated(GL10 gl,EGLConfig c){
        ready=false;uploaded=null;enhancedPicture=null;sw=sh=dw=dh=0;fault="";sp=ap=0;fboReady=false;cachedMode=cachedSharp=cachedNoise=-1;
        linearBindings=sharpBindings=adjustBindings=null;
        try{
            lp=program(linear);linearBindings=new Bindings(lp);srcTex=texture();
            try{sp=program(sharp);sharpBindings=new Bindings(sp);}catch(RuntimeException e){fault="Nitidez adaptativa indisponível; bilinear disponível";sp=0;}
            try{ap=program(adjust);adjustBindings=new Bindings(ap);}catch(RuntimeException e){fault="Ajustes de cor indisponíveis";ap=0;}
            try{dstTex=texture();int[] a=new int[1];glGenFramebuffers(1,a,0);fbo=a[0];
                int error=glGetError();fboReady=dstTex!=0&&fbo!=0&&error==GL_NO_ERROR;if(error!=GL_NO_ERROR)clearErrors();
            }catch(RuntimeException e){fboReady=false;}
            if(!fboReady)fault="Upscaling GPU indisponível; resolução original";
            ready=true;
        }catch(RuntimeException e){fault="OpenGL indisponível";}
        glClearColor(0,0,0,1);
    }
    public void onSurfaceChanged(GL10 gl,int w,int h){vw=w;vh=h;}
    static void clearErrors(){for(int i=0;i<8&&glGetError()!=GL_NO_ERROR;i++){} }
    boolean buffer(int w,int h){
        if(dw!=w||dh!=h){
            glBindTexture(GL_TEXTURE_2D,dstTex);
            glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,null);
            glBindFramebuffer(GL_FRAMEBUFFER,fbo);glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,dstTex,0);
            int status=glCheckFramebufferStatus(GL_FRAMEBUFFER),error=glGetError();
            if(status!=GL_FRAMEBUFFER_COMPLETE||error!=GL_NO_ERROR){glBindFramebuffer(GL_FRAMEBUFFER,0);clearErrors();fault="FHD indisponível na GPU";fboReady=false;return false;}
            dw=w;dh=h;enhancedPicture=null;
        }else glBindFramebuffer(GL_FRAMEBUFFER,fbo);
        return true;
    }
    void draw(int prog,int tex,FloatBuffer data,VideoOptions opts){
        Bindings loc=prog==lp?linearBindings:prog==sp?sharpBindings:adjustBindings;
        if(loc==null)throw new IllegalStateException("Pipeline sem parâmetros");
        glUseProgram(prog);glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,tex);
        glUniform1i(loc.tex,0);
        int ps=loc.position,uv=loc.coord;
        data.position(0);glVertexAttribPointer(ps,2,GL_FLOAT,false,16,data);data.position(2);glVertexAttribPointer(uv,2,GL_FLOAT,false,16,data);
        glEnableVertexAttribArray(ps);glEnableVertexAttribArray(uv);
        if(prog==sp){
            if(loc.pixel>=0)glUniform2f(loc.pixel,1f/sw,1f/sh);
            if(loc.sharpness>=0)glUniform1f(loc.sharpness,opts.sharpness/100f);
            if(loc.noise>=0)glUniform1f(loc.noise,opts.noise/100f);
        }else if(prog==ap){
            if(loc.brightness>=0)glUniform1f(loc.brightness,opts.brightness/100f);
            if(loc.contrast>=0)glUniform1f(loc.contrast,opts.contrast/100f);
            if(loc.saturation>=0)glUniform1f(loc.saturation,opts.saturation/100f);
        }
        glDrawArrays(GL_TRIANGLE_STRIP,0,4);glDisableVertexAttribArray(ps);glDisableVertexAttribArray(uv);
    }
    FloatBuffer framing(boolean up){
        VideoOptions.Viewport v=up?targetViewport:nativeViewport;
        glViewport(v.x,v.y,v.w,v.h);
        if(v.u==0f&&v.v==0f)return up?output:input;
        float bottom=up?v.v:1-v.v,top=up?1-v.v:v.v;
        cropped.clear();
        // Keep orientation of the original or FBO while centrally cropping UV.
        cropped.put(-1).put(-1).put(v.u).put(bottom);
        cropped.put(1).put(-1).put(1-v.u).put(bottom);
        cropped.put(-1).put(1).put(v.u).put(top);
        cropped.put(1).put(1).put(1-v.u).put(top);cropped.position(0);
        return cropped;
    }
    boolean hasRecentFrame(int expectedSession,int expectedEpoch,long now){
        long received=shownAt;
        return received>=0 && now>=received && now-received<=900 &&
                shownSession==expectedSession && shownEpoch==expectedEpoch;
    }
    public void onDrawFrame(GL10 gl){
        glBindFramebuffer(GL_FRAMEBUFFER,0);glViewport(0,0,vw,vh);glClear(GL_COLOR_BUFFER_BIT);
        Picture pic=latest.acquire();long now=SystemClock.elapsedRealtime();
        try{
        if(paused||!ready||pic==null||pic.session!=session||now-pic.received>900||now<pic.received||vw<1||vh<1){
            shownAt=-1;shownIndex=-1;uploaded=null;enhancedPicture=null;return;
        }
        boolean changed=pic!=uploaded;
        try{
            if(changed){
                int w=pic.bitmap.getWidth(),h=pic.bitmap.getHeight();
                glBindTexture(GL_TEXTURE_2D,srcTex);
                if(sw==w&&sh==h)GLUtils.texSubImage2D(GL_TEXTURE_2D,0,0,0,pic.bitmap);
                else GLUtils.texImage2D(GL_TEXTURE_2D,0,pic.bitmap,0);
                if(glGetError()!=GL_NO_ERROR)throw new IllegalStateException("Falha no upload");
                sw=w;sh=h;uploaded=pic;
            }
            VideoOptions opts=options;
            boolean hot=thermal;
            updateGeometry(opts,hot||light);
            int w=targetSize[0],h=targetSize[1];
            boolean up=fboReady&&(w!=sw||h!=sh);
            int mode=opts.scale==VideoOptions.ADAPTIVE&&sp!=0&&!light?VideoOptions.ADAPTIVE:VideoOptions.BILINEAR;
            boolean tint=ap!=0&&!hot&&!light&&opts.tinted();
            boolean direct=up && VideoOptions.directScale(targetViewport,w,h,tint);
            if(up&&!direct){
                if(buffer(w,h)){
                    if(enhancedPicture!=pic||cachedMode!=mode||cachedSharp!=opts.sharpness||cachedNoise!=opts.noise){
                        glViewport(0,0,w,h);draw(mode==VideoOptions.ADAPTIVE?sp:lp,srcTex,input,opts);
                        enhancedPicture=pic;cachedMode=mode;cachedSharp=opts.sharpness;cachedNoise=opts.noise;
                    }
                    if(glGetError()!=GL_NO_ERROR){clearErrors();fboReady=false;fault="Upscaling em pausa por erro";up=false;}
                    glBindFramebuffer(GL_FRAMEBUFFER,0);
                }else up=false;
            }
            if(!up){w=sw;h=sh;}
            int tex=up&&!direct?dstTex:srcTex;
            FloatBuffer coords=framing(up);
            // The source bitmap uses the opposite vertical orientation from the FBO.
            if(direct)coords=input;
            int finalProgram=direct&&mode==VideoOptions.ADAPTIVE?sp:tint?ap:lp;
            draw(finalProgram,tex,coords,opts);
            int err=glGetError();
            if(err!=GL_NO_ERROR&&direct&&finalProgram==sp){
                clearErrors();sp=0;fault="Nitidez indisponível; usando bilinear";
                draw(lp,tex,coords,opts);err=glGetError();
            }
            if(err!=GL_NO_ERROR&&tint){
                clearErrors();ap=0;fault="Ajustes de cor em pausa por erro";
                draw(lp,tex,coords,opts);err=glGetError();
            }
            if(err!=GL_NO_ERROR)throw new IllegalStateException("Falha na GPU");
            if(paused||pic.session!=session){glClear(GL_COLOR_BUFFER_BIT);shownAt=-1;shownIndex=-1;uploaded=null;enhancedPicture=null;return;}
            outputW=w;outputH=h;shownW=sw;shownH=sh;shownIndex=pic.index;
            shownSession=pic.session;shownEpoch=pic.epoch;shownAt=pic.received;
            long submitted=SystemClock.elapsedRealtime();
            if(timing.record(pic.session,pic.epoch,pic.index,pic.received,submitted)){
                localMs=submitted-pic.received;drawn++;
            }
        }catch(RuntimeException e){fault="Erro de exibição OpenGL";ready=false;shownAt=-1;glBindFramebuffer(GL_FRAMEBUFFER,0);glViewport(0,0,vw,vh);glClear(GL_COLOR_BUFFER_BIT);}
        }finally{if(pic!=null)pic.release();}
    }
}
