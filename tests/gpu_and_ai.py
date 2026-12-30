"""Tests actual GLSL files using a headless Mesa EGL context + LiteRT on captured JPEGs.
Requires PyOpenGL, ai-edge-litert, NumPy, Pillow. No network. No user frame files emitted."""
import os,sys,time,io,struct
from pathlib import Path
import numpy as np
from PIL import Image
os.environ.setdefault("EGL_PLATFORM","surfaceless")
os.environ.setdefault("PYOPENGL_PLATFORM","egl")
from OpenGL import EGL as E, GLES2 as G
from OpenGL.GL import shaders
from ai_edge_litert.interpreter import Interpreter
assets=Path(__file__).resolve().parents[1]/"app/src/main/assets"
raw=Path(sys.argv[1]).read_bytes()
frames=[];p=0;count=0
while p+20<=len(raw):
    f=struct.unpack_from("<5I",raw,p);n=f[2]
    if n>2097152 or p+20+n>len(raw):break
    if count%21==0:
        im=Image.open(io.BytesIO(raw[p+20:p+20+n])).convert("RGB")
        assert im.size==(1280,720);frames.append(im)
    count+=1;p+=20+n
assert count==253
i=Interpreter(model_path=str(assets/"detector.tflite"),num_threads=2)
i.allocate_tensors()
ins=i.get_input_details();outs=i.get_output_details()
assert ins[0]['shape'].tolist()==[1,320,320,3] and ins[0]['dtype']==np.uint8
assert [t['shape'].tolist() for t in outs]==[[1,25,4],[1,25],[1,25],[1]]
times=[];valid=0
for im in frames:
    target=Image.new("RGB",(320,320),(127,127,127));target.paste(im.resize((320,180)),(0,70))
    i.set_tensor(ins[0]["index"],np.asarray(target,dtype=np.uint8)[None])
    start=time.monotonic();i.invoke();times.append(1000*(time.monotonic()-start))
    b,c,s,n=(i.get_tensor(x["index"]) for x in outs)
    assert all(np.isfinite(a).all() for a in (b,c,s,n))
    valid+=sum(.5<=float(q)<=1 for q in s[0][:int(n[0])])
print(f"IA LiteRT CPU x86_64 — {len(frames)} quadros reais, p50 {np.median(times):.1f} ms; p95 {np.percentile(times,95):.1f} ms, {valid} escores >=0,50 (sem ground truth).")
d=E.eglGetDisplay(E.EGL_DEFAULT_DISPLAY);ma=E.EGLint();mi=E.EGLint();assert E.eglInitialize(d,ma,mi)
a=(E.EGLint*13)(E.EGL_SURFACE_TYPE,E.EGL_PBUFFER_BIT,E.EGL_RENDERABLE_TYPE,E.EGL_OPENGL_ES2_BIT,E.EGL_RED_SIZE,8,E.EGL_GREEN_SIZE,8,E.EGL_BLUE_SIZE,8,E.EGL_ALPHA_SIZE,8,E.EGL_NONE)
cfg=(E.EGLConfig*1)();n=E.EGLint();assert E.eglChooseConfig(d,a,cfg,1,n) and n.value==1
pp=(E.EGLint*5)(E.EGL_WIDTH,1920,E.EGL_HEIGHT,1080,E.EGL_NONE)
surface=E.eglCreatePbufferSurface(d,cfg[0],pp)
con=(E.EGLint*3)(E.EGL_CONTEXT_CLIENT_VERSION,2,E.EGL_NONE);ctx=E.eglCreateContext(d,cfg[0],E.EGL_NO_CONTEXT,con)
assert E.eglMakeCurrent(d,surface,surface,ctx)
from OpenGL import GL
print("Renderer de teste:",GL.glGetString(GL.GL_RENDERER).decode())
def program(name):
    return shaders.compileProgram(shaders.compileShader((assets/"screen.vert").read_text(),GL.GL_VERTEX_SHADER),shaders.compileShader((assets/name).read_text(),GL.GL_FRAGMENT_SHADER))
