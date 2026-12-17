package app.shanye.reader;

import org.junit.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import static org.junit.Assert.*;

public class ReaderUpdateTest {
    @Test public void previousSettingsBecomeAnIndependentPreset() {
        Map<String,Object> old=new HashMap<>();
        old.put("size",24);old.put("gap",13);old.put("leading",175);old.put("margin",10);
        old.put("dark",true);old.put("paper",3);old.put("font",0);old.put("bold",true);
        old.put("indent",false);old.put("volume",false);old.put("reverse",true);
        old.put("awake",true);old.put("brightness",37);old.put("slide",false);old.put("grid",false);
        old.put("learned",true);
        ReadingProfile current=new ReadingProfile(old);
        Map<String,Object> preset=current.values();
        assertFalse(preset.containsKey("learned"));
        assertTrue(current.epigraph);
        for(String key:old.keySet()) if(!key.equals("learned"))assertEquals(old.get(key),preset.get(key));
        current.size=14;current.paper=1;current.volume=true;current.brightness=0;
        current.restore(new ReadingProfile(preset),false);
        assertEquals(24,current.size);assertEquals(3,current.paper);assertTrue(current.dark);
        assertTrue(current.volume);assertEquals(0,current.brightness);
        current.restore(new ReadingProfile(preset),true);
        assertEquals(preset,current.values());
        current.indent=true;current.size=17;
        assertEquals(24,preset.get("size"));assertEquals(false,preset.get("indent"));
        ReadingProfile next=new ReadingProfile(current.values());
        assertEquals(17,next.size);assertTrue(next.indent);
    }
    @Test public void savedFontSlotAndLegacyKeys() {
        ReadingProfile saved=new ReadingProfile(Map.of("font",2,"fontName","FontA","fontSlot",0));
        ReadingProfile current=new ReadingProfile(Map.of("font",2,"fontName","FontB","fontSlot",1));
        current.restore(saved,false);
        assertEquals(2,current.font);assertEquals("FontA",current.customName);assertEquals(0,current.slot);
        ReadingProfile alternate=new ReadingProfile(Map.of("font",1,"gap",0,"brightness",100));
        current.restore(alternate,true);
        assertEquals(1,current.font);assertEquals("FontA",current.customName);
        assertEquals(0,current.gap);assertEquals(100,current.brightness);
    }
    @Test public void onlySignedPassagesAtChapterStartAreDecorated() throws Exception {
        String source="第一章 起风\n诗的第一行\n诗的第二行\n——选自《山海》\n正文。\n第二章 回家\n正文。\n——他停了下来。\n尾声\n记忆。";
        Novel book=Novel.read(source,"例子.txt");
        assertEquals(source,book.text);
        assertEquals(source.indexOf("——选自"),book.chapters.get(0).credit);
        assertEquals(-1,book.chapters.get(1).credit);
        assertEquals(-1,book.chapters.get(2).credit);
        Novel unsigned=Novel.read("一段正文。\n——没有署名。","普通.txt");
        assertEquals(-1,unsigned.chapters.get(0).credit);
        Novel longIntro=Novel.read("第一章\n"+"句子。".repeat(451)+"\n——摘自《日记》","短篇.txt");
        assertEquals(-1,longIntro.chapters.get(0).credit);
    }
    @Test public void allLocalEpigraphsAreFoundWithoutChangingTheSource() throws Exception {
        Path input=Path.of("..","books","沙丘.txt");
        org.junit.Assume.assumeTrue(Files.isRegularFile(input));
        Novel novel=Novel.read(Novel.decode(Files.readAllBytes(input),0).text,"沙丘.txt");
        int count=0,multi=0;
        for(int index=0;index<novel.chapters.size();index++) {
            Novel.Chapter c=novel.chapters.get(index);
            if(index<1||index>48) {assertEquals(-1,c.credit);continue;}
            assertTrue(c.credit>c.body && c.credit<c.end);
            assertTrue(novel.text.startsWith("——摘自",c.credit));
            assertEquals(index,novel.at(c.credit));
            if(novel.text.substring(c.body,c.credit).lines().count()>1) multi++;
            count++;
        }
        assertEquals(48,count);assertEquals(5,multi);
        assertEquals(401667,novel.text.length());assertEquals(393449,novel.characters);
    }
}
