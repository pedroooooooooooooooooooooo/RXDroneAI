"""Offscreen GLES2 test of the actual shaders, with synthetic RGB inputs.
Requires EGL/GLESv2 and numpy. No camera/network access.
"""
import ctypes as C
import os
import sys
import time
from pathlib import Path
import numpy as np
os.environ.setdefault("EGL_PLATFORM", "surfaceless")
E=C.CDLL("libEGL.so.1")
try:
    G=C.CDLL("libGLESv2.so.2")
except OSError:
    G=None
    E.eglGetProcAddress.argtypes=[C.c_char_p]
    E.eglGetProcAddress.restype=C.c_void_p
I=C.c_int; U=C.c_uint; F=C.c_float; P=C.c_void_p
def fn(lib,name,restype,*args):
    f=getattr(lib,name);f.restype=restype;f.argtypes=args;return f
def e(name,restype,*args):return fn(E,name,restype,*args)
def g(name,restype,*args):
    if G is not None:return fn(G,name,restype,*args)
    address=E.eglGetProcAddress(name.encode("ascii"))
    if not address:raise RuntimeError("Missing GLES function: "+name)
    return C.CFUNCTYPE(restype,*args)(address)
D=e("eglGetDisplay",P,P)(None)
major=I();minor=I()
assert e("eglInitialize",U,P,C.POINTER(I),C.POINTER(I))(D,C.byref(major),C.byref(minor))
assert e("eglBindAPI",U,U)(0x30A0)
attrs=(I*13)(0x3033,1,0x3040,4,0x3024,8,0x3023,8,0x3022,8,0x3021,8,0x3038)
conf=P();num=I()
assert e("eglChooseConfig",U,P,C.POINTER(I),C.POINTER(P),I,C.POINTER(I))(D,attrs,C.byref(conf),1,C.byref(num)) and num.value
W,H=96,64;OW,OH=192,128
benchmark="--benchmark" in sys.argv
surface_w,surface_h=(1920,1080) if benchmark else (OW,OH)
surface=e("eglCreatePbufferSurface",P,P,P,C.POINTER(I))(D,conf,(I*5)(0x3057,surface_w,0x3056,surface_h,0x3038))
ctx=e("eglCreateContext",P,P,P,P,C.POINTER(I))(D,conf,None,(I*3)(0x3098,2,0x3038))
assert ctx and surface and e("eglMakeCurrent",U,P,P,P,P)(D,surface,surface,ctx)
get_string=g("glGetString",C.c_char_p,U)
print("Renderer:",get_string(0x1F01).decode())
shader_create=g("glCreateShader",U,U)
shader_source=g("glShaderSource",None,U,I,C.POINTER(C.c_char_p),C.POINTER(I))
compile_shader=g("glCompileShader",None,U)
def shader(kind,src):
    s=shader_create(kind);raw=C.c_char_p(src.encode());shader_source(s,1,C.byref(raw),None);compile_shader(s)
    ok=I();g("glGetShaderiv",None,U,U,C.POINTER(I))(s,0x8B81,C.byref(ok))
    if not ok.value:
        log=C.create_string_buffer(4096);g("glGetShaderInfoLog",None,U,I,C.POINTER(I),P)(s,4096,None,log)
        raise RuntimeError(log.value.decode())
    return s
root=Path(__file__).resolve().parents[1]/"app/src/main/assets"
def program(fragment):
    p=g("glCreateProgram",U)()
    for s in [shader(0x8B31,(root/"screen.vert").read_text()),shader(0x8B30,fragment)]:
        g("glAttachShader",None,U,U)(p,s)
    g("glLinkProgram",None,U)(p);ok=I();g("glGetProgramiv",None,U,U,C.POINTER(I))(p,0x8B82,C.byref(ok))
    if not ok.value:
        log=C.create_string_buffer(4096);g("glGetProgramInfoLog",None,U,I,C.POINTER(I),P)(p,4096,None,log)
        raise RuntimeError(log.value.decode())
    return p
p=program((root/"upscale.frag").read_text())
tex=U()
g("glGenTextures",None,I,C.POINTER(U))(1,C.byref(tex));g("glBindTexture",None,U,U)(0x0DE1,tex)
for param,val in [(0x2801,0x2601),(0x2800,0x2601),(0x2802,0x812F),(0x2803,0x812F)]:
    g("glTexParameteri",None,U,U,I)(0x0DE1,param,val)
