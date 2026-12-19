package app.shanye.reader;

import org.junit.Test;
import static org.junit.Assert.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class NovelTest {
    @Test public void decoders() throws Exception {
        String sample="第一章 海风\r\n傍晚的海滩，远处有船。";
        for (String code: new String[]{"GB18030","UTF-8","UTF-16","UTF-16BE","UTF-16LE"}) {
            String content=code.startsWith("UTF-16")&&!code.equals("UTF-16")?"\ufeff"+sample:sample;
            assertEquals(code,sample,Novel.decode(content.getBytes(code),0).text);
        }
        assertEquals(sample,Novel.decode(("\ufeff"+sample).getBytes("UTF-8"),0).text);
        String traditional="第一章 旅行的風景";
        assertEquals(traditional,Novel.decode(traditional.getBytes("Big5"),3).text);
    }
    @Test public void commonChaptersAndFrontMatter() throws Exception {
        Novel n=Novel.read("《岛》\r\n作者：林海\n\n　序章　\n　　归途。\r第十二章 灯火\r\n第一天到了。\nChapter 18: Later\nsea\n尾声\n结束。","a.txt");
        assertEquals("岛",n.title);assertEquals("林海",n.author);
        assertEquals(4,n.chapters.size());assertEquals("第十二章 灯火",n.chapters.get(1).title);
        assertTrue(n.text.startsWith("序章\n归途。"));
        assertEquals(1,n.at(n.text.indexOf("第一天")));
        assertEquals(2,n.at(n.text.indexOf("Chapter")));
    }
    @Test public void noTitlesAndPartialTitles() throws Exception {
        Novel n=Novel.read("无标题小说。\n正文第一段。\n这是第二段。","短篇.TXT");
        assertEquals("短篇",n.title);assertEquals(1,n.chapters.size());
        assertEquals(0,n.chapters.get(0).body);
        Novel pre=Novel.read("一段前言\n第一章\n内容\n第二章\n内容二","a.txt");
        assertEquals(3,pre.chapters.size());assertEquals("卷首",pre.chapters.get(0).title);
        Novel numeric=Novel.read("1\n春风\n2\n秋雨","二.txt");assertEquals(2,numeric.chapters.size());
    }
    @Test public void veryLongUnbrokenText() throws Exception {
        String source="一"+"🌅".repeat(50011);
        Novel n=Novel.read(source,"1.txt");int pos=0;
        assertTrue(n.chapters.size()>=3);
        for(Novel.Chapter c:n.chapters) {
            assertEquals(pos,c.start);assertFalse(Character.isLowSurrogate(n.text.charAt(c.start)));
            assertTrue(c.end>c.start);pos=c.end;
        }
        assertEquals(source.length(),pos);
    }
    @Test public void searchSupportsRandomAccessBeyondTheFirstThousandHits() throws Exception {
        Novel n=Novel.read("第一章 海岸\n"+"风🌊".repeat(5027)+"\n第二章 远山\n风🌊风🌊","航海.txt");
        Novel.Matches all=n.new Matches("🌊",-1);
        assertEquals(5029,all.size());
        int first=n.text.indexOf("🌊");
        for(int i:new int[]{5000,0,63,64,1000,5026,128,127,1}) assertEquals(first+3*i,all.offset(i));
        Novel.Matches part=n.new Matches("🌊",1);
        assertEquals(2,part.size());
        assertEquals(n.text.lastIndexOf("🌊"),part.offset(1));
        assertEquals(part.offset(0),all.offset(5027));
        assertEquals(0,n.new Matches("风雪",0).size());
        assertEquals(0,n.new Matches("\n第二章",0).size());
        assertThrows(IndexOutOfBoundsException.class,()->part.offset(2));
        assertThrows(IllegalArgumentException.class,()->n.new Matches("",-1));
        assertEquals("🌊",n.snippet(first+1,2));
        assertEquals("",n.snippet(first,1));
        assertEquals(2,Novel.read("哈哈哈哈哈","笑.txt").new Matches("哈哈",-1).size());
    }
    @Test public void splitPreservesBreakPriorityAndOnlyLooksAtTheAllowedTail() throws Exception {
        String text="文".repeat(30000)+"\n"+"风".repeat(3999)+"。"+"潮".repeat(6000);
        assertEquals(30001,new Novel(text).chapters.get(0).end);
        assertEquals(34001,new Novel(text.replace('\n','风')).chapters.get(0).end);
        assertEquals(36000,new Novel("文".repeat(29998)+"。"+"风".repeat(9010)).chapters.get(0).end);
    }
    @Test public void emptyOrInvalid() {
        assertThrows(IOException.class,()->Novel.read("\n\r　 \t","空.txt"));
        assertThrows(IOException.class,()->Novel.decode(new byte[0],0));
        assertThrows(IOException.class,()->Novel.decode("PK\u0003\u0004abc".getBytes(StandardCharsets.UTF_8),0));
        assertThrows(IOException.class,()->Novel.decode(new byte[]{(byte)0xc3},1));
    }
    @Test public void localReadingCopy() throws Exception {
        Path file=Paths.get("..","books","沙丘.txt");
        org.junit.Assume.assumeTrue(Files.isRegularFile(file));
        Novel n=Novel.read(Novel.decode(Files.readAllBytes(file),0).text,"沙丘.txt");
        assertEquals("沙丘",n.title);assertEquals("弗兰克·赫伯特",n.author);
        assertEquals(52,n.chapters.size());
        assertEquals("内容简介",n.chapters.get(0).title);
        assertEquals("第一卷 沙丘 · 第01章",n.chapters.get(1).title);
        assertEquals("第二卷 穆阿迪布 · 第01章",n.chapters.get(23).title);
        assertEquals("第三卷 先知 · 第01章",n.chapters.get(38).title);
        assertEquals("帝国术语库",n.chapters.get(49).title);
        assertEquals("地图附注",n.chapters.get(50).title);
        assertEquals("后记",n.chapters.get(51).title);
        assertEquals(4,n.text.split("SPICE",-1).length-1);
        int expected=0;
        for(int i=0;i<52;i++) {
            Novel.Chapter ch=n.chapters.get(i);
            assertEquals(expected,ch.start);assertEquals(i,n.at(ch.start));
            assertEquals(i,n.at(ch.end-1));assertTrue(ch.body<ch.end);
            expected=ch.end;
        }
        assertEquals(n.text.length(),expected);
        System.out.println("characters="+n.characters+" positions="+n.text.length());
    }
}