sp=program("upscale.frag");lp=program("linear.frag");ap=program("adjust.frag")
src,dst=GL.glGenTextures(2)
def init_texture(t):
    GL.glBindTexture(GL.GL_TEXTURE_2D,t)
    for k,v in [(GL.GL_TEXTURE_MIN_FILTER,GL.GL_LINEAR),(GL.GL_TEXTURE_MAG_FILTER,GL.GL_LINEAR),(GL.GL_TEXTURE_WRAP_S,GL.GL_CLAMP_TO_EDGE),(GL.GL_TEXTURE_WRAP_T,GL.GL_CLAMP_TO_EDGE)]:
        GL.glTexParameteri(GL.GL_TEXTURE_2D,k,v)
init_texture(dst);GL.glTexImage2D(GL.GL_TEXTURE_2D,0,GL.GL_RGBA,1920,1080,0,GL.GL_RGBA,GL.GL_UNSIGNED_BYTE,None)
fbo=GL.glGenFramebuffers(1);GL.glBindFramebuffer(GL.GL_FRAMEBUFFER,fbo);GL.glFramebufferTexture2D(GL.GL_FRAMEBUFFER,GL.GL_COLOR_ATTACHMENT0,GL.GL_TEXTURE_2D,dst,0)
assert GL.glCheckFramebufferStatus(GL.GL_FRAMEBUFFER)==GL.GL_FRAMEBUFFER_COMPLETE
GL.glViewport(0,0,1920,1080)
verts=np.array([-1,-1,0,1, 1,-1,1,1, -1,1,0,0, 1,1,1,0],np.float32)
def draw(p,t,coords,sharp=0.34,brightness=0.,contrast=1.,saturation=1.,noise=0.):
    GL.glUseProgram(p);GL.glActiveTexture(GL.GL_TEXTURE0);GL.glBindTexture(GL.GL_TEXTURE_2D,t);GL.glUniform1i(GL.glGetUniformLocation(p,'tex'),0)
    ix=GL.glGetAttribLocation(p,'position');ic=GL.glGetAttribLocation(p,'coord')
    a=np.ascontiguousarray(coords.reshape(4,4)[:,:2]);b=np.ascontiguousarray(coords.reshape(4,4)[:,2:])
    GL.glVertexAttribPointer(ix,2,GL.GL_FLOAT,False,0,a);GL.glVertexAttribPointer(ic,2,GL.GL_FLOAT,False,0,b)
    GL.glEnableVertexAttribArray(ix);GL.glEnableVertexAttribArray(ic)
    px=GL.glGetUniformLocation(p,"pixel")
    if px!=-1:GL.glUniform2f(px,1/1280,1/720)
    for key,value in [('sharpness',sharp),('noiseReduction',noise),('brightness',brightness),('contrast',contrast),('saturation',saturation)]:
        idx=GL.glGetUniformLocation(p,key)
        if idx!=-1:GL.glUniform1f(idx,value)
    GL.glDrawArrays(GL.GL_TRIANGLE_STRIP,0,4);GL.glDisableVertexAttribArray(ix);GL.glDisableVertexAttribArray(ic)
    GL.glFinish()
times=[];contrast=[]
for im in frames:
    init_texture(src);data=np.array(im.convert("RGBA"))
    GL.glTexImage2D(GL.GL_TEXTURE_2D,0,GL.GL_RGBA,1280,720,0,GL.GL_RGBA,GL.GL_UNSIGNED_BYTE,data)
    GL.glBindFramebuffer(GL.GL_FRAMEBUFFER,fbo)
    start=time.monotonic();draw(sp,src,verts);times.append(1000*(time.monotonic()-start))
    # read FBO, second pass matches Android UV flip
    GL.glBindFramebuffer(GL.GL_FRAMEBUFFER,0)
    draw(lp,dst,np.array([-1,-1,0,0, 1,-1,1,0, -1,1,0,1, 1,1,1,1],np.float32))
    out=np.frombuffer(GL.glReadPixels(0,0,1920,1080,GL.GL_RGBA,GL.GL_UNSIGNED_BYTE),dtype=np.uint8).reshape(1080,1920,4)[::-1,:,:3]
    # verify orientation and non-empty render; compare color against bilinear resize
    ref=np.array(im.resize((1920,1080),Image.Resampling.BILINEAR))
    mean=float(np.abs(out.astype(np.int16)-ref.astype(np.int16)).mean())
    assert mean<12 and out.std()>1 and GL.glGetError()==0,mean
    contrast.append(mean)
