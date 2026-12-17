package app.shanye.reader;

import android.app.Activity;
import android.os.Bundle;
import android.util.DisplayMetrics;
import java.io.PrintWriter;
import java.io.StringWriter;

/** Device test. Run after importing the cleaned book, with no changes to reading data. */
public final class BookChecks extends UpgradeState {
    private void check(boolean ok,String reason) {
        if (!ok) throw new AssertionError(reason);
    }
    @Override public void onStart() {
        if(snapshot) {super.onStart();return;}
        Bundle result=new Bundle();
        try (Library db=new Library(getTargetContext())) {
            Library.Book b=null;
            for(Library.Book item:db.list()) if("沙丘".equals(item.title) && item.parts==52) b=item;
            check(b!=null,"Import books/沙丘.txt first");
            Novel n=db.load(b.id).novel;
            Style style=new Style(getTargetContext());
            result.putString("current",style.values().toString());
            result.putString("defaults",style.preset().values().toString());
            result.putString("position",b.chapter+" @ "+b.position);
            style.epigraph=true;
            DisplayMetrics m=getTargetContext().getResources().getDisplayMetrics();
            result.putString("book","chapters="+n.chapters.size()+" characters="+n.characters+" offsets="+n.text.length());
            for(int size:new int[]{19,26,14}) {
                style.size=size;style.font=size==19?1:0;style.leading=size==26?185:155;style.indent=true;
                style.margin=size==26?32:23;style.gap=8;style.bold=size==26;
                int width=m.widthPixels-2*Math.round(style.margin*m.density);
                int height=m.heightPixels-Math.round(152*m.density);
                int count=0,cursor=0,lines=0,credits=0;
                for(int i=0;i<n.chapters.size();i++) {
                    Typeset t=new Typeset(n,i,style,m.density,width,height);
                    for(int k=0;k<t.pages.size();k++) {
                        Typeset.Page p=t.pages.get(k);count++;
                        check(p.start==cursor && p.start<p.end,"page gap near "+cursor);
                        check(t.pageAt(p.start)==k && t.pageAt(p.end-1)==k,"round trip at "+cursor);
                        check(n.at(p.start)==i && n.at(p.end-1)==i,"chapter offset at "+cursor);
                        int y=0;
                        for(Typeset.Block block:p.blocks) {
                            check(block.x>=0 && block.x+block.layout.getWidth()<=width,"outside horizontal bounds "+cursor);
                            if(block.kind==Typeset.Kind.CREDIT && block.firstLine==0) credits++;
                            check(block.y>=y,"overlap at "+cursor);
                            y=block.y+block.layout.getLineTop(block.endLine)-block.layout.getLineTop(block.firstLine);
                            check(y<=height,"clipping at "+cursor);
                            for(int j=block.firstLine;j<block.endLine;j++) {
                                int a=block.offset+block.layout.getLineStart(j);
                                int z=block.offset+block.layout.getLineEnd(j);
                                if(cursor<n.text.length() && n.text.charAt(cursor)=='\n') cursor++;
                                check(cursor==a && z>a,"lost or repeated letters at "+cursor);
                                check(n.text.regionMatches(a,block.layout.getText().toString(),a-block.offset,z-a),"text mismatch "+a);
                                cursor=z;lines++;
                            }
                        }
                        if(cursor<n.text.length() && n.text.charAt(cursor)=='\n') cursor++;
                        check(cursor==p.end,"page break at "+cursor);
                    }
                }
                check(cursor==n.text.length(),"incomplete text");
                check(credits==48,"missing attribution");
                result.putString("size"+size,"PASS pages="+count+" lines="+lines+" credits="+credits+" width="+width+" height="+height);
            }
            finish(Activity.RESULT_OK,result);
        } catch(Throwable e) {
            StringWriter out=new StringWriter();e.printStackTrace(new PrintWriter(out));result.putString("failure",out.toString());
            finish(Activity.RESULT_CANCELED,result);
        }
    }
}
