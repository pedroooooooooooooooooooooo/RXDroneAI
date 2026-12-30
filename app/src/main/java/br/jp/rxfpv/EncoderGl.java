package br.jp.rxfpv;

import android.graphics.Bitmap;
import android.opengl.*;
import android.view.Surface;
import java.io.IOException;
import java.nio.FloatBuffer;
import static android.opengl.EGL14.*;
import static android.opengl.GLES20.*;

/** Dedicated EGL context: never makes the FPV renderer's context current or reads its framebuffer. */
final class EncoderGl implements AutoCloseable {
    static final int EGL_RECORDABLE_ANDROID=0x3142;
    EGLDisplay display=EGL_NO_DISPLAY;
    EGLContext context=EGL_NO_CONTEXT;
    EGLSurface surface=EGL_NO_SURFACE;
    int program,texture,sw,sh,pos,uv;
    boolean initialized;
    final int width,height;
    final FloatBuffer vertices=FpvRenderer.buf(-1,-1,0,1, 1,-1,1,1, -1,1,0,0, 1,1,1,0);
    EncoderGl(Surface target,int w,int h)throws IOException{
        width=w;height=h;
        try{
            display=eglGetDisplay(EGL_DEFAULT_DISPLAY);
            if(display==EGL_NO_DISPLAY||!eglInitialize(display,new int[1],0,new int[1],0))throw new IOException("EGL não inicializou");
            initialized=true;
            if(!eglBindAPI(EGL_OPENGL_ES_API))throw new IOException("EGL API indisponível");
            int[] attrs={EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,
                EGL_SURFACE_TYPE,EGL_WINDOW_BIT,EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,EGL_RECORDABLE_ANDROID,1,EGL_NONE};
            EGLConfig[] configs=new EGLConfig[1];int[] count=new int[1];
            if(!eglChooseConfig(display,attrs,0,configs,0,1,count,0)||count[0]==0)throw new IOException("GPU sem superfície de gravação");
            context=eglCreateContext(display,configs[0],EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
            if(context==EGL_NO_CONTEXT)throw new IOException("Contexto da gravação indisponível");
            surface=eglCreateWindowSurface(display,configs[0],target,new int[]{EGL_NONE},0);
            if(surface==EGL_NO_SURFACE||!eglMakeCurrent(display,surface,surface,context))throw new IOException("Superfície de gravação indisponível");
            int a=FpvRenderer.shader(GL_VERTEX_SHADER,"attribute vec2 position; attribute vec2 coord; varying vec2 uv; void main(){gl_Position=vec4(position,0.,1.);uv=coord;}");
            int b=FpvRenderer.shader(GL_FRAGMENT_SHADER,"precision mediump float; uniform sampler2D tex; varying vec2 uv; void main(){gl_FragColor=texture2D(tex,uv);}");
            program=glCreateProgram();glAttachShader(program,a);glAttachShader(program,b);glLinkProgram(program);glDeleteShader(a);glDeleteShader(b);
            int[] result=new int[1];glGetProgramiv(program,GL_LINK_STATUS,result,0);
            if(result[0]==0)throw new IOException("Shader de gravação incompatível");
            pos=glGetAttribLocation(program,"position");uv=glGetAttribLocation(program,"coord");
            int tex=glGetUniformLocation(program,"tex");
            if(pos<0||uv<0||tex<0)throw new IOException("Parâmetros de gravação indisponíveis");
            glUseProgram(program);glUniform1i(tex,0);
            glGenTextures(1,result,0);texture=result[0];glBindTexture(GL_TEXTURE_2D,texture);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        }catch(IOException|RuntimeException|OutOfMemoryError e){close();throw e;}
    }
    void render(Bitmap b,long ptsUs)throws IOException{
        glViewport(0,0,width,height);glUseProgram(program);glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,texture);
        if(sw==b.getWidth()&&sh==b.getHeight())GLUtils.texSubImage2D(GL_TEXTURE_2D,0,0,0,b);
        else{GLUtils.texImage2D(GL_TEXTURE_2D,0,b,0);sw=b.getWidth();sh=b.getHeight();}
        vertices.position(0);glVertexAttribPointer(pos,2,GL_FLOAT,false,16,vertices);vertices.position(2);glVertexAttribPointer(uv,2,GL_FLOAT,false,16,vertices);
        glEnableVertexAttribArray(pos);glEnableVertexAttribArray(uv);glDrawArrays(GL_TRIANGLE_STRIP,0,4);
        glDisableVertexAttribArray(pos);glDisableVertexAttribArray(uv);
        if(glGetError()!=GL_NO_ERROR||!EGLExt.eglPresentationTimeANDROID(display,surface,ptsUs*1000L)||!eglSwapBuffers(display,surface))
            throw new IOException("GPU não entregou quadro ao encoder");
    }
    @Override public void close(){
        if(display==EGL_NO_DISPLAY)return;
        if(context!=EGL_NO_CONTEXT){
            if(surface!=EGL_NO_SURFACE&&eglMakeCurrent(display,surface,surface,context)){
                if(program!=0)glDeleteProgram(program);
                if(texture!=0)glDeleteTextures(1,new int[]{texture},0);
            }
            eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
        }
        if(surface!=EGL_NO_SURFACE)eglDestroySurface(display,surface);
        if(context!=EGL_NO_CONTEXT)eglDestroyContext(display,context);
        // Android EGL display is shared with GLSurfaceView. eglInitialize/eglTerminate
        // balance this worker's initialization; never destroy another thread's context.
        eglReleaseThread();if(initialized)eglTerminate(display);initialized=false;
        display=EGL_NO_DISPLAY;surface=EGL_NO_SURFACE;context=EGL_NO_CONTEXT;
    }
}
