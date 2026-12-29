package br.jp.rxfpv;
final class PhotoPaletteTest {
    static void check(boolean yes){if(!yes)throw new AssertionError();}
    public static void main(String[] args){
        float[] n=PhotoPalette.matrix(0),w=PhotoPalette.matrix(1),c=PhotoPalette.matrix(2),m=PhotoPalette.matrix(3);
        check(n.length==20&&n[0]==1&&n[6]==1&&n[12]==1&&n[18]==1);
        check(w[0]>w[12]&&c[0]<c[12]);
        for(int i=0;i<5;i++)check(m[i]==m[5+i]&&m[i]==m[10+i]);
        check(PhotoPalette.matrix(999)[0]==1);
        int[] a=PhotoPalette.boundedSize(4000,3000);check(a[0]==1600&&a[1]==1200);
        a=PhotoPalette.boundedSize(3000,4000);check(a[0]==1200&&a[1]==1600);
        a=PhotoPalette.boundedSize(640,480);check(a[0]==640&&a[1]==480);
        try{PhotoPalette.boundedSize(0,100);throw new AssertionError();}catch(IllegalArgumentException expected){}
        System.out.println("PhotoPaletteTest OK");
    }
}
