import java.awt.*; import java.awt.geom.*; import java.awt.image.*; import java.io.*; import java.util.*; import javax.imageio.*;
/**
 * Cuts the characters out of their violet backdrop and frames them for the gallery: soft edges, the glows
 * kept, and whatever would fall behind the title or the header buttons erased or moved. The colours are left
 * as they are, except in the cyber one, whose violets become blues. It starts from what Clean.java wrote.
 * From the project folder:
 *   java art/Cutout.java <folder of Clean> <folder> [name]
 * writes one PNG with transparency per picture; saved as WebP (quality 88) they are the gallery_*.webp of
 * core/ui/src/main/res/drawable-nodpi (the photographer comes from GalleryArt.java).
 */
public class Cutout extends GalleryArt {
  /** One picture: where it goes on the canvas, what is taken away and what is moved elsewhere. */
  static class Plan { double dx,dy; boolean dark,blue; Shape[] erase={}; Object[][] move={}; Plan(double dx,double dy){this.dx=dx;this.dy=dy;} /** Clothes or hair close to the backdrop's own violet: only clear holes count. */ Plan dark(){dark=true;return this;} /** Violets and magentas become blues. */ Plan blue(){blue=true;return this;} Plan erase(Shape... s){erase=s;return this;} Plan move(Object[]... m){move=m;return this;} }
  static Shape box(double x0,double y0,double x1,double y1){ return new Rectangle2D.Double(x0,y0,x1-x0,y1-y0); }
  static final Shape WHEEL=poly(610,88,832,88,832,236,717,226,716,250,610,250);
  static final Map<String,Plan> PLANS=new LinkedHashMap<>();
  static {
    PLANS.put("editor",new Plan(52,18).dark().erase(WHEEL,box(40,330,172,458),box(40,458,108,486)).move(new Object[]{poly(58,88,276,88,276,268,240,305,58,305),.84,2.0,196.0}));
    PLANS.put("fire",new Plan(52,18).erase(WHEEL,poly(50,80,282,80,276,122,264,165,262,172,252,179,239,193,229,208,224,227,227,245,234,258,225,268,210,274,197,272,189,264,187,254,185.5,254,188,272,195,281,190,290,100,308,50,308),poly(250,197,241,207,234,220,232,235,236,248,241,239,246,221,251,200)));
    PLANS.put("cyber",new Plan(34,42).dark().blue());
    PLANS.put("pastel",new Plan(44,4).erase(box(166,150,210,190),box(205,204,224,232),box(632,126,744,272)));
    PLANS.put("explorer",new Plan(26,-14).erase(box(612,112,800,276)).move(new Object[]{poly(80,115,284,115,284,262,262,285,246,300,236,325,80,325),.74,-14.0,150.0}));
  }
  public static void main(String[] z) throws Exception { new File(z[1]).mkdirs(); for(String name:PLANS.keySet()) if(z.length<3||z[2].equals(name)) one(z[0],z[1],name); }
  static double[][] model(double[][] L){ // smooth backdrop: a + b·x + c·y + d·x² + e·y² + f·xy per channel, fitted to what looks like it
    int n=W*H; double[] mean={0,0,0}; int k=0; for(int x=0;x<W;x+=3) for(int y=0;y<40;y+=3){ for(int c=0;c<3;c++) mean[c]+=L[y*W+x][c]; k++; } for(int c=0;c<3;c++) mean[c]/=k;
    double[][] B=new double[n][]; for(int i=0;i<n;i++) B[i]=mean; double[] tol={.075,.045,.03,.02};
    for(double t:tol){ double[][] A=new double[6][9]; for(int y=0;y<H;y+=3)for(int x=0;x<W;x+=3){ int i=y*W+x; if(dist(L[i],B[i])>t) continue; double[] f=feat(x,y); for(int r=0;r<6;r++){ for(int c=0;c<6;c++) A[r][c]+=f[r]*f[c]; for(int c=0;c<3;c++) A[r][6+c]+=f[r]*L[i][c]; } }
      solve(A); double[][] N=new double[n][]; for(int i=0;i<n;i++){ double[] f=feat(i%W,i/W),o=new double[3]; for(int c=0;c<3;c++) for(int r=0;r<6;r++) o[c]+=A[r][6+c]*f[r]; N[i]=o; } B=N; } return B; }
  static double[] feat(int x,int y){ double u=x/(double)W-.5,v=y/(double)H-.5; return new double[]{1,u,v,u*u,v*v,u*v}; }
  static void solve(double[][] A){ int n=6; for(int i=0;i<n;i++){ int p=i; for(int r=i;r<n;r++) if(Math.abs(A[r][i])>Math.abs(A[p][i])) p=r; double[] t=A[i];A[i]=A[p];A[p]=t; for(int r=0;r<n;r++) if(r!=i){ double q=A[r][i]/A[i][i]; for(int c=i;c<9;c++) A[r][c]-=q*A[i][c]; } } for(int i=0;i<n;i++) for(int c=6;c<9;c++) A[i][c]/=A[i][i]; }
  static double dist(double[] a,double[] b){ double x=a[0]-b[0],y=(a[1]-b[1])*1.4,w=(a[2]-b[2])*1.4; return Math.sqrt(x*x+y*y+w*w); }
  static void one(String in,String outDir,String name) throws Exception { BufferedImage im=ImageIO.read(new File(in,name+".png")); W=im.getWidth();H=im.getHeight(); int n=W*H; double[][] L=new double[n][]; for(int i=0;i<n;i++) L[i]=lab(im.getRGB(i%W,i/W));
    double[][] B=model(L); double[] d=new double[n]; for(int i=0;i<n;i++) d[i]=dist(L[i],B[i]);
    // Backdrop: joined to the edge of the picture; it runs through soft glows but not across drawn lines.
    boolean[] bg=new boolean[n]; int[] q=new int[n]; int qh=0,qt=0; for(int i=0;i<n;i++) if((i%W==0||i/W==0||i%W==W-1||i/W==H-1)&&d[i]<.03){bg[i]=true;q[qt++]=i;}
    int[] D={-1,1,-W,W}; Plan pl=PLANS.get(name); double hs=pl.dark?.02:.05,hm=pl.dark?.0155:.032; int ha=pl.dark?45:12;
    for(int pass=0;pass<2;pass++){ while(qh<qt){ int i=q[qh++]; for(int s:D){ int j=i+s; if(j<0||j>=n||bg[j]||(Math.abs(s)==1&&j/W!=i/W)) continue; if(d[j]<.034||(L[j][0]>B[j][0]+.01&&d[j]<.30&&dist(L[i],L[j])<.016)){bg[j]=true;q[qt++]=j;} } }
      if(pass==0){ boolean[] seen=new boolean[n]; int[] c=new int[n]; for(int i=0;i<n;i++) if(!bg[i]&&!seen[i]&&d[i]<hs){ int h=0,t=0; c[t++]=i; seen[i]=true; double sum=0; int x0=W,x1=0,y0=H,y1=0; while(h<t){ int a=c[h++]; sum+=d[a]; x0=Math.min(x0,a%W);x1=Math.max(x1,a%W);y0=Math.min(y0,a/W);y1=Math.max(y1,a/W); for(int s:D){int j=a+s; if(j<0||j>=n||bg[j]||seen[j]||(Math.abs(s)==1&&j/W!=a/W)||d[j]>=hs) continue; seen[j]=true;c[t++]=j;} }
          if(t>=ha&&sum/t<hm){ if(t>200) System.out.printf("%s hueco %d,%d-%d,%d area %d%n",name,x0,y0,x1,y1,t); for(int k=0;k<t;k++){bg[c[k]]=true;q[qt++]=c[k];} } } } }
    if(name.equals("explorer")){ float[] gap=fill(poly(662,392,712,396,716,440,700,456,662,444)); for(int i=0;i<n;i++) if(gap[i]>.5&&d[i]<.08) bg[i]=true; }
    // Compression noise beside the outlines is not part of the drawing.
    boolean[] near=grow(bg,2); double[][] F=new double[n][]; float[] a=new float[n];
    for(int i=0;i<n;i++){ int c=im.getRGB(i%W,i/W); double[] p={c>>16&255,c>>8&255,c&255}; if(!near[i]){F[i]=p;a[i]=1;continue;} int[] b=out(B[i]); double al=0; boolean dark=L[i][0]<B[i][0]+.02; if(dark) al=ss(.04,.12,d[i]); else { for(int k=0;k<3;k++) al=Math.max(al,p[k]>b[k]?(p[k]-b[k])/(255.0-b[k]):0); al*=ss(.02,.05,d[i]); if(!bg[i]) al=Math.max(al,ss(.05,.17,d[i])); } if(al<.012){F[i]=p;a[i]=0;continue;} double[] f=new double[3]; for(int k=0;k<3;k++) f[k]=Math.max(0,Math.min(255,b[k]+(p[k]-b[k])/al)); F[i]=f; a[i]=(float)al; }
    boolean[] done=new boolean[n]; int[] st=new int[n]; for(int i=0;i<n;i++) if(!done[i]&&a[i]>.06){ int h=0,t=0; st[t++]=i; done[i]=true; while(h<t){ int e=st[h++]; for(int s:new int[]{-1,1,-W,W,-W-1,-W+1,W-1,W+1}){ int j=e+s; if(j<0||j>=n||done[j]||a[j]<=.06||Math.abs(j%W-e%W)>1) continue; done[j]=true; st[t++]=j; } } if(t<14) for(int k=0;k<t;k++) a[st[k]]=0; }
    if(pl.blue) for(int i=0;i<n;i++) if(a[i]>0){ int[] b=out(blue(lab((int)Math.round(F[i][0])<<16|(int)Math.round(F[i][1])<<8|(int)Math.round(F[i][2])))); F[i]=new double[]{b[0],b[1],b[2]}; for(int k=0;k<3;k++) F[i][k]=Math.max(0,Math.min(255,F[i][k])); }
    BufferedImage cut=new BufferedImage(W,H,BufferedImage.TYPE_INT_ARGB); for(int i=0;i<n;i++) cut.setRGB(i%W,i/W,(int)Math.round(a[i]*255)<<24|(int)Math.round(F[i][0])<<16|(int)Math.round(F[i][1])<<8|(int)Math.round(F[i][2]));
    BufferedImage under=new BufferedImage(W,H,BufferedImage.TYPE_INT_ARGB); Graphics2D g=under.createGraphics(); g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    for(Object[] m:pl.move){ Shape s=(Shape)m[0]; Rectangle r=s.getBounds(); BufferedImage piece=new BufferedImage(r.width,r.height,BufferedImage.TYPE_INT_ARGB); Graphics2D pg=piece.createGraphics(); pg.translate(-r.x,-r.y); pg.setClip(s); pg.drawImage(cut,0,0,null); pg.dispose(); double k=(Double)m[1]; g.drawImage(piece,AffineTransform.getTranslateInstance(r.x+(Double)m[2],r.y+(Double)m[3]),null) ; if(k!=1){ g.setComposite(AlphaComposite.Clear); g.fillRect(0,0,W,H); g.setComposite(AlphaComposite.SrcOver); AffineTransform t=AffineTransform.getTranslateInstance(r.x+(Double)m[2],r.y+(Double)m[3]); t.scale(k,k); g.drawImage(piece,t,null);} clear(cut,s); }
    for(Shape s:pl.erase) clear(cut,s);
    BufferedImage o=new BufferedImage(W,OUT_H,BufferedImage.TYPE_INT_ARGB); g=o.createGraphics(); g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC); g.drawImage(under,(int)pl.dx,(int)pl.dy,null); g.drawImage(cut,(int)pl.dx,(int)pl.dy,null);
    for(int y=0;y<OUT_H;y++)for(int x=0;x<W;x++){ int c=o.getRGB(x,y); double f=(1-ss(820,1045,y))*ss(0,30,W-1-x)*ss(0,30,x)*ss(0,40,y); o.setRGB(x,y,((int)Math.round((c>>>24)*f))<<24|c&0xffffff); }
    ImageIO.write(o,"png",new File(outDir,name+".png")); }
  /** Skin, lips and metal keep their colour. */
  static double[] blue(double[] c){ double C=Math.hypot(c[1],c[2]),h=(Math.toDegrees(Math.atan2(c[2],c[1]))+360)%360,w=ss(262,282,h)*(1-ss(338,356,h)); if(w<=0) return c; double[] v=lch(c[0]+.02*w*ss(.04,.1,C),C,curve(h,262,240,300,240,325,222,356,212)); return new double[]{mix(c[0],v[0],w),mix(c[1],v[1],w),mix(c[2],v[2],w)}; }
  static void clear(BufferedImage b,Shape s){ Graphics2D g=b.createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON); g.setComposite(AlphaComposite.DstOut); g.setColor(Color.black); g.fill(s); }
}
