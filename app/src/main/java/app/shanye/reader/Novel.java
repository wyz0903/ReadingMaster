package app.shanye.reader;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** All offsets (including saved positions) refer to UTF-16 in the canonical text. */
final class Novel {
    static final String[] ENCODINGS = {"自动", "UTF-8", "GB18030", "Big5", "UTF-16LE", "UTF-16BE"};
    static final int LIMIT = 24 * 1024 * 1024;
    static final class Decoded {
        final String text, encoding;
        Decoded(String text, String encoding) { this.text = text; this.encoding = encoding; }
    }
    static Decoded decode(byte[] bytes, int choice) throws IOException {
        if (bytes.length == 0) throw new IOException("这是一个空文件");
        if (choice < 0 || choice >= ENCODINGS.length) throw new IOException("不支持的文本编码");
        String[] attempts;
        if (choice > 0) attempts = new String[]{ENCODINGS[choice]};
        else if (prefix(bytes, 0xff, 0xfe)) attempts = new String[]{"UTF-16LE"};
        else if (prefix(bytes, 0xfe, 0xff)) attempts = new String[]{"UTF-16BE"};
        else if (prefix(bytes, 0xef, 0xbb, 0xbf)) attempts = new String[]{"UTF-8"};
        else {
            int le = 0, be = 0, size = Math.min(bytes.length, 4096);
            for (int i = 1; i < size; i += 2) {
                if (bytes[i] == 0 && bytes[i-1] != 0) le++;
                if (bytes[i-1] == 0 && bytes[i] != 0) be++;
            }
            if (le > 2 && le > be * 3) attempts = new String[]{"UTF-16LE", "UTF-8", "GB18030"};
            else if (be > 2 && be > le * 3) attempts = new String[]{"UTF-16BE", "UTF-8", "GB18030"};
            else attempts = new String[]{"UTF-8", "GB18030", "Big5"};
        }
        for (String enc: attempts) {
            try {
                String decoded = Charset.forName(enc).newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
                if (decoded.startsWith("\ufeff")) decoded = decoded.substring(1);
                if (decoded.indexOf(0) >= 0 || decoded.startsWith("\ufffe")) continue;
                if (decoded.startsWith("%PDF-") || decoded.startsWith("PK\u0003\u0004"))
                    throw new IOException("请选择纯文本 TXT 文件");
                return new Decoded(decoded, enc);
            } catch (CharacterCodingException ignored) { }
        }
        throw new IOException("无法解码，请从导入选项指定 TXT 编码");
    }
    private static boolean prefix(byte[] source, int... bytes) {
        if (source.length < bytes.length) return false;
        for (int i = 0; i < bytes.length; i++) if ((source[i] & 255) != bytes[i]) return false;
        return true;
    }

    static final class Chapter {
        final int start, body;
        int end;
        int credit=-1;
        final String title;
        Chapter(int start, int body, String title) {
            this.start = start; this.body = body; this.title = title;
        }
    }
    private static final String NUM = "[0-9０-９零〇一二两三四五六七八九十百千万廿壹贰叁肆伍陆柒捌玖拾佰仟]+";
    private static final Pattern HEAD = Pattern.compile(
        "^(?:[【\\[（(]?\\s*(?:第\\s*" + NUM + "\\s*[章回节卷部篇幕集话折]|[卷章篇]\\s*" + NUM +
        "|(?:上|中|下)[篇部卷]|(?:chapter|part|book|volume|vol\\.?)\\s+(?:[0-9]+|[ivxlcdm]+|one|two|three|four|five|six|seven|eight|nine|ten)\\b|"
        + "番外(?:篇)?\\s*" + NUM + ")\\s*[】\\]）)]?[^。！？]{0,52}[？！]?|"
        + "(?:序|序章|序幕|自序|序言|前言|楔子|引子|开篇|前记|引言|终章|终曲|结语|尾声|跋|后记|后序|后话|致谢|番外|"
        + "内容简介|作品简介|简介|正文|写在最后|译后记|译者序|注释|附录|帝国术语库|地图附注|prologue|epilogue)(?:[\\s:：·—-].{1,44})?|"
        + "附录\\s*" + NUM + ".{0,36}|[（(]" + NUM + "[）)](?:\\s*.{0,24})?|"
        + NUM + "[、.．]\\s*[^。！？]{1,26})$", Pattern.CASE_INSENSITIVE);
    private static final Pattern NUMBER_ONLY = Pattern.compile("^(?:\\d{1,4}|[一二三四五六七八九十百零]{1,5})$");
    private static final Pattern AUTHOR = Pattern.compile("^(?:作\\s*者|著者|作者名)\\s*[:：]\\s*(.{1,52})$");
    private static final Pattern TITLE = Pattern.compile("^(?:书名\\s*[:：]\\s*)?《(.{1,65})》$|^书名\\s*[:：]\\s*(.{1,65})$");
    private static final Pattern BREAKS = Pattern.compile("[\\r\\n\\u2028\\u2029]+");
    private static final int SECTION_LIMIT = 36000;
    final List<Chapter> chapters = new ArrayList<>();
    final String text;
    String title, author = "";
    int characters;