print(f"GLSL: {len(frames)} quadros reais, FBO 1920×1080, dupla passagem e orientação verificada; diferença média para bilinear {np.mean(contrast):.2f}/255.")
print(f"Tempo do shader no Mesa software (não Moto G54): p50 {np.median(times):.1f} ms, p95 {np.percentile(times,95):.1f} ms.")
# Extra settings regression: the same actual Android shader source on Mesa EGL.
def read(w=1920,h=1080):
    return np.frombuffer(GL.glReadPixels(0,0,w,h,GL.GL_RGBA,GL.GL_UNSIGNED_BYTE),dtype=np.uint8).reshape(h,w,4)[::-1,:,:3].copy()
GL.glBindFramebuffer(GL.GL_FRAMEBUFFER,0);GL.glViewport(0,0,1920,1080)
draw(lp,src,verts);original=read()
draw(ap,src,verts);neutral=read()
assert np.abs(original.astype(np.int16)-neutral.astype(np.int16)).mean()<1
draw(ap,src,verts,saturation=0.);gray=read()
assert (gray[:,:,0]==gray[:,:,1]).all() and (gray[:,:,1]==gray[:,:,2]).all()
draw(ap,src,verts,brightness=.20);bright=read()
assert np.abs(bright.astype(np.int16)-np.minimum(original.astype(np.int16)+51,255)).mean()<2
draw(ap,src,verts,contrast=1.3);high=read()
assert np.abs(high.astype(np.int16)-np.clip((original.astype(np.float32)-127.5)*1.3+127.5,0,255)).mean()<2
GL.glBindFramebuffer(GL.GL_FRAMEBUFFER,fbo);draw(sp,src,verts,sharp=0.);GL.glBindFramebuffer(GL.GL_FRAMEBUFFER,0)
flip=np.array([-1,-1,0,0,1,-1,1,0,-1,1,0,1,1,1,1,1],np.float32)
draw(lp,dst,flip);weak=read()
assert np.abs(original.astype(np.int16)-weak.astype(np.int16)).mean()<1
GL.glBindFramebuffer(GL.GL_FRAMEBUFFER,fbo);draw(sp,src,verts,sharp=.70);GL.glBindFramebuffer(GL.GL_FRAMEBUFFER,0)
draw(lp,dst,flip);strong=read()
assert np.abs(strong.astype(np.int16)-weak.astype(np.int16)).mean()>.01
GL.glViewport(0,0,1920,864)
crop=np.array([-1,-1,0,.9,1,-1,1,.9,-1,1,0,.1,1,1,1,.1],np.float32)
draw(lp,src,crop);filled=read(1920,864)
ref=np.array(frames[-1].crop((0,72,1280,648)).resize((1920,864),Image.Resampling.BILINEAR))
assert np.abs(filled.astype(np.int16)-ref.astype(np.int16)).mean()<3
assert GL.glGetError()==0
# Flat low-amplitude pattern: spatial noise slider must reduce variance.
pattern=np.zeros((720,1280,4),np.uint8); pattern[:,:,:3]=np.where((np.indices((720,1280)).sum(axis=0)%2)[...,None]==0,123,133); pattern[:,:,3]=255
GL.glBindTexture(GL.GL_TEXTURE_2D,src);GL.glTexImage2D(GL.GL_TEXTURE_2D,0,GL.GL_RGBA,1280,720,0,GL.GL_RGBA,GL.GL_UNSIGNED_BYTE,pattern)
GL.glViewport(0,0,1920,1080);GL.glBindFramebuffer(GL.GL_FRAMEBUFFER,fbo);draw(sp,src,verts,sharp=0.,noise=0.)
GL.glBindFramebuffer(GL.GL_FRAMEBUFFER,0);draw(lp,dst,flip);noisy=read()
GL.glBindFramebuffer(GL.GL_FRAMEBUFFER,fbo);draw(sp,src,verts,sharp=0.,noise=.5)
GL.glBindFramebuffer(GL.GL_FRAMEBUFFER,0);draw(lp,dst,flip);clean=read()
assert clean.std()<noisy.std() and abs(float(clean.mean())-float(noisy.mean()))<2
print(f"Ruído espacial: desvio padrão {noisy.std():.2f} → {clean.std():.2f}, padrão sintético, não medida da câmera.")
print("Ajustes GLSL: 8 verificações — neutralidade, saturação zero, brilho, contraste, nitidez 0/70%, recorte e estado GL.")
E.eglDestroyContext(d,ctx);E.eglDestroySurface(d,surface);E.eglTerminate(d)
