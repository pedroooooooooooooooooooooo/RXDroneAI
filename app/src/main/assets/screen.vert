attribute vec2 position;
attribute vec2 coord;
varying vec2 uv;
void main(){gl_Position=vec4(position,0.,1.);uv=coord;}