    static String trim(String s) {
        int a = 0, b = s.length();
        while (a < b && space(s.charAt(a))) a++;
        while (b > a && space(s.charAt(b-1))) b--;
        return s.substring(a,b);
    }
    private static boolean space(char c) {
        return c == '\ufeff' || c == '\u200b' || Character.isWhitespace(c) || Character.isSpaceChar(c);
    }

    /** File names and optional front matter are only interpreted on first import. */
    static Novel read(String input, String name) throws IOException {
        String fileTitle = name.replaceFirst("(?i)\\.txt$", "").trim();
        if (fileTitle.isEmpty()) fileTitle = "未命名";
        String title = fileTitle, author = "";
        Matcher breaks = BREAKS.matcher(input);
        // Keep the original String for already normalized text. Only allocate a
        // copy at the first edit, and avoid a temporary String per paragraph.
        StringBuilder clean = null;
        int position = 0, n = 0, kept = 0;
        String first = "";
        while (position < input.length()) {
            boolean next = breaks.find();
            int a = position, b = next ? breaks.start() : input.length();
            position = next ? breaks.end() : input.length();
            while (a < b && space(input.charAt(a))) a++;
            while (b > a && space(input.charAt(b-1))) b--;
            if (a == b) continue;
            if (++n <= 2) {
                String line = input.substring(a,b);
                if (n == 1) {
                    first = line;
                    Matcher bookName = TITLE.matcher(line);
                    if (bookName.matches()) {
                        title = bookName.group(1) != null ? bookName.group(1) : bookName.group(2);
                        continue;
                    }
                }
                Matcher by = AUTHOR.matcher(line);
                if (by.matches()) {
                    author = trim(by.group(1));
                    if (n == 2 && first.length() <= 45 && kept > 0
                            && !HEAD.matcher(first).matches() && !first.matches(".*[。！？].*")) {
                        title = first;
                        clean = null;
                        kept = 0;
                    }
                    continue;
                }
            }
            if (clean == null && (kept == 0 ? a != 0 : a != kept+1 || input.charAt(kept) != '\n'))
                clean = new StringBuilder(input.length()).append(input,0,kept);
            if (clean != null) {
                if (kept > 0) clean.append('\n');
                clean.append(input,a,b);
            }
            kept = b;
        }
        if (kept == 0) throw new IOException("没有可阅读的正文");
        Novel result = new Novel(clean == null ? input.substring(0,kept) : clean.toString());
        result.title = title;
        result.author = author;
        return result;
    }

