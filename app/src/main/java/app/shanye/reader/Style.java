package app.shanye.reader;

import android.content.*;
import android.graphics.*;
import java.io.File;
import java.util.Map;

final class Style extends ReadingProfile {
    static final String[] PAPERS={"素白","暖纸","松绿","雾蓝","暮灰","夜间"};
    static final int[] BG={0xfffcfcfa,0xfff6efdd,0xffe2ecdf,0xffe2ebf1,0xffd4d2cd,0xff161b1d};
    static final int[] FG={0xff282c2a,0xff3a3026,0xff24362f,0xff24333c,0xff2f3132,0xffb7b8b1};
    private static final int[] QUOTE={0xff805317,0xff826038,0xff346355,0xff405e79,0xff565069,0xffdfba82};
    final SharedPreferences store;
    private final SharedPreferences defaults;
    private final File dir;
    private Typeface custom;
    final Typeface serif=Typeface.create("serif",Typeface.NORMAL);

    Style(Context c) {
        super(c.getSharedPreferences("reading",Context.MODE_PRIVATE).getAll());
        store=c.getSharedPreferences("reading",Context.MODE_PRIVATE);
        defaults=c.getSharedPreferences("reading_defaults",Context.MODE_PRIVATE);
        dir=c.getFilesDir();
        loadTypeface();
        // Snapshot exactly once, before any controls can write back into the live preferences.
        if(!defaults.contains("size")) useAsDefault();
    }
    private File typeFile(int which) { return new File(dir,which==0?"typeface.otf":"typeface-alt.otf"); }
    private void loadTypeface() {
        File file=typeFile(slot);
        custom=null;
        if (file.isFile()) {
            try { custom=new Typeface.Builder(file).build(); } catch(RuntimeException ignored) { }
        }
        if (custom==null) { if(font==2) font=1; customName=""; }
    }
    // If a saved preset uses a local font, importing another font must not replace that file.
    File fontDestination() {
        ReadingProfile preset=preset();
        return typeFile(preset.font==2?1-preset.slot:slot);
    }
    void setFont(Typeface typeface,String name) {
        slot=fontDestination().equals(typeFile(0))?0:1;
        custom=typeface;customName=name;font=2;
    }
    ReadingProfile preset() { return new ReadingProfile(defaults.getAll()); }
    void useAsDefault() { write(defaults); }
    void reset(boolean all) {
        int oldSlot=slot;
        restore(preset(),all);
        if(slot!=oldSlot || (font==2 && custom==null)) loadTypeface();
        save();
    }
    void save() { write(store); }
    private void write(SharedPreferences preferences) {
        SharedPreferences.Editor out=preferences.edit();
        for(Map.Entry<String,Object> entry:values().entrySet()) {
            String key=entry.getKey();
            Object v=entry.getValue();
            if(v instanceof Integer i) out.putInt(key,i);
            else if(v instanceof Boolean b) out.putBoolean(key,b);
            else out.putString(key,(String)v);
        }
        out.apply();
    }
    String faceName() { return font==2?customName:(font==1?"宋体":"黑体"); }
    Typeface face(int index) { return index==2 && custom!=null ? custom : index==1 ? serif : Typeface.DEFAULT; }
    Typeface type() { return face(font); }
    int theme() { return dark?5:paper; }
    int paper() { return BG[theme()]; }
    int ink() { return FG[theme()]; }
    int quote() { return QUOTE[theme()]; }
    int source() { return mix(quote(),ink(),.32f); }
    int base() { return dark?0xff16181a:0xfff8f8f6; }
    int panel() { return dark?0xff202224:0xfffffefd; }
    int main() { return dark?0xffe4e5e6:0xff202427; }
    int sub() { return dark?0xffa3a7ac:0xff696f75; }
    int faint() { return dark?0xff868c91:0xff93999d; }
    int line() { return dark?0xff34373a:0xffe9eae8; }
    int track() { return dark?0xff45494d:0xffdfe3e4; }
    static final int AMBER=0xffefab50;
    int accent() { return dark?AMBER:0xff794600; }
    int tint() { return dark?0xff392d1f:0xfffff1d5; }
    int onAccent() { return 0xff2c1c0a; }
    int warn() { return dark?0xffefa699:0xffb44438; }
    static int alpha(int rgb,int value) { return (rgb&0xffffff)|(value<<24); }
    static int mix(int a,int b,float t) {
        return Color.rgb(Math.round(Color.red(a)*(1-t)+Color.red(b)*t),
                Math.round(Color.green(a)*(1-t)+Color.green(b)*t),
                Math.round(Color.blue(a)*(1-t)+Color.blue(b)*t));
    }
}
