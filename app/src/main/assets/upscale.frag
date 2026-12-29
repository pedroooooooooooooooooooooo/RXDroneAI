precision highp float;
uniform sampler2D tex;
uniform vec2 pixel;
uniform float sharpness;
uniform float noiseReduction;
varying vec2 uv;
void main() {
    vec3 c=texture2D(tex,uv).rgb;
    vec3 n=texture2D(tex,uv-vec2(0.,pixel.y)).rgb;
    vec3 s=texture2D(tex,uv+vec2(0.,pixel.y)).rgb;
    vec3 w=texture2D(tex,uv-vec2(pixel.x,0.)).rgb;
    vec3 e=texture2D(tex,uv+vec2(pixel.x,0.)).rgb;
    vec3 lo=min(c,min(min(n,s),min(w,e)));
    vec3 hi=max(c,max(max(n,s),max(w,e)));
    vec3 detail=c-(n+s+w+e)*.25;
    float range=max(hi.r-lo.r,max(hi.g-lo.g,hi.b-lo.b));
    float strength=sharpness*(1.-smoothstep(.22,.65,range));
    // Mild spatial smoothing in flat regions only; no temporal blending or synthetic frames.
    float flatness=1.-smoothstep(.045,.20,range);
    vec3 base=mix(c,(n+s+w+e)*.25,noiseReduction*flatness);
    gl_FragColor=vec4(clamp(base+strength*detail*(1.-noiseReduction*flatness),lo,hi),1.);
}
