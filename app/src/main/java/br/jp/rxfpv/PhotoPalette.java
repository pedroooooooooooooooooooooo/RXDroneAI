package br.jp.rxfpv;

/** Local photo grading presets; no camera or network dependency. */
final class PhotoPalette {
    private PhotoPalette() {}
    static float[] matrix(int profile) {
        switch(profile) {
            case 1: return diagonal(1.06f, 1.0f, .93f);
            case 2: return diagonal(.93f, 1.0f, 1.06f);
            case 3: return new float[]{
                .2126f,.7152f,.0722f,0,0,
                .2126f,.7152f,.0722f,0,0,
                .2126f,.7152f,.0722f,0,0,
                0,0,0,1,0};
            default: return diagonal(1,1,1);
        }
    }
    private static float[] diagonal(float r,float g,float b) {
        return new float[]{r,0,0,0,0, 0,g,0,0,0, 0,0,b,0,0, 0,0,0,1,0};
    }
    static int[] boundedSize(int w,int h) {
        if(w<1||h<1)throw new IllegalArgumentException("Dimensões inválidas");
        double scale=Math.min(1.0,1600.0/Math.max(w,h));
        return new int[]{Math.max(1,(int)Math.round(w*scale)),Math.max(1,(int)Math.round(h*scale))};
    }
}
