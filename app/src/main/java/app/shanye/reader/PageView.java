package app.shanye.reader;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.os.Bundle;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;
import java.text.SimpleDateFormat;
import java.util.*;

final class PageView extends View {
    final Controls a;
    final Style s;
    final Novel novel;
    final Library.Book book;
    final TreeMap<Integer,Long> marks;
    private final LinkedHashMap<Integer,Typeset> cache=new LinkedHashMap<>(4,0.75f,true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Integer,Typeset> entry) { return size()>3; }
    };
    private final TextPaint small=new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final SimpleDateFormat clock=new SimpleDateFormat("HH:mm",Locale.CHINA);
    private String currentTime=clock.format(new Date());
    private final GestureDetector gestures;
    int chapterIndex, pageIndex, anchor;
    int hit=-1,hitEnd=-1;
    int previousAnchor=-1;
    private int left,top,width,height;
    private Typeset typeset;
    private Typeset.Format format;
    private java.util.concurrent.Future<?> preparing;
    private int scheduled=-1;
    private String runningTitle="",folio="",percentage="";
    private float shift;
    private ValueAnimator animation;
    private int previousPage;
    private Typeset previous;
    private final Runnable tick=new Runnable() {
        @Override public void run() {
            currentTime=clock.format(new Date());
            invalidate();
            postDelayed(this,60050-System.currentTimeMillis()%60000);
        }
    };
    PageView(Controls a,Library.Loaded loaded,TreeMap<Integer,Long> bookmarks) {
        super(a);
        this.a=a; s=a.s; book=loaded.book; novel=loaded.novel;
        marks=bookmarks;
        anchor=Math.max(0,Math.min(book.position,novel.text.length()-1));
        small.setTextSize(a.dp(12));
        setClickable(true); setFocusable(true);
        setOnLongClickListener(v->{a.toggleMark();return true;});
        gestures=new GestureDetector(a,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onSingleTapUp(MotionEvent e) {
                float x=e.getX()/getWidth();
                if (x<0.32f) turn(-1);
                else if (x>0.68f) turn(1);
                else performClick();
                return true;
            }
            @Override public void onLongPress(MotionEvent e) { longPress=true; performLongClick(); }
        });
    }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); post(tick); }
    @Override protected void onDetachedFromWindow() {
        removeCallbacks(tick); cancelAnimation(); cancelPreparation(); super.onDetachedFromWindow();
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) { reflow(); }
    void reflow() {
        cancelAnimation(); cancelPreparation(); cache.clear();
        format=new Typeset.Format(s);
        left=Math.max(a.dp(s.margin),(getWidth()-a.dp(670))/2);
        top=a.dp(getHeight()<a.dp(420) ? 32 : 47);
        width=getWidth()-2*left; height=getHeight()-top*2;
        if (width<a.dp(48) || height<a.dp(52)) {typeset=null;return;}
        locate(anchor);
    }
    boolean ready() { return typeset!=null; }
    void recolor() {
        cancelPreparation();
        format=new Typeset.Format(s);
        for(Typeset layout:cache.values()) layout.tint(s);
        invalidate();
    }
    private void cancelPreparation() {
        if(preparing!=null) preparing.cancel(false);
        preparing=null;scheduled=-1;
    }
    private void prepare(int index) {
        if(!isAttachedToWindow() || index<0 || index>=novel.chapters.size() ||
            scheduled==index || cache.containsKey(index)) return;
        cancelPreparation();
        scheduled=index;
        Typeset.Format spec=format;
        int w=width,h=height;
        float density=a.density;
        preparing=Controls.worker.submit(()->{
            Typeset layout=new Typeset(novel,index,spec,density,w,h);
            a.runOnUiThread(()->{
                if(format!=spec || scheduled!=index || !isAttachedToWindow()) return;
                scheduled=-1;
                if(!cache.containsKey(index)) cache.put(index,layout);
            });
        });
    }
    void go(int pos) { hit=hitEnd=-1; jump(pos); }
    void jump(int pos) {
        if (pos!=anchor) previousAnchor=anchor;
        cancelAnimation();
        locate(pos);
    }
    void returnFromJump() {
        if(previousAnchor<0) return;
        go(previousAnchor);
        previousAnchor=-1;
    }
    private Typeset layoutFor(int index) {
        Typeset t=cache.get(index);
        if (t==null) {
            if(index==scheduled) cancelPreparation();
            t=new Typeset(novel,index,format,a.density,width,height);
            cache.put(index,t);
        }
        return t;
    }
    private void locate(int pos) {
        anchor=Math.max(0,Math.min(pos,novel.text.length()-1));
        if (width<a.dp(48) || height<a.dp(52)) return;
        chapterIndex=novel.at(anchor);
        typeset=layoutFor(chapterIndex);
        pageIndex=typeset.pageAt(anchor);
        book.position=anchor;
        book.chapter=typeset.chapter.title;
        book.done=page().end>=novel.text.length();
        runningTitle=TextUtils.ellipsize(pageIndex==0?book.title:book.chapter,small,
            Math.max(0,width-a.dp(74)),TextUtils.TruncateAt.END).toString();
        folio=(pageIndex+1)+" / "+typeset.pages.size();
        percentage=book.percent();
        setContentDescription(book.chapter+"，第 "+(pageIndex+1)+" 页，共 "+typeset.pages.size()+" 页，"+book.percent()
                +"。"+novel.text.substring(page().start,page().end));
        invalidate();
        a.moved();
        if(pageIndex+2>=typeset.pages.size()) prepare(chapterIndex+1);
        else if(pageIndex<=1 && anchor>0) prepare(chapterIndex-1);
    }
    void turn(int dir) {
        if (typeset==null) return;
        int dest=dir>0?page().end:page().start-1;
        if(dest<0 || dest>=novel.text.length()) {
            a.notice(dir>0?"已到全书末页":"已是第一页"); return;
        }
        cancelAnimation();
        Typeset old=typeset;
        int before=pageIndex;
        hit=hitEnd=-1;
        if (dir<0) {
            Typeset target=layoutFor(novel.at(dest));
            dest=target.pages.get(target.pageAt(dest)).start;
        }
        locate(dest);
        if (s.slide && ValueAnimator.areAnimatorsEnabled()) {
            previous=old; previousPage=before;
            shift=dir*getWidth();
            animation=ValueAnimator.ofFloat(shift,0);
            animation.setDuration(165); animation.setInterpolator(new DecelerateInterpolator(1.4f));
            animation.addUpdateListener(v->{shift=(float)v.getAnimatedValue(); if(shift==0) previous=null; invalidate();});
            animation.start();
        }
    }
    private void cancelAnimation() { if (animation!=null) animation.cancel(); previous=null; shift=0; }
    Typeset.Page page() { return typeset.pages.get(pageIndex); }
    Integer marked() {
        if(typeset==null) return null;
        Integer p=marks.ceilingKey(page().start);
        return p!=null && p<page().end ? p : null;
    }
    private float downX,downY;
    private boolean longPress;
    @Override public boolean onTouchEvent(MotionEvent event) {
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN) {
            downX=event.getX(); downY=event.getY(); longPress=false;
        }
        if(event.getActionMasked()==MotionEvent.ACTION_UP) {
            float dx=event.getX()-downX, dy=event.getY()-downY;
            if(Math.max(Math.abs(dx),Math.abs(dy))>a.dp(32)) {
                if (!longPress) turn((Math.abs(dx)>Math.abs(dy)?dx:dy)<0?1:-1);
                MotionEvent cancel=MotionEvent.obtain(event); cancel.setAction(MotionEvent.ACTION_CANCEL);
                gestures.onTouchEvent(cancel);cancel.recycle();return true;
            }
        }
        gestures.onTouchEvent(event);return true;
    }
    @Override public boolean performClick() { super.performClick(); a.menu(); return true; }
    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo node) {
        super.onInitializeAccessibilityNodeInfo(node);
        node.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK,"阅读菜单"));
        node.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK,
                marked()==null?"添加书签":"移除书签"));
        node.setScrollable(true);
        node.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        node.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }
    @Override public boolean performAccessibilityAction(int action,Bundle args) {
        if (action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD || action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            turn(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD?1:-1);return true;
        }
        return super.performAccessibilityAction(action,args);
    }
    @Override protected void onDraw(Canvas canvas) {
        canvas.drawColor(s.paper());
        if(typeset==null || width<=0 || height<=0) return;
        small.setColor(Style.alpha(s.ink(),165));
        float y=top*0.48f+small.getTextSize()*.32f;
        canvas.drawText(runningTitle,left,y,small);
        if(marked()!=null) {
            float x=left+width-a.dp(61), w=a.dp(11), h=a.dp(20);
            path.reset();path.moveTo(x,0);path.lineTo(x+w,0);path.lineTo(x+w,h);
            path.lineTo(x+w/2,h-w*.35f);path.lineTo(x,h);path.close();
            paint.setColor(s.dark?0xffd79f71:0xffbb6539);canvas.drawPath(path,paint);
        }
        canvas.drawText(currentTime,left+width-small.measureText(currentTime),y,small);
        if(previous!=null && shift!=0) drawPage(canvas,previous.pages.get(previousPage),shift-Math.signum(shift)*getWidth());
        drawPage(canvas,page(),shift);
        float bottom=getHeight()-top*.31f;
        canvas.drawText(folio,left,bottom,small);
        canvas.drawText(percentage,left+width-small.measureText(percentage),bottom,small);
        float start=left+a.dp(69), end=left+width-a.dp(55), cy=bottom-a.dp(4);
        if(end>start) {
            paint.setColor(Style.alpha(s.ink(),32));
            canvas.drawRoundRect(start,cy,end,cy+a.dp(1.5f),3,3,paint);
            paint.setColor(Style.alpha(s.ink(),128));
            canvas.drawRoundRect(start,cy,Math.min(end,start+Math.max(a.dp(2),(end-start)*book.permille()/1000f)),cy+a.dp(1.5f),3,3,paint);
        }
    }
    void drawPage(Canvas canvas,Typeset.Page page,float dx) {
        canvas.save(); canvas.translate(left+dx,top);
        page.drawRule(canvas,paint,s.quote(),a.density);
        paint.setColor(s.dark?0x885a833d:0x99ffcb5e);
        for(Typeset.Block b:page.blocks) b.draw(canvas,hit,hitEnd,paint,path);
        canvas.restore();
    }
}
