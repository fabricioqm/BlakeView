import java.awt.*; import java.awt.geom.*; import java.awt.image.*; import java.io.*; import java.util.stream.*; import javax.imageio.*;
/** Separates the character (and what they hold) from the room: hand-traced outline, refined by colour near its edge. */
public class Matte {
  static int W,H;
  static Path2D poly(double... p){ Path2D q=new Path2D.Double(); q.moveTo(p[0],p[1]); for(int i=2;i<p.length;i+=2) q.lineTo(p[i],p[i+1]); q.closePath(); return q; }
  static float[] fill(Shape... ss){ BufferedImage b=new BufferedImage(W,H,BufferedImage.TYPE_BYTE_GRAY); Graphics2D g=b.createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON); g.setColor(Color.white); for(Shape s:ss) g.fill(s); byte[] d=((DataBufferByte)b.getRaster().getDataBuffer()).getData(); float[] f=new float[W*H]; for(int i=0;i<f.length;i++) f[i]=(d[i]&255)/255f; return f; }
  static Shape circle(double x,double y,double r){ return new Ellipse2D.Double(x-r,y-r,2*r,2*r); }
  static boolean[] grow(boolean[] m,int r){ boolean[] o=new boolean[m.length]; for(int y=0;y<H;y++)for(int x=0;x<W;x++) if(m[y*W+x]) { boolean edge=x==0||y==0||x==W-1||y==H-1||!m[y*W+x-1]||!m[y*W+x+1]||!m[(y-1)*W+x]||!m[(y+1)*W+x]; o[y*W+x]=true; if(edge) for(int j=-r;j<=r;j++)for(int i=-r;i<=r;i++) if(i*i+j*j<=r*r){int a=x+i,b=y+j; if(a>=0&&b>=0&&a<W&&b<H) o[b*W+a]=true;} } return o; }
  static boolean[] not(boolean[] m){ boolean[] o=new boolean[m.length]; for(int i=0;i<m.length;i++) o[i]=!m[i]; return o; }
  static double lin(int c){ double v=c/255.0; return v<=0.04045?v/12.92:Math.pow((v+0.055)/1.055,2.4); }
  static double[] lab(int rgb){ double r=lin(rgb>>16&255),g=lin(rgb>>8&255),b=lin(rgb&255); double l=Math.cbrt(0.4122214708*r+0.5363325363*g+0.0514459929*b),m=Math.cbrt(0.2119034982*r+0.6806995451*g+0.1073969566*b),s=Math.cbrt(0.0883024619*r+0.2817188376*g+0.6299787005*b); return new double[]{0.2104542553*l+0.7936177850*m-0.0040720468*s,1.9779984951*l-2.4285922050*m+0.4505937099*s,0.0259040371*l+0.7827717662*m-0.8086757660*s}; }
  static final Shape HEAD=poly(341,168,362,152,385,143,416,137,445,141,472,144,495,154,515,168,530,181,561,237,572,271,574,310,570,348,561,375,548,395,545,418,540,448,532,457,533,440,528,430,522,448,511,468,491,486,480,500,400,500,389,476,360,455,340,442,331,429,326,410,324,379,310,350,304,333,300,300,300,230);
  static final Shape TAIL_L=poly(293,195,297,168,281.5,152,266,153,249,168,239,183,236,194,243,181,256,172,239,202,231.5,225,224,252,208.5,271.5,193,291,183.5,318,181,341,185,360,195,378,196,392,212,414,221,420,216,433,199,440,212,443,226,440,233.5,447,231.5,458,218,459,231.5,464,233.5,471,217,473.5,233.5,479,251,472,266,452,276,425,281.5,433,279.6,454,289,448.5,295,429,294,414,287,400,301,410,314,407,299,404,287,379,289,356,293,302,320,300,320,200);
  static final Shape TAIL_R=poly(552,190,555,178,570,171,584,175,595,185,600,195,590,187,578,184,591,202,603,221,611,237,616,264,616,280,613,285,633,297,614,317,610,314,615,333,626,349,645,361,626,359,617,356,628,379,629,398,624,421,611,437,595,441,592,437,597,452,611,456,597,456,588,447,586,468,595,483,607,481,595,487,580,481,561,466,549,445,548,433,558,425,560,410,553,390,549,378,561,350,560,237);
  static final Shape LOOP_L=poly(318,181,314,160,303,145,301,131,308.5,125,335,123.5,341,141,339,160,333.5,179);
  static final Shape LOOP_R=poly(526,179,525,164,525,148,534,137,545,141,559,148,558,160,552,182,545,192);
  static final Shape PEN_HAIR=poly(362,259,363,266,293,345,286,345,283,339,350,263);
  static final Shape BODY=poly(330,440,314,453,291,459,270,469,250,490,241.5,513,229,532,218,559,204,590,189,636,184,665,139,698,135,655,120,678,121,701,117,721,120,744,133,765,150,801,178,820,205,821,228,815,253,801,267,773,275,740,283,765,269,812,253,851,253,873,262,1000,261,1029,258,1068,264,1095,289,1109,303,1152,669,1152,622,1026,628,1012,619,990,611,976,628,945,619,907,622,879,611,840,594,801,583,773,600,809,628,818,652,812,672,799,688,774,706,760,713,725,676,690,664,678,640,679,634,669,622,655,595,594,590,584,582,580,576,551,563,525,569,511,549,488,518,465,499,457);
  static final Shape HAND_R=poly(661,701,684,749,699,728,722,703,730,703,745,686,772,667,790,648,795,621,790,594,793,575,784,563,765,560,748,565,749,571,765,575,774,584,772,592,749,601,726,624,711,609,703,625,703,648,691,659,695,671,676,690);
  static final Shape HAND_L=poly(112,482,116,463,125,459,140,465,156,478,158,463,167,461,175,474,182,501,185,515,183,528,182,551,177,574,181,598,179,606,193,659,185,680,139,698,135,655,131,621,123,619,119,596,102,567,89,544,90,523,96,501,110,488);
  static final Shape PEN=poly(90,402,96,396,104,400,150,455,185,505,203,561,196,558,172,532,130,470);
  static final Shape CAMERA=poly(194,870,217,865,242,865,247,879,300,898,353,915,355,951,322,1029,289,1037,172,968,183,923,189,884);
  static final Shape STRAP=poly(222,862,230,840,283,765,287,785,240,845,232,860);
  static final Shape PHOTO=poly(626,497,796,469,756,622,591,657);
  static final Shape[] HAIR={HEAD,TAIL_L,TAIL_R,LOOP_L,LOOP_R,circle(317,200,25.5),circle(555,211,25),PEN_HAIR};
  static final Shape[] REST={BODY,HAND_R,HAND_L,PEN,CAMERA,STRAP,PHOTO};
  // Thin strands: colour alone decides.
  static final Shape[] LOOSE={poly(178,300,235,255,225,290,205,325,200,365,215,400,240,430,236,482,195,482,190,400,176,350),poly(262,415,300,390,320,400,318,414,298,418,296,452,276,460,262,455),poly(540,380,566,380,566,430,560,470,544,440,528,460,526,428),poly(584,430,632,425,618,462,612,490,580,490),poly(604,320,650,350,650,366,612,362),poly(232,150,300,150,296,172,262,172,240,200,232,198),poly(560,166,606,176,606,200,592,200,578,186,558,182),poly(484,455,524,440,526,470,494,492)};
  static float[] matte(BufferedImage im){
    float[] h=fill(HAIR), r=fill(REST); boolean[] all=new boolean[W*H],hair=new boolean[W*H]; for(int i=0;i<all.length;i++){all[i]=h[i]>.5||r[i]>.5;hair[i]=h[i]>.5;}
    boolean[] in7=not(grow(not(all),7)),out7=grow(all,7),in4=not(grow(not(all),4)),out4=grow(all,4),nearHair=grow(hair,8); float[] loose=fill(LOOSE);
    byte[] t=new byte[W*H]; for(int i=0;i<t.length;i++){ boolean n=nearHair[i]; boolean in=n?in7[i]:in4[i], out=n?out7[i]:out4[i]; t[i]=(byte)(in?2:out?1:0); if(loose[i]>.5&&!(r[i]>.5&&in4[i])) t[i]=1; if(i/W>H-6&&t[i]==1) t[i]=(byte)(all[i]?2:0);}
    double[][] L=new double[W*H][]; for(int i=0;i<L.length;i++) L[i]=lab(im.getRGB(i%W,i/W));
    final float[] a0=new float[W*H];
    IntStream.range(0,H).parallel().forEach(y->{ for(int x=0;x<W;x++){ int i=y*W+x; if(t[i]!=1){a0[i]=t[i]/2f;continue;}
      double[] f={9,9,9,9},b={9,9,9,9}; for(int j=-26;j<=26;j+=1)for(int k=-26+((j&1)==0?0:1);k<=26;k+=2){ int X=x+k,Y=y+j; if(X<0||Y<0||X>=W||Y>=H) continue; int q=Y*W+X; if(t[q]==1) continue; double d0=L[i][0]-L[q][0],d1=(L[i][1]-L[q][1])*1.8,d2=(L[i][2]-L[q][2])*1.8; double d=Math.sqrt(d0*d0+d1*d1+d2*d2)+0.0012*Math.sqrt(j*j+k*k); double[] z=t[q]==2?f:b; if(d<z[3]){ z[3]=d; for(int m=3;m>0&&z[m]<z[m-1];m--){double s=z[m];z[m]=z[m-1];z[m-1]=s;} } }
      double df=(f[0]+f[1]+f[2]+f[3])/4,db=(b[0]+b[1]+b[2]+b[3])/4; a0[i]=(float)(db*db/(db*db+df*df+1e-9)); }});
    float[] a=guided(a0,L,3,1e-4); for(int i=0;i<a.length;i++){ if(t[i]!=1) a[i]=t[i]/2f; else { float v=Math.max(0,Math.min(1,(a[i]-.28f)/.44f)); a[i]=v*v*(3-2*v);} }
    return a; }
  static float[] box(float[] s,int r){ float[] o=new float[s.length]; double[] c=new double[(W+1)*(H+1)]; for(int y=0;y<H;y++){double q=0;for(int x=0;x<W;x++){q+=s[y*W+x];c[(y+1)*(W+1)+x+1]=c[y*(W+1)+x+1]+q;}} for(int y=0;y<H;y++)for(int x=0;x<W;x++){int x0=Math.max(0,x-r),x1=Math.min(W,x+r+1),y0=Math.max(0,y-r),y1=Math.min(H,y+r+1); o[y*W+x]=(float)((c[y1*(W+1)+x1]-c[y0*(W+1)+x1]-c[y1*(W+1)+x0]+c[y0*(W+1)+x0])/((x1-x0)*(y1-y0)));} return o; }
  static float[] guided(float[] p,double[][] L,int r,double eps){ int n=p.length; float[] I=new float[n],II=new float[n],Ip=new float[n]; for(int i=0;i<n;i++){I[i]=(float)L[i][0];II[i]=I[i]*I[i];Ip[i]=I[i]*p[i];} float[] mI=box(I,r),mp=box(p,r),mII=box(II,r),mIp=box(Ip,r),a=new float[n],b=new float[n]; for(int i=0;i<n;i++){a[i]=(float)((mIp[i]-mI[i]*mp[i])/(mII[i]-mI[i]*mI[i]+eps));b[i]=mp[i]-a[i]*mI[i];} a=box(a,r);b=box(b,r); float[] o=new float[n]; for(int i=0;i<n;i++)o[i]=a[i]*I[i]+b[i]; return o; }
}
