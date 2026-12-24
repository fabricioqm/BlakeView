import java.awt.*; import java.awt.geom.*; import java.awt.image.*; import java.io.*; import java.util.*; import javax.imageio.*;
/**
 * First step for every illustration: takes out whatever looks like somebody else's brand, app icon, emblem,
 * emoji, person or text, and fills the place with what is around it. The characters are not redrawn. The
 * pictures as they were generated are not part of the repository; they are kept apart. From the project folder:
 *   java art/Clean.java <folder with the generated pictures> <folder>
 * writes one PNG per picture there, which is what Cutout.java and GalleryArt.java start from.
 */
public class Clean {
  static BufferedImage im; static int W,H;
  static final String GEMINI="Gemini_Generated_Image_86a3fba8cfd89132";
  static final String[][] FILES={{"photographer","gallery_background_original.png"},{"editor",GEMINI+".jpeg"},{"fire",GEMINI+"(1).jpeg"},{"cyber",GEMINI+"(2).jpeg"},{"pastel",GEMINI+"(3).jpeg"},{"explorer",GEMINI+"(4).jpeg"}};
  static Shape poly(double... p){ Path2D s=new Path2D.Double(); s.moveTo(p[0],p[1]); for(int i=2;i<p.length;i+=2) s.lineTo(p[i],p[i+1]); s.closePath(); return s; }
  static Shape oval(double x,double y,double rx,double ry){ return new Ellipse2D.Double(x-rx,y-ry,2*rx,2*ry); }
  static final double[][] SMOOTH=null;
  /**
   * Smooth surface through the edge of the shape, with a little of the picture's own grain or that of [cloth].
   * What differs from the rest of the edge (an outline, a strap) is left out of it. [grow]: how many pixels
   * the shape may spread over what is left of a bright drawing, up to the dark outline around it.
   */
  static void fill(Shape s,double[][] cloth,int grow,boolean shirt){ Rectangle r=s.getBounds(); r.grow(grow+2,grow+2); r=r.intersection(new Rectangle(0,0,W,H)); int w=r.width,h=r.height; boolean[] in=new boolean[w*h]; double[][] v=new double[3][w*h];
    for(int i=0;i<w*h;i++){ int x=i%w,y=i/w,c=im.getRGB(r.x+x,r.y+y); in[i]=x>0&&y>0&&x<w-1&&y<h-1&&s.contains(r.x+x+.5,r.y+y+.5); for(int k=0;k<3;k++) v[k][i]=c>>(16-8*k)&255; }
    double[] mid=middle(v,edge(in,w,h)); for(int n=0;n<grow;n++) for(int i:edge(in,w,h)){ int x=i%w,y=i/w; double light=0; for(int k=0;k<3;k++) light+=v[k][i]-mid[k]; if((shirt?!shirt(v,i)&&Math.max(v[0][i],v[2][i])>58:light>36)&&x>0&&y>0&&x<w-1&&y<h-1) in[i]=true; }
    java.util.List<Integer> rim=edge(in,w,h); mid=middle(v,rim); boolean[] ok=in.clone(); for(int i:rim){ double d=0; for(int k=0;k<3;k++) d+=Math.pow(v[k][i]-mid[k],2); if(shirt?shirt(v,i):d<48*48) ok[i]=true; }
    for(int k=0;k<3;k++){ double[] a=v[k]; for(int i=0;i<w*h;i++) if(in[i]) a[i]=mid[k]; for(int n=0;n<1500;n++) for(int i=0;i<w*h;i++) if(in[i]){ double sum=0; int c=0; for(int d:new int[]{-1,1,-w,w}) if(ok[i+d]){ sum+=a[i+d]; c++; } if(c>0) a[i]+=(c==4?1.9:1)*(sum/c-a[i]); } }
    Random rnd=new Random(7); for(int i=0;i<w*h;i++) if(in[i]){ int x=r.x+i%w,y=r.y+i/w; double g=cloth==null?rnd.nextGaussian()*1.1:0; int c=0; for(int k=0;k<3;k++) c=c<<8|(int)Math.max(0,Math.min(255,Math.round(v[k][i]+g+(cloth==null?0:cloth[tile(y,24)*24+tile(x,24)][k])))); im.setRGB(x,y,0xff000000|c); } }
  /** Dark greyish cloth, neither the drawing on it nor an outline. */
  static boolean shirt(double[][] v,int i){ double d=v[0][i]-v[1][i],m=Math.max(v[0][i],v[2][i]); return d<18&&d>-8&&m>40&&m<130; }
  /** Pixels around the shape. */
  static java.util.List<Integer> edge(boolean[] in,int w,int h){ java.util.List<Integer> o=new ArrayList<>(); for(int i=0;i<w*h;i++) if(!in[i]&&((i%w>0&&in[i-1])||(i%w<w-1&&in[i+1])||(i>=w&&in[i-w])||(i<w*h-w&&in[i+w]))) o.add(i); return o; }
  static double[] middle(double[][] v,java.util.List<Integer> at){ double[] o=new double[3]; for(int k=0;k<3;k++){ double[] a=v[k]; o[k]=at.stream().mapToDouble(i->a[i]).sorted().toArray()[at.size()/2]; } return o; }
  static int tile(int v,int n){ int m=v%(2*n); return m<n?m:2*n-1-m; }
  static void fill(Shape... all){ for(Shape s:all) fill(s,SMOOTH,0,false); }
  static void patch(Shape... all){ for(Shape s:all) fill(s,SMOOTH,1,false); }
  static void shirt(int grow,Shape... all){ for(Shape s:all) fill(s,SMOOTH,grow,true); }
  /** Weave of a 24×24 piece of cloth: the picture less its own soft version. */
  static double[][] weave(int x0,int y0){ double[][] o=new double[576][3]; for(int y=0;y<24;y++) for(int x=0;x<24;x++) for(int k=0;k<3;k++){ double sum=0; int n=0; for(int b=-3;b<=3;b++) for(int a=-3;a<=3;a++){ sum+=im.getRGB(x0+x+a,y0+y+b)>>(16-8*k)&255; n++; } o[y*24+x][k]=(im.getRGB(x0+x,y0+y)>>(16-8*k)&255)-sum/n; } return o; }
  /** Puts the four-cornered piece [a] in the place of [b], mirrored, optionally only inside [only]. Corners clockwise from the top left. */
  static void swap(double[] a,double[] b,Shape only){ BufferedImage src=copy(im); Shape q=poly(b); Rectangle r=q.getBounds(); for(int y=r.y;y<=r.y+r.height;y++) for(int x=r.x;x<=r.x+r.width;x++){ int in=0; for(int n=0;n<16;n++){ double px=x+(n%4+.5)/4,py=y+(n/4+.5)/4; if(q.contains(px,py)&&(only==null||only.contains(px,py))) in++; } if(in==0) continue;
      double u=(x+.5-b[0])/(b[2]-b[0]),t=0; for(int n=0;n<6;n++){ double top=b[1]+(b[3]-b[1])*u,bot=b[7]+(b[5]-b[7])*u; t=(y+.5-top)/(bot-top); double l=b[0]+(b[6]-b[0])*t,e=b[2]+(b[4]-b[2])*t; u=(x+.5-l)/(e-l); }
      double m=1-Math.max(0,Math.min(1,u)); t=Math.max(0,Math.min(1,t)); double sx=(a[0]+(a[2]-a[0])*m)*(1-t)+(a[6]+(a[4]-a[6])*m)*t-.5, sy=(a[1]+(a[3]-a[1])*m)*(1-t)+(a[7]+(a[5]-a[7])*m)*t-.5; int c=sample(src,sx,sy),b0=im.getRGB(x,y),o=0; for(int k=16;k>=0;k-=8) o=o<<8|((c>>k&255)*in+(b0>>k&255)*(16-in))/16; im.setRGB(x,y,0xff000000|o); } }
  static int sample(BufferedImage s,double x,double y){ int x0=(int)Math.floor(x),y0=(int)Math.floor(y); double fx=x-x0,fy=y-y0; int c=0; for(int k=16;k>=0;k-=8){ double v=(s.getRGB(x0,y0)>>k&255)*(1-fx)*(1-fy)+(s.getRGB(x0+1,y0)>>k&255)*fx*(1-fy)+(s.getRGB(x0,y0+1)>>k&255)*(1-fx)*fy+(s.getRGB(x0+1,y0+1)>>k&255)*fx*fy; c=c<<8|(int)Math.round(v); } return 0xff000000|c; }
  static BufferedImage copy(BufferedImage i){ BufferedImage o=new BufferedImage(i.getWidth(),i.getHeight(),1); o.createGraphics().drawImage(i,0,0,null); return o; }
  static Graphics2D pen(){ Graphics2D g=im.createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_PURE); return g; }
  /** Speech bubble with three dots instead of what it said. */
  static void dots(Shape old,double x,double y,int rgb){ fill(old); Graphics2D g=pen(); g.setColor(new Color(rgb)); for(int i=-1;i<=1;i++) g.fill(oval(x+i*11,y+i*1.4,3.6,3.6)); }
  static final double[] SUNSET={82.4,148,120.6,145,121,190,83,194}, TREE={131,143,166,140,166.4,185.4,131.6,189.4}, CITY={176.8,139.4,209.4,135.8,209.8,179.8,177.4,183.8};
  /** People in the row of thumbnails: landscapes instead. */
  static void people(Shape hair){ swap(CITY,new double[]{130.6,209.6,168.2,205.4,168.6,253.2,131.2,258.4},null); swap(TREE,new double[]{176.6,204.2,210.8,199.4,211.4,245.4,177.4,251},null); swap(SUNSET,new double[]{218.6,198.4,252.8,193.6,253.2,238.4,219.2,243.8},hair); }
  static void histogram(){ fill(poly(722,247,749,249,776,253,776,262,751,260.8,749,258,722,256.4)); }
  static void windowDots(double... p){ for(int i=0;i<p.length;i+=2) fill(oval(p[i],p[i+1],5.2,5.2)); }
  /** Badges of the two jackets: stacked sheets and made-up lettering. */
  static void badges(){ patch(oval(549.6,605.5,14,14.6),poly(556,657,577,652,578.4,658.4,558.4,665),poly(552,640.6,556.6,639.6,560.6,654.6,556.2,655.6)); }
  static void photographer(){ people(poly(219,198,247,194,240,206,231,222,226,236,223,244,219,244)); histogram(); badges(); windowDots(77.8,123.6,87.4,122.8,97.2,122.4,57.9,688,63.7,690.7,70,693.4);
    Function px=p->{ double[] o=new double[p.length]; for(int i=0;i<p.length;i+=2){o[i]=414+p[i]/10;o[i+1]=622+p[i+1]/10;} return poly(o); };
    shirt(1,px.at(5,68,112,60,178,163,240,296,358,482,440,628,504,764,492,840,440,930,392,1000,100,1022,78,750,72,420,46,410,20,200,20,150),px.at(242,40,358,40,382,120,600,95,735,112,732,335,722,350,668,478,592,650,562,610,512,490,448,370,380,245,310,125,270,75),px.at(690,-50,740,-50,740,30,690,30),px.at(1008,24,1030,24,1100,240,1152,590,1156,790,1130,842,905,892,778,850,790,770,810,640,828,580,864,445,912,320,968,155));
    fill(poly(468,836,516,830.6,517.4,846,508,853.4,476,857.6,470,851)); }
  static void editor(){ people(null); histogram(); windowDots(77.8,123.6,87.4,122.8,97.2,122.4,121,497,130.5,494.7,139,493,57.9,688,63.7,690.7,70,693.4); patch(oval(525.5,569,12.6,11.6)); fill(poly(470,890,517.6,883.6,518.6,898,512,903.4,478,907.6,471.4,902)); }
  static void fire(){ histogram(); badges(); windowDots(57.9,688,63.7,690.7,70,693.4); fill(oval(373,529,10,12.4));
    patch(poly(444.8,229,452,227.6,462,228.4,474,236,473,244,465,254,455,254,442,250.6,443,240),poly(439,262,443,253.6,451,257,461.6,271,461.6,276.4,438.4,275.4),poly(476,271,487,262,502,257,508.6,257,515,268,515,287.4,500,285,488,281,476,278),poly(486,243.4,500,235.6,503,240,492,249.6,486,249.6));
    Function px=p->{ double[] o=new double[p.length]; for(int i=0;i<p.length;i+=2){o[i]=405+(p[i]-658)/5;o[i+1]=580+p[i+1]/5;} return poly(o); };
    shirt(4,px.at(710,243,850,226,900,224,1040,214,1040,188,1086,188,1058,318,1024,438,978,580,916,722,864,840,768,866,768,740,742,730,738,590,736,416,726,390,712,300),px.at(1192,210,1212,212,1256,335,1290,495,1290,630,1246,755,1120,852,1005,868,986,850,1070,690,1132,510,1178,320)); }
  static void cyber(){ windowDots(619,245.3,628.4,245.3,637.4,245.3,88.4,461.6,98,460,107.4,459,94.7,816,103.7,818.6,112,820); }
  static void pastel(){ double[][] denim=weave(483,747); Area both=new Area(poly(406,702,410,696.4,435,691.6,440.6,694.6,448.4,723,445.6,730.6,420,735.6,412.6,732)); both.add(new Area(poly(424,749,428.6,743.6,452,736.6,459,739.6,466.4,766,463,773.4,437,780.6,430.4,778))); both.add(new Area(poly(438,726,452,726,454,744,439,744)));
    fill(both,denim,0,false); Graphics2D g=pen(); g.setClip(both); g.setStroke(new BasicStroke(1.3f)); g.setColor(new Color(0x2E,0x46,0x6C,150)); g.draw(new Line2D.Double(440.6,682,445,786)); g.draw(new Line2D.Double(446.6,682,450.4,786));
    fill(oval(524.4,692.4,16,15.6)); windowDots(630.4,762,640.8,764.4,651.4,766.4);
    fill(oval(641.7,800.6,13,13),oval(683.4,810,13,13),oval(724,819.4,12.8,11.6),oval(634.6,842,12.6,11.6),oval(675.8,851,13.6,12.6),oval(717.8,860,13.4,13.4));
    dots(oval(780,268,22,22),780,268,0xFFFFFF); dots(oval(96.6,805,20,20),96.6,805,0xB06AC8); dots(oval(86,597.4,23,21),86,598,0x8A63C8); }
  static void explorer(){ fill(poly(73.6,419,104,414.6,105.4,424,77,430)); Graphics2D g=pen(); g.setStroke(new BasicStroke(1.2f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND)); g.setColor(new Color(0x5A4E48)); g.draw(new Line2D.Double(79,424.6,101,421)); fill(oval(330,611.6,15.4,15.2),oval(365.8,635,11.4,11.4),oval(323.6,672.6,8,7),poly(516,612,552,602.6,557.4,605,557.4,618,524,636,517,634,514.6,618)); }
  interface Function { default Shape at(double... p){ return of(p); } Shape of(double[] p); }
  public static void main(String[] z) throws Exception { new File(z[1]).mkdirs(); for(String[] f:FILES){ File in=new File(z[0],f[1]); im=copy(ImageIO.read(in)); W=im.getWidth(); H=im.getHeight();
      switch(f[0]){ case "photographer"->photographer(); case "editor"->editor(); case "fire"->fire(); case "cyber"->cyber(); case "pastel"->pastel(); default->explorer(); } ImageIO.write(im,"png",new File(z[1],f[0]+".png")); } }
}
