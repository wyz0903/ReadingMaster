package app.shanye.reader;

import android.graphics.*;
import android.graphics.text.LineBreaker;
import android.os.Build;
import android.text.*;
import android.text.style.LeadingMarginSpan;
import java.util.ArrayList;
import java.util.Locale;

/** Immutable page breaks for one section at a particular window size and type scale. */
final class Typeset {
    enum Kind { TITLE, BODY, QUOTE, CREDIT }
    static final class Block {
        final StaticLayout layout;
        final int offset;
        final int firstLine;
        int endLine;
        final int x,y;
        final Kind kind;
        Block(StaticLayout layout, int offset, int firstLine, int x,int y,Kind kind) {
            this.layout=layout; this.offset=offset;
            this.firstLine=firstLine; this.x=x;this.y=y;this.kind=kind;
        }
        int bottom() { return y+layout.getLineTop(endLine)-layout.getLineTop(firstLine); }
        void draw(Canvas canvas, int from, int to, Paint marker, Path path) {
            int top = layout.getLineTop(firstLine), bottom = layout.getLineTop(endLine);
            canvas.save();
            canvas.translate(x, y-top);
            canvas.clipRect(0,top,layout.getWidth(),bottom);
            int a = Math.max(0,from-offset), b = Math.min(layout.getText().length(),to-offset);
            if (a < b) {
                path.reset();
                layout.getSelectionPath(a,b,path);
                canvas.drawPath(path,marker);
            }
            layout.draw(canvas);
            canvas.restore();
        }
    }
    static final class Page {
        final int start;
        int end;
        final ArrayList<Block> blocks = new ArrayList<>();
        Page(int pos) { start = pos; }
        void drawRule(Canvas canvas,Paint paint,int color,float density) {
            int top=-1,bottom=0;
            for(Block b:blocks) {
                if(b.kind==Kind.BODY) break;
                if(b.kind!=Kind.QUOTE && b.kind!=Kind.CREDIT) continue;
                if(top<0) top=b.y;
                bottom=b.bottom();
            }
            if(top>=0) {
                paint.setColor(Style.alpha(color,94));
                canvas.drawRoundRect(0,top+density*2,Math.max(2f,1.45f*density),bottom-density*2,density,density,paint);
            }
        }
    }
    /** Captured on the UI thread before preparing an adjacent chapter. */
    static final class Format {
        final int size,leading,gap,ink,quote,source;
        final boolean bold,indent,epigraph;
        final Typeface type;
        Format(Style s) {
            size=s.size;leading=s.leading;gap=s.gap;ink=s.ink();quote=s.quote();source=s.source();
            bold=s.bold;indent=s.indent;epigraph=s.epigraph;type=s.type();
        }
    }
    final ArrayList<Page> pages = new ArrayList<>();
    final Novel.Chapter chapter;
    private final int width,height,paragraph,indent,headGap,inset;
    private final float density;
    private int y;
    private final float leading;
    private final TextPaint body = new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final TextPaint heading = new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final TextPaint quote = new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final TextPaint credit = new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint.FontMetricsInt metrics=new Paint.FontMetricsInt();
    Typeset(Novel book, int index, Style style, float density, int width, int height) {
        this(book,index,new Format(style),density,width,height);
    }
    Typeset(Novel book, int index, Format style, float density, int width, int height) {
        chapter = book.chapters.get(index);
        this.width=width; this.height=height;this.density=density;
        inset=Math.min(Math.round(13*density),width/12);
        body.setColor(style.ink);
        body.setTextSize(style.size*density);
        body.setTypeface(style.type);
        body.setTextLocale(Locale.SIMPLIFIED_CHINESE);
        body.setFakeBoldText(style.bold);
        heading.set(body);
        heading.setTextSize(Math.min(style.size+5,30)*density);
        heading.setFakeBoldText(true);
        quote.set(body);
        quote.setColor(style.quote);
        quote.setTextSize(Math.max(13f,style.size*.90f)*density);
        credit.set(quote);credit.setColor(style.source);
        credit.setTextSize(Math.max(12f,style.size*.76f)*density);
        credit.setFakeBoldText(false);
        leading=style.leading/100f;
        paragraph=Math.round(style.gap*density);
        indent=style.indent && width>style.size*density*5 ? Math.round(body.measureText("汉汉")) : 0;
        headGap=Math.round(18*density);
        pages.add(new Page(chapter.start));
        if (chapter.body>chapter.start) {
            y = Math.min(Math.round(12*density), height/15);
            append(chapter.title,chapter.start,Kind.TITLE,false);
        }
        for (int start=chapter.body;start<chapter.end;) {
            int end=start;
            while(end<chapter.end && book.text.charAt(end)!='\n')end++;
            if (end>start) {
                String line=book.text.substring(start,end);
                boolean begins = start == 0 || book.text.charAt(start-1)=='\n';
                Kind role=Kind.BODY;
                if(style.epigraph && start<=chapter.credit) role=start==chapter.credit?Kind.CREDIT:Kind.QUOTE;
                append(line,start,role,role==Kind.BODY && begins && !line.startsWith("——") && line.length()>2);
            }
            start=end+1;
        }
        pages.get(pages.size()-1).end=chapter.end;
    }
    private void append(String text,int offset,Kind kind,boolean indented) {
        boolean title=kind==Kind.TITLE;
        boolean isCredit=kind==Kind.CREDIT;
        int x=kind==Kind.QUOTE || isCredit?inset:0;
        TextPaint paint=title?heading:kind==Kind.QUOTE?quote:isCredit?credit:body;
        CharSequence content=text;
        if (indented && indent>0) {
            SpannableString styled=new SpannableString(text);
            styled.setSpan(new LeadingMarginSpan.Standard(indent,0),0,text.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            content=styled;
        }
        paint.getFontMetricsInt(metrics);
        float spacing=title?1.38f:isCredit?1.42f:kind==Kind.QUOTE?Math.max(1.35f,leading-.08f):leading;
        int extra=Math.max(0,Math.round(paint.getTextSize()*spacing) - (metrics.descent-metrics.ascent));
        if(isCredit) y+=Math.round(5*density);
        StaticLayout.Builder builder = StaticLayout.Builder.obtain(content,0,content.length(),paint,width-x)
            .setAlignment(isCredit?Layout.Alignment.ALIGN_OPPOSITE:Layout.Alignment.ALIGN_NORMAL).setIncludePad(false)
            .setBreakStrategy(LineBreaker.BREAK_STRATEGY_SIMPLE).setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .setLineSpacing(extra,1f);
        if(isCredit) builder.setBreakStrategy(LineBreaker.BREAK_STRATEGY_BALANCED);
        if (Build.VERSION.SDK_INT>=28) builder.setUseLineSpacingFromFallbacks(true);
        if (!title && !isCredit && Build.VERSION.SDK_INT>=35 && text.codePointAt(0)>255)
            builder.setJustificationMode(LineBreaker.JUSTIFICATION_MODE_INTER_CHARACTER);
        StaticLayout layout=builder.build();
        Page page=pages.get(pages.size()-1);
        int count=layout.getLineCount();
        for(int first=0;first<count;) {
            int base=layout.getLineTop(first),end=first;
            while(end<count && y+layout.getLineTop(end+1)-base<=height) end++;
            // Avoid stranding one line of a paragraph at either page edge.
            if(end<count && !page.blocks.isEmpty() && end-first<=1) end=first;
            if(end==first && !page.blocks.isEmpty()) {
                int pos=offset+layout.getLineStart(first);
                page.end=pos;page=new Page(pos);pages.add(page);
                y=0;
                continue;
            }
            if(end==first) end++;
            if(end==count-1 && end-first>=3) end--;
            Block block=new Block(layout,offset,first,x,y,kind);
            block.endLine=end;
            page.blocks.add(block);
            y=block.bottom();
            first=end;
            if(first<count) {
                int pos=offset+layout.getLineStart(first);
                page.end=pos;page=new Page(pos);pages.add(page);
                y=0;
            }
        }
        if(title) y+=headGap;
        else if(isCredit) y+=Math.max(headGap,paragraph)+Math.round(5*density);
        else if(kind==Kind.QUOTE) y+=extra+Math.min(paragraph,Math.round(3*density));
        else y+=extra+paragraph;
    }
    void tint(Style s) {
        body.setColor(s.ink());heading.setColor(s.ink());
        quote.setColor(s.quote());credit.setColor(s.source());
    }
    int pageAt(int anchor) {
        int lo=0,hi=pages.size();
        while(lo+1<hi) {
            int mid=(lo+hi)>>>1;
            if (pages.get(mid).start<=anchor) lo=mid;
            else hi=mid;
        }
        return lo;
    }
}
