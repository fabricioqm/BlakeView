import java.awt.*; import java.awt.geom.*; import java.awt.image.*; import java.io.*; import javax.imageio.*;
/**
 * Adapts the photographer that Clean.java wrote to the gallery: the app's violets instead of teal, a calm room, the
 * character between the title, the buttons and the filters, and edges that fade out. From the project folder:
 *   java art/GalleryArt.java <folder of Clean>/photographer.png <folder>
 * writes dark.png and light.png there; saved as WebP (quality 90) they are the two pictures in
 * core/ui/src/main/res/drawable-nodpi (gallery_photographer_*.webp). The other characters come from Cutout.java.
 */
public class GalleryArt extends Matte {
  static double ss(double a,double b,double x){ double t=Math.max(0,Math.min(1,(x-a)/(b-a))); return t*t*(3-2*t); }
  static double mix(double a,double b,double t){ return a+(b-a)*t; }
  static double curve(double x,double... p){ if(x<=p[0]) return p[1]; for(int i=2;i<p.length;i+=2) if(x<=p[i]) return mix(p[i-1],p[i+1],(x-p[i-2])/(p[i]-p[i-2])); return p[p.length-1]; }
  static double gam(double v){ v=Math.max(0,Math.min(1,v)); return v<=0.0031308?12.92*v:1.055*Math.pow(v,1/2.4)-0.055; }
  static double[] rgb(double[] c){ double l=c[0]+0.3963377774*c[1]+0.2158037573*c[2],m=c[0]-0.1055613458*c[1]-0.0638541728*c[2],s=c[0]-0.0894841775*c[1]-1.2914855480*c[2]; l=l*l*l;m=m*m*m;s=s*s*s; return new double[]{4.0767416621*l-3.3077115913*m+0.2309699292*s,-1.2684380046*l+2.6097574011*m-0.3413193965*s,-0.0041960863*l-0.7034186147*m+1.7076147010*s}; }
  /** To 0..255 sRGB; colours outside the screen's range lose chroma instead of shifting hue. */
  static int[] out(double[] c){ double k=1; double[] r=rgb(c); for(int n=0;n<14&&(Math.min(r[0],Math.min(r[1],r[2]))<-0.0005||Math.max(r[0],Math.max(r[1],r[2]))>1.0005);n++){ k*=0.92; r=rgb(new double[]{c[0],c[1]*k,c[2]*k}); } return new int[]{(int)Math.round(gam(r[0])*255),(int)Math.round(gam(r[1])*255),(int)Math.round(gam(r[2])*255)}; }
  static double[] lch(double L,double C,double h){ return new double[]{L,C*Math.cos(Math.toRadians(h)),C*Math.sin(Math.toRadians(h))}; }
  /** Teal, cyan and navy become the app's violets; warm colours (skin, sunset, leather) stay. */
  static double[] violet(double[] c,double sat){ double C=Math.hypot(c[1],c[2]),h=(Math.toDegrees(Math.atan2(c[2],c[1]))+360)%360;
    double w=ss(128,165,h)*(1-ss(318,345,h)); if(w<=0) return c;
    double nh=curve(h,128,312,160,308,195,295,235,285,272,284,292,310,345,342), L=c[0]-0.075*w*ss(.03,.09,C)*ss(.25,.55,c[0])*(1-ss(.8,.97,c[0]));
    double[] v=lch(L,C*mix(1,sat,w)+0.006*w,nh); return new double[]{v[0],mix(c[1],v[1],w),mix(c[2],v[2],w)}; }
  static float[] blur(float[] m,int r){ return box(box(m,r),r); }
  static final Shape EYES[]={circle(396,337,24),circle(494,346,22)};
  static final Shape PANEL_L=poly(67,117,270,92,262,257,80,302), PANEL_R=poly(718,227,827,238,826,356,718,342), SLIDERS=poly(50,679,225,739,228,861,55,806);
  static final Shape[] PROPS={PANEL_R,SLIDERS,poly(64,870,118,850,152,940,95,964),poly(714,856,777,872,741,969,679,942),poly(45,890,60,885,85,965,200,1002,198,1076,100,1040,48,970),poly(766,738,800,752,814,800,800,870,772,888,776,830,784,800)};
  static File OUT;
  static final int PANEL_DX=-22, PANEL_DY=146;
  public static void main(String[] z) throws Exception { OUT=new File(z[1]); BufferedImage im=ImageIO.read(new File(z[0])); W=im.getWidth();H=im.getHeight(); float[] a=matte(im); int n=W*H;
    double[][] L=new double[n][]; for(int i=0;i<n;i++) L[i]=lab(im.getRGB(i%W,i/W));
    float[] loose=fill(LOOSE); for(int i=0;i<n;i++) if(loose[i]>.3&&L[i][1]>0.002&&L[i][2]>0.022&&L[i][0]>.45) a[i]*=(float)(1-ss(.02,.035,L[i][2]));
    // Room seen between the strands: beige next to the tails, screens beside the cheek.
    float[] tails=fill(TAIL_L,TAIL_R,poly(178,290,300,290,300,482,195,482,176,350),poly(590,195,626,220,626,290,600,290),poly(585,320,652,350,632,445,580,492)), ribbons=fill(RIBBONS), holes=fill(HOLES);
    for(int i=0;i<n;i++){ double C=Math.hypot(L[i][1],L[i][2]),h=(Math.toDegrees(Math.atan2(L[i][2],L[i][1]))+360)%360;
      if(tails[i]>.3&&ribbons[i]<.3) a[i]*=(float)(1-ss(15,35,h)*(1-ss(92,102,h))*ss(.018,.03,C)*ss(.42,.52,L[i][0]));
      if(holes[i]>.3){ double keep=Math.max(ss(97,108,h)*(1-ss(330,345,h))*ss(.022,.036,C),1-ss(.28,.37,L[i][0])); a[i]*=(float)keep; } }
    float[] hair=blur(fill(HEAD,TAIL_L,TAIL_R),2), noHair=blur(fill(poly(560,232,572,232,636,297,612,322,556,262),poly(290,220,322,230,280,314,248,300),EYES[0],EYES[1]),1); for(int i=0;i<n;i++) hair[i]*=1-noHair[i];
    float[] eyes=blur(fill(EYES),2), props=blur(fill(PROPS),1);
    AffineTransform mv=AffineTransform.getTranslateInstance(PANEL_DX,PANEL_DY); float[] panel=blur(fill(mv.createTransformedShape(PANEL_L)),1);
    grade(im,L,a,hair,eyes,props,panel,true,"dark"); grade(im,L,a,hair,eyes,props,panel,false,"light"); }
  static final Shape[] RIBBONS={poly(560,232,572,232,636,297,612,322,556,262),poly(290,220,322,230,280,314,248,300),LOOP_L,LOOP_R};
  static final Shape[] HOLES={poly(474,444,484,437,503,420,509,409,514,395,545,394,551,386,557,398,561,412,556,426,551,434,552,445,563,468,556,474,530,460,512,452,494,449),
    poly(611,378,622,385,622,406,614,424,602,433,598,430,606,418,611,402),poly(592,441,601,440,606,452,594,456),poly(596,430,612,427,621,420,622,432,612,441,596,440),poly(566,440,584,441,582,456,572,466,562,455),poly(609,405,621,404,622,428,612,431),poly(574,431,598,430,598,456,576,458),
    poly(515,391,508,406,492,428,472,442,486,446,504,432,516,412,520,396),poly(478,443,494,440,516,448,520,462,506,460,494,452),poly(312,384,324,384,327,412,334,432,342,444,326,448,312,420),poly(606,258,616,258,617,281,612,281,605,275),poly(267,773,281,775,268,812,252,850,250,872,240,868,226,850,228,816,253,801)};
  /** The picture's own axes to the canvas: the character sits right of the screen title. */
  static final int DX=52, DY=16, OUT_H=1060;
  static void grade(BufferedImage im,double[][] L,float[] a,float[] hair,float[] eyes,float[] props,float[] panel,boolean dark,String name) throws Exception {
    BufferedImage o=new BufferedImage(W,OUT_H,BufferedImage.TYPE_INT_ARGB);
    for(int Y=DY;Y<OUT_H;Y++)for(int X=DX;X<W;X++){ int x=X-DX,y=Y-DY,i=y*W+x; double[] c=L[i];
      // Character
      double[] f=violet(c,1.75); if(hair[i]>0){ double C=Math.hypot(c[1],c[2]),h=(Math.toDegrees(Math.atan2(c[2],c[1]))+360)%360,w=hair[i]*ss(80,98,h)*(1-ss(165,195,h)); double[] e=lch(c[0]-.02,C*.95,304); f=new double[]{mix(f[0],e[0],w),mix(f[1],e[1],w),mix(f[2],e[2],w)}; } if(eyes[i]>0){ double C=Math.hypot(c[1],c[2]),h=(Math.toDegrees(Math.atan2(c[2],c[1]))+360)%360; double w=eyes[i]*ss(78,95,h)*(1-ss(190,215,h))*ss(.02,.05,C); double[] e=lch(c[0],C*1.15,curve(h,78,68,110,74,190,60)); f=new double[]{mix(f[0],e[0],w),mix(f[1],e[1],w),mix(f[2],e[2],w)}; }
      // Room
      double[] r=room(c,dark); double p=props[i]; if(p>0){ double[] q=prop(c,dark); r=new double[]{mix(r[0],q[0],p),mix(r[1],q[1],p),mix(r[2],q[2],p)}; }
      double edge=ss(0,100,x)*ss(0,70,W-1-X), ra=edge*ss(0,90,y)*(1-ss(640,930,y));
      // Calm behind the title (left) and the buttons (right).
      double title=(1-ss(230,400,X))*(1-ss(225,300,Y)), buttons=ss(560,690,X)*(1-ss(200,270,Y)); ra*=1-0.85*title; ra*=1-0.92*buttons;
      if(p>0) ra=Math.max(ra,p*(1-ss(820,1010,y))*(dark?.95:.9));
      if(panel[i]>0){ int sx=x-PANEL_DX,sy=y-PANEL_DY; double[] q=prop(L[sy*W+sx],dark); double w=panel[i]*0.94; r=new double[]{mix(r[0],q[0],w),mix(r[1],q[1],w),mix(r[2],q[2],w)}; ra=Math.max(ra,w); }
      double fa=a[i]*(1-ss(800,1030,y)); double A=fa+ra*(1-fa); if(A<=0){ continue; }
      int[] F=out(f),R=out(r); int al=(int)Math.round(A*255), v=al<<24; if(al==0) continue; for(int k=0;k<3;k++) v|=Math.max(0,Math.min(255,(int)Math.round((F[k]*fa+R[k]*ra*(1-fa))/A)))<<(16-8*k); o.setRGB(X,Y,v); }
    ImageIO.write(o,"png",new File(OUT,name+".png")); }
  static double[] room(double[] c,boolean dark){ double[] v=violet(c,1.3); double lamp=ss(.88,.97,c[0])*ss(.02,.05,c[2]); double k=.38;
    double[] t=dark?lch(.17+.27*Math.pow(c[0],1.5),.075,287):lch(.84+.13*c[0],.036,293);
    double[] r={t[0],t[1]+v[1]*(dark?k:.22),t[2]+v[2]*(dark?k:.22)}; double[] am=dark?lch(.86,.11,80):lch(.88,.10,82); return new double[]{mix(r[0],am[0],lamp),mix(r[1],am[1],lamp),mix(r[2],am[2],lamp)}; }
  static double[] prop(double[] c,boolean dark){ double[] v=violet(c,1.6); return dark?new double[]{.10+.72*v[0],v[1]+.006,v[2]-.022}:new double[]{.40+.58*v[0],v[1]*.9+.004,v[2]*.9-.016}; }
}