g("glPixelStorei",None,U,I)(0x0CF5,1);g("glPixelStorei",None,U,I)(0x0D05,1)
verts=(F*16)(-1,-1,0,0,1,-1,1,0,-1,1,0,1,1,1,1,1)
g("glUseProgram",None,U)(p)
get_attrib=g("glGetAttribLocation",I,U,C.c_char_p)
get_uniform=g("glGetUniformLocation",I,U,C.c_char_p)
for name,offset in [(b"position",0),(b"coord",8)]:
    a=get_attrib(p,name);assert a>=0
    g("glVertexAttribPointer",None,U,I,U,U,I,P)(a,2,0x1406,0,16,C.addressof(verts)+offset)
    g("glEnableVertexAttribArray",None,U)(a)
g("glUniform1i",None,I,I)(get_uniform(p,b"tex"),0)
g("glUniform2f",None,I,F,F)(get_uniform(p,b"pixel"),1/W,1/H)
g("glViewport",None,I,I,I,I)(0,0,OW,OH)
def render(image,sharp,noise):
    a=np.ascontiguousarray(image,dtype=np.uint8);assert a.shape==(H,W,3)
    g("glTexImage2D",None,U,I,I,I,I,I,U,U,P)(0x0DE1,0,0x1907,W,H,0,0x1907,0x1401,a.ctypes.data)
    g("glUniform1f",None,I,F)(get_uniform(p,b"sharpness"),sharp)
    g("glUniform1f",None,I,F)(get_uniform(p,b"noiseReduction"),noise)
    g("glDrawArrays",None,U,I,I)(5,0,4)
    out=np.empty((OH,OW,4),dtype=np.uint8)
    g("glReadPixels",None,I,I,I,I,U,U,P)(0,0,OW,OH,0x1908,0x1401,out.ctypes.data)
    assert g("glGetError",U)()==0
    return out[:,:,:3].copy()
flat=np.full((H,W,3),[42,132,219],dtype=np.uint8)
assert np.max(np.abs(render(flat,.7,.5).astype(int)-np.array([42,132,219])))<=1
rng=np.random.default_rng(2026)
noisy=np.clip(128+rng.integers(-8,9,size=(H,W,1)),0,255).repeat(3,axis=2)
raw=render(noisy,0,0);filtered=render(noisy,0,.5)
assert filtered.std()<raw.std()
assert render(noisy,.7,.5).std()<render(noisy,.7,0).std()
edge=np.zeros((H,W,3),dtype=np.uint8);edge[:,:W//2]=[20,45,90];edge[:,W//2:]=[220,180,110]
result=render(edge,.7,.5)
assert np.max(np.abs(result[:,4:OW//2-4].astype(int)-[20,45,90]))<=1
assert np.max(np.abs(result[:,OW//2+4:-4].astype(int)-[220,180,110]))<=1
for channel in range(3):
    assert result[:,:,channel].min()>=edge[:,:,channel].min()-1
    assert result[:,:,channel].max()<=edge[:,:,channel].max()+1
print(f"Noise standard deviation: {raw.std():.3f} → {filtered.std():.3f}")
print("GLES2: shader linked, constant-color, noise, edge preservation, and local-range checks passed.")
if benchmark:
    # Time only the adaptive pass, waiting for completion each time.
    src=rng.integers(0,256,size=(720,1280,3),dtype=np.uint8)
    g("glTexImage2D",None,U,I,I,I,I,I,U,U,P)(0x0DE1,0,0x1907,1280,720,0,0x1907,0x1401,src.ctypes.data)
    g("glUniform2f",None,I,F,F)(get_uniform(p,b"pixel"),1/1280,1/720)
    for name,value in [(b"sharpness",.34),(b"noiseReduction",.12)]:
        g("glUniform1f",None,I,F)(get_uniform(p,name),value)
    g("glViewport",None,I,I,I,I)(0,0,surface_w,surface_h)
    draw=g("glDrawArrays",None,U,I,I)
    finish=g("glFinish",None)
    samples=[]
    for i in range(35):
        start=time.perf_counter()
        draw(5,0,4)
        finish()
        if i>=5:samples.append((time.perf_counter()-start)*1000)
    assert g("glGetError",U)()==0
    print(f"1280x720 -> 1920x1080, 30 draws, p50 {np.median(samples):.2f} ms, p95 {np.percentile(samples,95):.2f} ms")
e("eglMakeCurrent",U,P,P,P,P)(D,None,None,None)
e("eglDestroySurface",U,P,P)(D,surface);e("eglDestroyContext",U,P,P)(D,ctx);e("eglTerminate",U,P)(D)
