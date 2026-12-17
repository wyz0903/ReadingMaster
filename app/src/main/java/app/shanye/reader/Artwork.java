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
    private final Random grain=new Random();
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
    @Override protected void onDraw(Canvas c) {
        c.save();
        if(book==null) {
            c.scale(getWidth()/350f,getHeight()/200f);landscape(c);c.restore();return;
        }
        c.scale(getWidth()/120f,getHeight()/174f);
        int seed=book.id.hashCode();
        int[] colors=PALETTES[book.title.contains("沙丘")?0:Math.floorMod(seed,PALETTES.length)];
        fill(Color.WHITE);gradient(colors[0],colors[1],110);
        c.drawRect(0,0,120,174,p);p.setShader(null);
        fill(0xfffff3ce);c.drawCircle(84,87,16,p);
        for(int i=0;i<4;i++) {
            fill(colors[2+i]);
            path.reset();path.moveTo(0,174);
            if (i==0) {
                path.lineTo(0,93);path.cubicTo(46,138,79,76,120,97);
            } else if(i==1) {
                path.lineTo(0,81);path.cubicTo(25,80,49,126,120,106);
            } else if(i==2) {
                path.lineTo(0,139);path.cubicTo(50,144,79,102,120,99);
            } else {
                path.lineTo(0,116);path.cubicTo(49,112,81,165,120,143);
            }
            path.lineTo(120,174);path.close();c.drawPath(path,p);
        }
        fill(0xffffdc9b);p.setStrokeWidth(.46f);p.setStyle(Paint.Style.STROKE);
        for(int i=0;i<6;i++) {
            path.reset();path.moveTo(0,116+i*2.5f);path.cubicTo(49,112+i*2,81,165+i*2,120,143+i*3);c.drawPath(path,p);
        }
        fill(0x18ffffff);
        grain.setSeed(seed);
        for (int i=0;i<800;i++) c.drawCircle(grain.nextFloat()*120,grain.nextFloat()*174,grain.nextFloat()*.45f,p);
        fill(colors[5]);p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(host.s.serif);p.setFakeBoldText(true);
        String text=book.title;
        float size=text.length()<=3?23:text.length()<=5?17:14;
        p.setTextSize(size);
        p.setLetterSpacing(text.length()<=3 ? .12f : 0);
        int split=p.breakText(text,true,94,null);
        c.drawText(text.substring(0,split),62,split==text.length()?44:31,p);
        if(split<text.length()) {
            String second=text.substring(split);
            if (p.measureText(second)>94) second=second.substring(0,p.breakText(second,true,77,null))+"…";
            c.drawText(second,62,51,p);
        }
        p.setLetterSpacing(0);p.setTextSize(7.5f);p.setFakeBoldText(false);
        String author=book.author.isEmpty()?"":book.author;
        c.drawText(author.substring(0,p.breakText(author,true,90,null)),62,65,p);
        p.setShader(spine);
        c.drawRect(0,0,9,174,p);p.setShader(null);
        c.restore();
    }
}
