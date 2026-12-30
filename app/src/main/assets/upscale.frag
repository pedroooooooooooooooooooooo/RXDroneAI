#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D tex;
uniform vec2 pixel;
uniform float sharpness;
uniform float noiseReduction;
varying vec2 uv;
const vec3 LUMA=vec3(.2126,.7152,.0722);
float edgeWeight(vec3 c,vec3 v){
    vec3 d=abs(c-v);
    return 1.-smoothstep(.035,.20,max(d.r,max(d.g,d.b)));
}
void main() {
    vec3 c=texture2D(tex,uv).rgb;
    vec3 n=texture2D(tex,uv-vec2(0.,pixel.y)).rgb;
    vec3 s=texture2D(tex,uv+vec2(0.,pixel.y)).rgb;
    vec3 w=texture2D(tex,uv-vec2(pixel.x,0.)).rgb;
    vec3 e=texture2D(tex,uv+vec2(pixel.x,0.)).rgb;
    vec3 lo=min(c,min(min(n,s),min(w,e)));
    vec3 hi=max(c,max(max(n,s),max(w,e)));
    // Spatial edge-aware denoising. The centre has weight two.
    vec4 weights=vec4(edgeWeight(c,n),edgeWeight(c,s),edgeWeight(c,w),edgeWeight(c,e));
    vec3 avg=(2.*c+weights.x*n+weights.y*s+weights.z*w+weights.w*e)/(2.+dot(weights,vec4(1.)));
    vec3 base=mix(c,avg,noiseReduction);
    // Sharpen luminance, not channels separately, and constrain to the local sample envelope.
    float range=max(hi.r-lo.r,max(hi.g-lo.g,hi.b-lo.b));
    float detail=dot(c-(n+s+w+e)*.25,LUMA);
    // Avoid boosting tiny luminance fluctuations when denoising is requested.
    float detailGate=mix(1.,smoothstep(1./255.,5./255.,abs(detail)),noiseReduction*2.);
    float strength=detailGate*sharpness*(1.-smoothstep(.22,.65,range))*(1.-noiseReduction*.5);
    vec3 result=clamp(base+vec3(strength*detail),lo,hi);
    gl_FragColor=vec4(clamp(result,0.,1.),1.);
}