    Novel(String content) {
        text = content;
        List<Chapter> headings = new ArrayList<>();
        int numeric = 0;
        Chapter loneNumber = null;
        Matcher numbers = NUMBER_ONLY.matcher(content), titles = HEAD.matcher(content);
        for (int i = 0; i < content.length();) {
            int e = content.indexOf('\n',i);
            if (e < 0) e = content.length();
            characters += e - i;
            if (e - i <= 62) {
                boolean number = numbers.region(i,e).matches();
                if (number || titles.region(i,e).matches()) {
                    Chapter ch = new Chapter(i, Math.min(e+1,content.length()), content.substring(i,e));
                    headings.add(ch);
                    if (number) { numeric++; loneNumber = ch; }
                }
            }
            i = e+1;
        }
        if (numeric == 1) headings.remove(loneNumber);
        if (headings.isEmpty() || headings.get(0).start != 0)
            headings.add(0,new Chapter(0,0,headings.isEmpty() ? "正文" : "卷首"));
        // Bound the cost of typesetting, even for a single enormous unbroken paragraph.
        for (int i = 0; i < headings.size(); i++) {
            Chapter ch = headings.get(i);
            int until = i+1 < headings.size() ? headings.get(i+1).start : text.length();
            int part = 1;
            chapters.add(ch);
            Chapter current = ch;
            while (until - current.body > SECTION_LIMIT) {
                int stop = current.body + SECTION_LIMIT;
                // Scan only the allowed tail. An unbroken file must stay linear.
                int p = -1;
                for (int j=stop-1;j>=stop-6001;j--) {
                    char c=text.charAt(j);
                    if (c=='\n') { p=j+1; break; }
                    if (p<0 && c=='。') p=j+1;
                }
                if (p<0) p=stop;
                if (Character.isLowSurrogate(text.charAt(p))) p--;
                current.end = p;
                current = new Chapter(p,p,ch.title + " · " + (++part));
                chapters.add(current);
            }
            current.end = until;
        }
        for (Chapter chapter:chapters) chapter.credit=findCredit(chapter);
    }

    /** Only a signed passage at the very start of a named section is an epigraph.
     * Keep the original text and offsets, including verse and secondary attribution. */
    private int findCredit(Chapter c) {
        if (c.start==c.body || c.body>=c.end) return -1;
        int from=c.body;
        for(int row=0;row<24 && from<c.end;row++) {
            int end=text.indexOf('\n',from);
            if(end<0 || end>c.end) end=c.end;
            if(end-c.body>1200) break;
            if (row>0 && end-from<=128 && (text.startsWith("——",from) || text.startsWith("──",from))) {
                String signature=trim(text.substring(from+2,end));
                if(signature.startsWith("摘自") || signature.startsWith("选自") ||
                   signature.startsWith("引自") || signature.startsWith("出自") ||
                   (row<=4 && signature.contains("《") && signature.endsWith("》"))) return from;
            }
            from=end+1;
        }
        return -1;
    }
    int at(int offset) {
        int lo = 0, hi = chapters.size();
        while (lo + 1 < hi) {
            int mid = (lo+hi) >>> 1;
            if (chapters.get(mid).start <= offset) lo = mid;
            else hi = mid;
        }
        return lo;
    }
    /** One checkpoint per 64 matches, independent of how far the reader scrolls. */
    final class Matches {
        private static final int BLOCK=64;
        private int[] checkpoints=new int[8];
        private final int[] window=new int[BLOCK];
        private int loaded=-1, count;
        final String term;
        final int scope;
        Matches(String term,int scope) {
            if(term.isEmpty()) throw new IllegalArgumentException("请输入关键词");
            this.term=term;
            this.scope=scope;
            int start=scope<0?0:chapters.get(scope).start;
            int end=scope<0?text.length():chapters.get(scope).end;
            String domain=scope<0?text:text.substring(start,end);
            for(int i=0;(i=domain.indexOf(term,i))>=0;i+=term.length()) {
                if(count%BLOCK==0) {
                    if(Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
                    int block=count/BLOCK;
                    if(block==checkpoints.length) checkpoints=Arrays.copyOf(checkpoints,block*2);
                    checkpoints[block]=start+i;
                }
                count++;
            }
        }
        int size() { return count; }
        int offset(int index) {
            if(index<0 || index>=count) throw new IndexOutOfBoundsException();
            int block=index/BLOCK;
            if(block!=loaded) {
                loaded=block;
                window[0]=checkpoints[block];
                for(int i=1;i<Math.min(BLOCK,count-block*BLOCK);i++)
                    window[i]=text.indexOf(term,window[i-1]+term.length());
            }
            return window[index%BLOCK];
        }
    }
    String snippet(int pos, int length) {
        int a = Math.max(0,Math.min(pos,text.length()-1));
        if (a>0 && Character.isLowSurrogate(text.charAt(a))) a--;
        int b = a + Math.min(Math.max(0,length), text.length()-a);
        if (b < text.length() && Character.isLowSurrogate(text.charAt(b))) b--;
        return text.substring(a,b).replace('\n',' ').trim();
    }
}
