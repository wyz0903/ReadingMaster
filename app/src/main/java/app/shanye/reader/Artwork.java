package app.shanye.reader;

import android.graphics.*;
import android.view.View;
import java.util.Random;

/** A small set of landscape prints, drawn at the actual cover size. */
final class Artwork extends View {
    private final Library.Book book;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final MainActivity host;
    private final Shader spine=new LinearGradient(0,0,9,0,new int[]{0x66000000,0x12ffffff,0x21000000,0},new float[]{0,.32f,.58f,1},Shader.TileMode.CLAMP);
    private static final int[][] PALETTES={
        {0xffffe4ad,0xffedb978,0xffdf8a46,0xffbb5731,0xff7a3321,0xff3a2520},
        {0xffdfeae0,0xffa1c7bd,0xff75ada4,0xff3a8782,0xff1d5559,0xff163a3d},
        {0xffffefe3,0xffe6b9b5,0xffc59196,0xffa46371,0xff844354,0xff482634},
        {0xffe4ebf8,0xffa7bfd7,0xff799bb7,0xff506d95,0xff354568,0xff1e3044},
        {0xfffff0c8,0xffd4ce93,0xffa8b376,0xff748955,0xff415e44,0xff263b32}
    };
    Artwork(MainActivity context,Library.Book book) {
        super(context); this.book=book; this.host=context;
        if(book!=null) setContentDescription(book.title+" 封面");
    }
    private void fill(int color) { p.setColor(color);p.setStyle(Paint.Style.FILL); }
    private void gradient(int color1,int color2,float y) {
        p.setShader(new LinearGradient(0,0,0,y,color1,color2,Shader.TileMode.CLAMP));

    }
    private void landscape(Canvas c) {
        fill(Color.WHITE);gradient(0xff214f4a,0xff528276,185);c.drawRect(0,0,350,200,p);p.setShader(null);
        fill(0xffefcb92);c.drawCircle(292,42,19,p);
        for(int i=0;i<4;i++) {
            fill(new int[]{0xff639082,0xff42786e,0xff275d55,0xff18473f}[i]);
            path.reset();path.moveTo(0,200);
            Random r=new Random(618+i*31);
            for(int x=0;x<=360;x+=3) {
                float y=(float)(79+24*i+16*Math.sin(x*.046+i*2)+11*Math.cos(x*.087+i*2.6)+r.nextFloat()*2);
                path.lineTo(x,y);
            }
            path.lineTo(360,200);path.close();c.drawPath(path,p);
        }
        p.setShader(new LinearGradient(140,0,345,0,0xff15463f,0x0015463f,Shader.TileMode.CLAMP));
        c.drawRect(0,0,350,200,p);p.setShader(null);
    }
    private void scene(Canvas c,int[] palette,int seed) {
        int motif=Math.floorMod(seed,5);
        int x=76+Math.floorMod(seed/7,19);
        fill(0xfffff3ce);c.drawCircle(x,88,15,p);
        for(int i=0;i<4;i++) {
            fill(palette[2+i]);
            path.reset();path.moveTo(0,174);
            int y=94+i*15;
            if(motif==4) { // Inlet, with distant sails
                if(i==0) {
                    path.lineTo(0,82);path.cubicTo(38,80,45,115,120,97);
                } else {
                    path.lineTo(0,y);
                    path.cubicTo(30,y+i*6,78,y-i*7,120,y+5);
                }
            } else if(motif==1) { // Folded mountain ridges
                path.lineTo(0,y+3);path.lineTo(21,y-6-i);path.lineTo(32,y+1);
                path.lineTo(53+i*9,y-16);path.lineTo(86+i*8,y+4);path.lineTo(120,y-14+i);
            } else {
                path.lineTo(0,y+(i%2==0?14:-13));
                path.cubicTo(38,y-25,69,y+34,120,y-12+i*2);
            }
            path.lineTo(120,174);path.close();c.drawPath(path,p);
        }
        if(motif==0 || motif==1) {
            for(int j=0;j<11;j++) {
                int u=9+j*12;
                float h=14+Math.floorMod(seed+j*7,25),y=142+(float)Math.sin(j*.61)*6;
                fill(palette[5]);
                for(int k=0;k<3;k++) {
                    float top=y-h+k*h*.27f;
                    path.reset();path.moveTo(u,top);
                    path.lineTo(u-3-k*1.6f,top+h*.56f);path.lineTo(u+3+k*1.6f,top+h*.56f);
                    path.close();c.drawPath(path,p);
                }
            }
        }
        if(motif==4) {
            fill(0xffffecc3);
            path.reset();path.moveTo(36,99);path.lineTo(36,120);path.lineTo(23,120);path.close();
            path.moveTo(38,105);path.lineTo(38,120);path.lineTo(46,120);path.close();c.drawPath(path,p);
            fill(palette[5]);path.reset();path.moveTo(21,122);path.lineTo(48,122);
            path.lineTo(42,126);path.lineTo(26,126);path.close();c.drawPath(path,p);
            fill(0xffffe2a1);p.setStrokeWidth(.7f);
            for(int i=0;i<13;i++) {
                float u=15+Math.floorMod(seed+i*27,88);
                c.drawLine(u,126+i*3,u+6+i%9,126+i*3,p);
            }
        } else if(motif==3) {
            fill(0xffffebbd);p.setStrokeWidth(.65f);
            for(int i=0;i<7;i++){
                int u=12+i*7,v=74+(i*13)%19;
                c.drawCircle(u,v,i%3==0?1.4f:.9f,p);
                if(i>0)c.drawLine(u-7,74+((i-1)*13)%19,u,v,p);
            }
        } else if(motif==2) {
            fill(0xffffdc9b);p.setStrokeWidth(.48f);p.setStyle(Paint.Style.STROKE);
            for(int i=0;i<7;i++) {
                path.reset();path.moveTo(0,131+i*2);path.cubicTo(36,120+i*2,68,175+i*2,120,137+i*3);c.drawPath(path,p);
            }
        }
        if(motif!=3) {
            fill(Style.alpha(palette[5],196));p.setStrokeWidth(.9f);p.setStyle(Paint.Style.STROKE);
            for(int i=0;i<3;i++){
                int u=30+i*11,v=74+i%2*6;
                path.reset();path.moveTo(u-4,v-2);path.quadTo(u-1,v-2,u,v);
                path.quadTo(u+1,v-3,u+4,v-3);c.drawPath(path,p);
            }
        }
    }
    private static final float[] PAPER=texture();
    private static float[] texture() {
        Random r=new Random(821);
        float[] pts=new float[1280];
        for(int i=0;i<pts.length;i+=2){pts[i]=r.nextFloat()*120;pts[i+1]=r.nextFloat()*174;}
        return pts;
    }
    @Override protected void onDraw(Canvas c) {
        c.save();
        if(book==null) {
            c.scale(getWidth()/350f,getHeight()/200f);landscape(c);c.restore();return;
        }
        c.scale(getWidth()/120f,getHeight()/174f);
        int seed=book.id.hashCode();
        int[] colors=PALETTES[Math.floorMod(seed^(seed>>>14),PALETTES.length)];
        fill(Color.WHITE);gradient(colors[0],colors[1],110);
        c.drawRect(0,0,120,174,p);p.setShader(null);
        scene(c,colors,seed);
        fill(0x22ffffff);p.setStrokeWidth(.62f);c.drawPoints(PAPER,p);
        fill(colors[5]);p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(host.s.serif);p.setFakeBoldText(true);
        String text=book.title;
        float size=text.length()<=3?23:text.length()<=5?17:14;
        p.setTextSize(size);
        p.setLetterSpacing(text.length()<=3 ? .12f : 0);
        int split=p.breakText(text,true,94,null);
        c.drawText(text,0,split,62,split==text.length()?44:31,p);
        if(split<text.length()) {
            String second=text.substring(split);
            if (p.measureText(second)>94) second=second.substring(0,p.breakText(second,true,77,null))+"…";
            c.drawText(second,62,51,p);
        }
        p.setLetterSpacing(0);p.setTextSize(7.5f);p.setFakeBoldText(false);
        String author=book.author;
        c.drawText(author,0,p.breakText(author,true,90,null),62,65,p);
        p.setShader(spine);
        c.drawRect(0,0,9,174,p);p.setShader(null);
        c.restore();
    }
}
