package app.shanye.reader;

import java.util.LinkedHashMap;
import java.util.Map;

/** Values active on screen and reusable defaults use the same keys and validation. */
class ReadingProfile {
    int size,leading,gap,margin,paper,font,brightness,slot;
    boolean dark,bold,indent,volume,reverse,awake,slide,epigraph,grid;
    String customName;

    ReadingProfile(Map<String,?> data) {
        appearance(data);
        brightness=number(data,"brightness",0,0,100);
        volume=flag(data,"volume",true);
        reverse=flag(data,"reverse",false);
        awake=flag(data,"awake",false);
        slide=flag(data,"slide",true);
        grid=flag(data,"grid",true);
    }
    private static boolean flag(Map<String,?> data,String key,boolean fallback) {
        return data.get(key) instanceof Boolean val ? val : fallback;
    }
    private static int number(Map<String,?> data,String key,int fallback,int min,int max) {
        return data.get(key) instanceof Integer val && val>=min && val<=max ? val : fallback;
    }
    private void appearance(Map<String,?> data) {
        dark=flag(data,"dark",false);
        paper=number(data,"paper",1,0,4);
        font=number(data,"font",1,0,2);
        size=number(data,"size",19,13,36);
        leading=number(data,"leading",155,120,235);
        gap=number(data,"gap",8,0,26);
        margin=number(data,"margin",23,10,42);
        bold=flag(data,"bold",false);
        indent=flag(data,"indent",true);
        epigraph=flag(data,"epigraph",true);
        if (customName==null || font==2) {
            customName=data.get("fontName") instanceof String s?s:"";
            slot=number(data,"fontSlot",0,0,1);
        }
    }
    void restore(ReadingProfile preset,boolean all) {
        appearance(preset.values());
        if (all) {
            brightness=preset.brightness;volume=preset.volume;reverse=preset.reverse;
            awake=preset.awake;slide=preset.slide;grid=preset.grid;
        }
    }
    Map<String,Object> values() {
        Map<String,Object> keys=new LinkedHashMap<>();
        keys.put("size",size);keys.put("leading",leading);keys.put("gap",gap);
        keys.put("margin",margin);keys.put("font",font);keys.put("paper",paper);
        keys.put("dark",dark);keys.put("bold",bold);keys.put("indent",indent);
        keys.put("epigraph",epigraph);keys.put("brightness",brightness);
        keys.put("volume",volume);keys.put("reverse",reverse);keys.put("awake",awake);
        keys.put("slide",slide);keys.put("grid",grid);
        keys.put("fontName",customName);keys.put("fontSlot",slot);
        return keys;
    }
}
