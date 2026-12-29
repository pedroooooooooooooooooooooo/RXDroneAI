precision mediump float;
uniform sampler2D tex;
uniform float brightness;
uniform float contrast;
uniform float saturation;
varying vec2 uv;
void main() {
    vec3 rgb=texture2D(tex,uv).rgb;
    float luma=dot(rgb,vec3(.2126,.7152,.0722));
    rgb=mix(vec3(luma),rgb,saturation);
    rgb=(rgb-.5)*contrast+.5+brightness;
    gl_FragColor=vec4(clamp(rgb,0.,1.),1.);
}
