package app.shanye.reader;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.text.style.BackgroundColorSpan;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

abstract class Controls extends Ui {
    Library db;
    PageView page;
    FrameLayout menuLayer;
    private String lastQuery="";
    private boolean preview;
    private boolean checkingUpdate;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    abstract void home();
    abstract void chooseFont();

    void read(Library.Loaded loaded) {
        clearViews();
        lastQuery="";
        page=new PageView(this,loaded,db.marks(loaded.book));
        frame(root,page,FULL,FULL,CENTER);
        readingWindow();
        if(!s.store.getBoolean("learned",false)) {
            s.store.edit().putBoolean("learned",true).apply();
            notice("轻点两侧翻页，点中央打开菜单，长按加书签");
        } else if (loaded.duplicate) notice("已在书架，回到上次阅读位置");
    }
    void readingWindow() {
        chrome(true,s.paper());
        if (s.awake) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowManager.LayoutParams lp=getWindow().getAttributes();
        lp.screenBrightness=s.brightness==0?-1f:Math.max(.025f,s.brightness/100f);
        getWindow().setAttributes(lp);
    }
    void moved() { if(page!=null) db.save(page.book); }
    void clearViews() {
        replaceSheet(); hideMenu(); root.removeAllViews(); page=null;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowManager.LayoutParams lp=getWindow().getAttributes();
        lp.screenBrightness=-1f; getWindow().setAttributes(lp);
    }
    void hideMenu() {
        if(menuLayer!=null) {
            root.removeView(menuLayer);menuLayer=null;
            root.setBackgroundColor(page==null?s.base():s.paper());
        }
    }
    @Override void closeSheet() {
        super.closeSheet();
        if (page!=null) chrome(true,s.paper());
    }
    @Override void showSheet(LinearLayout body,int height) {
        hideMenu();
        super.showSheet(body,height);
        backdrop(false);
    }
    private void showPreview(LinearLayout body) {
        showSheet(body,WRAP);
        backdrop(true);
    }
    private void backdrop(boolean clear) {
        preview=clear;
        if(sheet==null)return;
        sheet.setBackgroundColor(clear?0:0x46061014);
        sheet.getChildAt(0).setElevation(clear?dp(14):0);
        int base=page==null?s.base():s.paper();
        int dim=clear?base:Style.mix(base,0xff061014,70/255f);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{dim,s.panel()}));
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int code=event.getKeyCode();
        if(page!=null && sheet==null && s.volume &&
           (code==KeyEvent.KEYCODE_VOLUME_UP||code==KeyEvent.KEYCODE_VOLUME_DOWN)) {
            if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0) {
                hideMenu();
                page.turn((code==KeyEvent.KEYCODE_VOLUME_UP)^s.reverse?-1:1);
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }
    void toggleMark() {
        if(page==null) return;
        Integer existing=page.marked();
        if(existing!=null) {
            db.bookmark(page.book,existing,null);page.marks.remove(existing);notice("已移除书签");
        } else {
            int pos=page.page().start;
            long stamp=System.currentTimeMillis();
            db.bookmark(page.book,pos,stamp);page.marks.put(pos,stamp);notice("已添加书签");
        }
        page.invalidate();hideMenu();
    }
    void menu() {
        if(page==null) return;
        if(menuLayer!=null) {hideMenu();return;}
        root.setBackgroundColor(s.panel());
        menuLayer=frame(root,new FrameLayout(this),FULL,FULL,CENTER);
        menuLayer.setBackgroundColor(0x2c081510);menuLayer.setOnClickListener(v->hideMenu());
        LinearLayout bar=frame(menuLayer,box(true),FULL,52,Gravity.TOP);
        bar.setBackgroundColor(s.panel());bar.setClickable(true);pad(bar,5,0,7,0);
        in(bar,button(R.drawable.ic_back,"返回书架",this::home),44,44);
        TextView title=in(bar,one(page.book.title,16,s.main(),true),0,FULL,1);
        title.setOnClickListener(v->home());
        if (page.previousAnchor>=0) {
            in(bar,button(R.drawable.ic_restore,"返回跳转前",()->{page.returnFromJump();hideMenu();}),46,46);
        }
        in(bar,button(R.drawable.ic_search,"全文搜索",()->search(lastQuery)),46,46);
        boolean marked=page.marked()!=null;
        in(bar,button(marked?R.drawable.ic_marked:R.drawable.ic_mark,marked?"移除书签":"添加书签",this::toggleMark),46,46);

        LinearLayout bottom=frame(menuLayer,box(false),FULL,WRAP,Gravity.BOTTOM);
        bottom.setBackgroundColor(s.panel()); bottom.setClickable(true);pad(bottom,9,12,9,7);
        if(page.hit>=0 && !lastQuery.isEmpty()) {
            LinearLayout matches=in(bottom,box(true),FULL,46);
            in(matches,button(R.drawable.ic_close,"结束查找",()->{
                page.hit=page.hitEnd=-1;lastQuery="";page.invalidate();hideMenu();
            }),42,42);
            TextView term=in(matches,one(lastQuery,15,s.accent(),true),0,FULL,1);
            term.setOnClickListener(v->search(lastQuery));
            in(matches,button(R.drawable.ic_up,"上一个匹配项",()->match(-1)),44,44);
            in(matches,button(R.drawable.ic_down,"下一个匹配项",()->match(1)),44,44);
            divider(bottom);space(bottom,5);
        }
        LinearLayout info=in(bottom,box(true),FULL,27);pad(info,11,0);
        TextView chapter=in(info,one(page.book.chapter,14,s.main(),false),0,FULL,1);
        chapter.setOnClickListener(v->contents(false));
        TextView progress=in(info,one(page.book.percent(),13,s.sub(),false),WRAP,FULL);
        progress.setFontFeatureSettings("tnum");
        LinearLayout track=in(bottom,box(true),FULL,48);
        in(track,button(R.drawable.ic_previous,"上一章",()->chapterBy(-1)),44,44);
        SeekBar slider=in(track,seek(1000,page.book.permille()),0,42,1);
        slider.setContentDescription("全书进度");
        slider.setOnSeekBarChangeListener(new Slider(){
            int offset;
            @Override public void onProgressChanged(SeekBar bar,int value,boolean user) {
                offset=(int)((long)value*(page.book.size-1)/1000);
                chapter.setText(page.novel.chapters.get(page.novel.at(offset)).title);
                progress.setText(Library.Book.format(value));
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { offset=page.anchor; }
            @Override public void onStopTrackingTouch(SeekBar bar) { page.go(offset); hideMenu(); }
        });
        in(track,button(R.drawable.ic_next,"下一章",()->chapterBy(1)),44,44);
        divider(bottom);space(bottom,4);
        LinearLayout row=in(bottom,box(true),FULL,61);
        in(row,tool(R.drawable.ic_toc,"目录",s.main(),()->contents(false)),0,FULL,1);
        in(row,tool(R.drawable.ic_mark,"书签",s.main(),()->contents(true)),0,FULL,1);
        in(row,tool(R.drawable.ic_font,"排版",s.main(),this::typography),0,FULL,1);
        in(row,tool(s.dark?R.drawable.ic_sun:R.drawable.ic_moon,s.dark?"日间":"夜间",s.main(),()->{
            s.dark=!s.dark;refreshStyle();hideMenu();
        }),0,FULL,1);
        in(row,tool(R.drawable.ic_tune,"设置",s.main(),this::options),0,FULL,1);
        bottom.setTranslationY(dp(32));bottom.animate().translationY(0).setDuration(140).start();
    }
    private void match(int direction) {
        String text=page.novel.text;
        int i=direction>0?text.indexOf(lastQuery,page.hitEnd):text.lastIndexOf(lastQuery,page.hit-1);
        if(i<0) {notice(direction>0?"没有下一处匹配":"没有上一处匹配");return;}
        int before=page.previousAnchor;
        page.hit=i;page.hitEnd=i+lastQuery.length();page.jump(i);
        page.previousAnchor=before;hideMenu();
    }
    void chapterBy(int delta) {
        int i=page.chapterIndex+delta;
        if(i>=0 && i<page.novel.chapters.size()) {page.go(page.novel.chapters.get(i).start);hideMenu();}
        else notice(delta<0?"已经是第一章":"已经是最后一章");
    }
    ListView rows(LinearLayout parent, List<Integer> values, IntFunction<View> build) {
        ListView list=in(parent,new ListView(this),FULL,0,1);
        list.setDivider(null);list.setVerticalScrollBarEnabled(true);
        list.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        list.setAdapter(new BaseAdapter(){
            @Override public int getCount(){return values.size();}
            @Override public Object getItem(int pos){return values.get(pos);}
            @Override public long getItemId(int pos){return values.get(pos);}
            @Override public View getView(int pos,View old,ViewGroup group){return build.apply(values.get(pos));}
        });
        return list;
    }
    private void tab(LinearLayout top,String text,boolean selected,Runnable action) {
        LinearLayout tab=in(top,box(false),WRAP,FULL);
        tab.setGravity(Gravity.CENTER_HORIZONTAL);tab.setSelected(selected);
        in(tab,one(text,selected?18:16,selected?s.main():s.sub(),selected),WRAP,43);
        View line=in(tab,new View(this),22,2);
        if(selected)line.setBackground(shape(s.accent(),2));
        clickable(tab,0,6,action);space(top,19);
    }
    void contents(boolean marks) {
        Novel novel=page.novel;
        ArrayList<Integer> values=new ArrayList<>();
        if (marks) values.addAll(page.marks.keySet());
        else for(int i=0;i<novel.chapters.size();i++) values.add(i);
        LinearLayout body=sheetBody();
        LinearLayout nav=in(body,box(true),FULL,47);
        tab(nav,"目录",!marks,()->contents(false));
        tab(nav,"书签",marks,()->contents(true));
        spring(nav);
        TextView locate=in(nav,link(marks?"添加书签":"定位当前",s.accent(),()->{}),WRAP,44);
        closeIcon(nav);space(body,13);
        if (values.isEmpty()) {
            TextView empty=in(body,label("还没有书签\n长按阅读页面即可添加",15,s.sub(),false),FULL,0,1);
            empty.setGravity(CENTER);empty.setLineSpacing(dp(6),1);
            locate.setOnClickListener(v->{toggleMark();contents(true);});
        } else {
            EditText query=null;
            if(!marks) {
                query=in(body,input("搜索 "+values.size()+" 个章节",""),FULL,39);
                query.setImeOptions(EditorInfo.IME_ACTION_DONE);
                space(body,8);
            }
            ListView list=rows(body,values,i->{
                LinearLayout item=box(true);
                if (!marks) {
                    Novel.Chapter ch=novel.chapters.get(i);
                    boolean active=i==page.chapterIndex;
                    LinearLayout group=box(false);
                    int split=ch.title.indexOf(" · 第");
                    if(split>0 && ch.credit>=0) {
                        String volume=ch.title.substring(0,split);
                        if(i==0 || !novel.chapters.get(i-1).title.startsWith(volume+" · ") || values.size()<novel.chapters.size()) {
                            TextView section=in(group,one(volume,13,s.sub(),true),FULL,42);
                            pad(section,0,7,0,0);
                        }
                        in(item,one(ch.title.substring(split+3),15,active?s.accent():s.main(),active),64,49);
                        String sample=novel.snippet(ch.body,40);
                        in(item,one(sample,14,active?s.accent():s.sub(),false),0,FULL,1);
                        item.setContentDescription(ch.title+" "+sample);
                    } else {
                        TextView title=in(item,label(ch.title,15,active?s.accent():s.main(),active),0,WRAP,1);
                        title.setMinHeight(dp(49));title.setMaxLines(3);title.setEllipsize(TextUtils.TruncateAt.END);
                    }
                    if(active) {
                        space(item,12);
                        in(item,one("在读",12,s.accent(),false),WRAP,49);
                    }
                    clickable(item,0,5,()->{page.go(ch.start);closeSheet();});
                    in(group,item,FULL,WRAP);
                    return group;
                } else {
                    clickable(item,0,5,()->{page.go(i);closeSheet();});
                    pad(item,0,11);
                    LinearLayout stack=in(item,box(false),0,WRAP,1);
                    String date=new SimpleDateFormat("MM-dd HH:mm",Locale.CHINA).format(new Date(page.marks.get(i)));
                    in(stack,one(novel.chapters.get(novel.at(i)).title+"  ·  "+date,12,s.accent(),true),FULL,23);
                    TextView sample=in(stack,label(novel.snippet(i,62),14,s.main(),false),FULL,WRAP);
                    sample.setMaxLines(2);sample.setEllipsize(TextUtils.TruncateAt.END);
                    in(item,button(R.drawable.ic_trash,"删除书签",()->{
                        page.marks.remove(i);db.bookmark(page.book,i,null);page.invalidate();contents(true);
                    }),44,44);
                }
                return item;
            });
            if (!marks) {
                TextView empty=in(body,label("没有匹配的章节",15,s.sub(),false),FULL,0,1);
                empty.setGravity(CENTER);
                list.setEmptyView(empty);
                EditText filter=query;
                Runnable reset=()->{
                    filter.setText("");keyboard(null);
                    list.setSelectionFromTop(page.chapterIndex,dp(70));
                };
                locate.setOnClickListener(v->reset.run());
                filter.addTextChangedListener(new Typing(){
                    @Override public void afterTextChanged(Editable e) {
                        String key=e.toString().trim().toLowerCase(Locale.ROOT);
                        values.clear();
                        for(int i=0;i<novel.chapters.size();i++)
                            if (novel.chapters.get(i).title.toLowerCase(Locale.ROOT).contains(key)) values.add(i);
                        ((BaseAdapter)list.getAdapter()).notifyDataSetChanged();list.setSelection(0);
                    }
                });
                list.setSelectionFromTop(page.chapterIndex,dp(70));
            } else {
                locate.setText(page.marked()!=null?"移除当前":"添加书签");
                locate.setOnClickListener(v->{toggleMark();contents(true);});
            }
        }
        showSheet(body,Math.round(usableHeight()*.84f));
    }
    void search(String q) {
        LinearLayout body=panel("全文搜索");
        LinearLayout row=in(body,box(true),FULL,42);
        EditText edit=in(row,input("查找书中内容",q),0,FULL,1);
        edit.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        space(row,8);
        TextView go=in(row,link("搜索",s.accent(),()->{}),48,FULL);
        TextView message=in(body,one("《"+page.book.title+"》",13,s.sub(),false),FULL,44);
        ArrayList<Integer> results=new ArrayList<>();
        PageView target=page;
        Novel novel=target.novel;
        String[] key={q};
        ListView list=rows(body,results,offset->{
            LinearLayout item=box(false);pad(item,0,9);
            String chapter=novel.chapters.get(novel.at(offset)).title;
            in(item,one(chapter,13,s.accent(),true),FULL,24);
            int start=Math.max(0,offset-14);
            String sample=novel.text.substring(start,Math.min(novel.text.length(),offset+key[0].length()+40)).replace('\n',' ');
            SpannableString span=new SpannableString(sample);
            span.setSpan(new BackgroundColorSpan(s.dark?0xff695627:0xffffde96),offset-start,offset-start+key[0].length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            TextView text=in(item,label("",15,s.main(),false),FULL,WRAP);
            text.setText(span);text.setMaxLines(3);text.setLineSpacing(dp(4),1);text.setEllipsize(TextUtils.TruncateAt.END);
            space(item,12);divider(item);
            clickable(item,0,8,()->{
                lastQuery=key[0];
                closeSheet();target.hit=offset;target.hitEnd=offset+lastQuery.length();target.jump(offset);
            });
            return item;
        });
        Runnable run=()->{
            String term=edit.getText().toString().trim();
            if(term.isEmpty()) {notice("请输入关键词");return;}
            keyboard(null);message.setText("查找中…");key[0]=term;
            results.clear();((BaseAdapter)list.getAdapter()).notifyDataSetChanged();
            worker.execute(()->{
                ArrayList<Integer> found=new ArrayList<>();
                int total=0;
                for(int i=0;(i=novel.text.indexOf(term,i))!=-1;i+=term.length()) {
                    total++;
                    if(found.size()<1000) found.add(i);
                }
                int count=total;
                runOnUiThread(()->{
                    if(page!=target || !edit.isAttachedToWindow() || !term.equals(key[0])) return;
                    results.clear();results.addAll(found);
                    message.setText(count==0?"没有匹配的文字":"找到 "+count+" 处"+(count>1000?"，显示前 1000 处":""));
                    ((BaseAdapter)list.getAdapter()).notifyDataSetChanged();list.setSelection(0);
                });
            });
        };
        go.setOnClickListener(v->run.run());
        edit.setOnEditorActionListener((v,id,event)->{run.run();return true;});
        showSheet(body,Math.round(usableHeight()*.83f));
        if(q.isEmpty()) keyboard(edit);else run.run();
    }

    void refreshStyle() {
        s.save();
        readingWindow();page.reflow();page.invalidate();
        if(sheet!=null) backdrop(preview);
    }
    private void adjust(LinearLayout body,String title,int min,int max,int step,IntSupplier get,
                        IntConsumer set,IntFunction<String> format) {
        LinearLayout row=in(body,box(true),FULL,46);
        in(row,one(title,15,s.main(),false),47,FULL);
        SeekBar slider=seek((max-min)/step,(get.getAsInt()-min)/step);
        slider.setContentDescription(title);
        boolean light=title.equals("亮度");
        ImageView less=in(row,button(light?R.drawable.ic_sun:R.drawable.ic_minus,"减小"+title,
                ()->slider.setProgress(Math.max(0,slider.getProgress()-1))),40,44);
        pad(less,light?13:11,10);
        in(row,slider,0,44,1);
        ImageView more=in(row,button(light?R.drawable.ic_sun:R.drawable.ic_plus,"增大"+title,
                ()->slider.setProgress(Math.min(slider.getMax(),slider.getProgress()+1))),40,44);
        pad(more,light?9:11,10);
        TextView value=in(row,one(format.apply(get.getAsInt()),14,s.sub(),false),42,FULL);
        value.setFontFeatureSettings("tnum");value.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        slider.setOnSeekBarChangeListener(new Slider() {
            @Override public void onProgressChanged(SeekBar bar,int progress,boolean user) {
                int x=min+progress*step;
                set.accept(x);value.setText(format.apply(x));
                // Coalesce redraws while dragging. The last value is always persisted.
                s.save();
                if(light) {
                    readingWindow();backdrop(preview);
                } else {
                    page.removeCallbacks(resize);
                    page.postOnAnimation(resize);
                }
            }
        });
    }
    private final Runnable resize=()->{if(page!=null)page.reflow();};
    private ReaderWidgets.Toggle toggle(LinearLayout body,String title,boolean value,Consumer<Boolean> change) {
        boolean half=body.getOrientation()==LinearLayout.HORIZONTAL;
        LinearLayout row=half?in(body,box(true),0,52,1):in(body,box(true),FULL,52);
        in(row,one(title,half?15:16,s.main(),false),0,FULL,1);
        ReaderWidgets.Toggle sw=in(row,new ReaderWidgets.Toggle(this,value,title),44,46);
        sw.setOnCheckedChangeListener((button,b)->{change.accept(b);s.save();});
        clickable(row,0,7,sw::toggle);
        return sw;
    }
    private void papers(LinearLayout body) {
        LinearLayout colors=in(body,box(true),FULL,69);
        ((LinearLayout.LayoutParams)colors.getLayoutParams()).setMargins(-dp(8),0,-dp(8),0);
        for(int i=0;i<Style.BG.length;i++) {
            int index=i;
            LinearLayout item=in(colors,box(false),0,FULL,1);
            ReaderWidgets.Paper chip=in(item,new ReaderWidgets.Paper(this,i),FULL,43);
            boolean active=i==s.theme();
            chip.setSelected(active);
            TextView name=in(item,one(Style.PAPERS[i],12,active?s.main():s.sub(),active),FULL,24);
            name.setGravity(CENTER);
            item.setContentDescription(Style.PAPERS[i]+"背景");
            item.setSelected(active);
            item.setOnClickListener(v->{
                if(index==s.theme())return;
                boolean night=index==5;
                if(!night) s.paper=index;
                s.dark=night;
                refreshStyle();typography();
            });
            chip.setFocusable(false);chip.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        space(body,10);divider(body);
    }
    void typography() {
        LinearLayout body=panel("排版","恢复默认",()->{
            s.reset(false);refreshStyle();typography();notice("已恢复默认排版");
        });
        papers(body);
        navigation(body,"字体",s.faceName(),this::fonts);
        divider(body);space(body,4);
        adjust(body,"字号",13,36,1,()->s.size,x->s.size=x,String::valueOf);
        adjust(body,"行距",120,235,5,()->s.leading,x->s.leading=x,x->String.format(Locale.ROOT,"%.2f",x/100f));
        adjust(body,"段距",0,26,1,()->s.gap,x->s.gap=x,String::valueOf);
        adjust(body,"边距",10,42,1,()->s.margin,x->s.margin=x,String::valueOf);
        space(body,5);divider(body);
        LinearLayout flags=in(body,box(true),FULL,56);
        toggle(flags,"加粗",s.bold,b->{s.bold=b;page.reflow();});
        space(flags,32);
        toggle(flags,"首行缩进",s.indent,b->{s.indent=b;page.reflow();});
        showPreview(body);
    }
    void fonts() {
        LinearLayout body=panel("字体","返回排版",this::typography);
        for(int i=0;i<(s.customName.isEmpty()?2:3);i++) {
            int which=i;
            boolean selected=i==s.font;
            String name=i==2?s.customName:(i==0?"黑体":"宋体");
            LinearLayout row=in(body,box(true),FULL,62);
            in(row,one(name,15,selected?s.accent():s.main(),selected),0,FULL,2);
            TextView sample=in(row,one("山川与长风",19,s.main(),false),0,FULL,3);
            sample.setTypeface(s.face(which));sample.setGravity(CENTER);
            if(selected) {
                ImageView check=in(row,new ImageView(this),32,32);
                check.setImageDrawable(icon(R.drawable.ic_check,20,s.accent()));
                pad(check,6,6,0,6);
            } else space(row,32);
            row.setSelected(selected);
            clickable(row,0,8,()->{s.font=which;refreshStyle();typography();});
            divider(body);
        }
        navigation(body,s.customName.isEmpty()?"导入字体":"更换本地字体","TTF / OTF / TTC",this::chooseFont);
        showPreview(body);
    }
    void options() {
        LinearLayout body=panel("阅读设置");
        adjust(body,"亮度",0,100,1,()->s.brightness,x->s.brightness=x,x->x==0?"系统":x+"%");
        space(body,6);divider(body);space(body,3);
        LinearLayout keys=in(body,box(false),FULL,WRAP);
        LinearLayout direction=box(false);
        toggle(keys,"音量键翻页",s.volume,b->{s.volume=b;direction.setVisibility(b?View.VISIBLE:View.GONE);});
        in(keys,direction,FULL,WRAP);
        direction.setVisibility(s.volume?View.VISIBLE:View.GONE);
        toggle(direction,"上键翻到下一页",s.reverse,b->s.reverse=b);
        toggle(body,"翻页动画",s.slide,b->s.slide=b);
        space(body,3);divider(body);space(body,3);
        toggle(body,"题记分色",s.epigraph,b->{s.epigraph=b;page.reflow();});
        toggle(body,"阅读时保持常亮",s.awake,b->{s.awake=b;readingWindow();backdrop(true);});
        space(body,3);divider(body);space(body,3);
        navigation(body,"我的默认设置","",this::defaults);
        navigation(body,"操作说明","",this::instructions);
        navigation(body,"检查更新","v"+appVersion(),this::checkUpdate);
        showPreview(body);
    }
    private String profileName(ReadingProfile p) {
        String font=p.font==2?p.customName:p.font==1?"宋体":"黑体";
        return font+"  "+p.size+"  ·  "+Style.PAPERS[p.dark?5:p.paper];
    }
    private void summary(LinearLayout body,String name,String detail) {
        LinearLayout row=in(body,box(true),FULL,39);
        in(row,one(name,14,s.sub(),false),66,FULL);
        TextView value=in(row,one(detail,14,s.main(),false),0,FULL,1);
        value.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
    }
    private void defaults() {
        ReadingProfile p=s.preset();
        LinearLayout body=panel("我的默认设置");
        in(body,one(profileName(p),19,s.main(),true),FULL,44);
        summary(body,"排版",String.format(Locale.ROOT,"行距 %.2f    段距 %d    边距 %d",p.leading/100f,p.gap,p.margin));
        summary(body,"正文",(p.bold?"加粗":"常规")+"    "+(p.indent?"首行缩进":"不缩进")+"    "+(p.epigraph?"题记分色":"统一字色"));
        summary(body,"亮度",(p.brightness==0?"跟随系统":p.brightness+"%")+"    "+(p.awake?"保持常亮":"自动息屏"));
        summary(body,"翻页",(p.volume?(p.reverse?"上键下一页":"下键下一页"):"音量键关闭")+"    "+(p.slide?"动画开启":"无动画"));
        space(body,10);divider(body);space(body,9);
        in(body,one("当前设置",13,s.sub(),false),FULL,27);
        in(body,one(profileName(s),16,s.main(),false),FULL,29);
        space(body,14);
        LinearLayout actions=in(body,box(true),FULL,48);
        in(actions,pill("恢复全部默认",false,()->{
            s.reset(true);refreshStyle();closeSheet();notice("已恢复默认设置");
        }),0,FULL,1);space(actions,10);
        in(actions,pill("将当前设为默认",true,()->{
            s.useAsDefault();defaults();notice("默认设置已更新");
        }),0,FULL,1);
        space(body,4);showSheet(body,WRAP);
    }
    void instructions() {
        LinearLayout body=panel("操作说明","返回设置",this::backToSettings);
        String[][] tips={{"翻页","点左右两侧，或上下、左右滑动"},{"菜单","轻点页面中央"},{"书签","长按正文添加或移除书签"},
                {"查词","点放大镜，选择匹配的段落"},{"跳回原处","跳转后点菜单上方的时钟图标"},{"字体","点排版中的字体，可导入本地字体"},
                {"亮度","滑到最左端跟随系统"},{"默认值","在阅读设置中保存你常用的设置"}};
        for(String[] tip:tips) {
            LinearLayout row=in(body,box(true),FULL,WRAP);
            pad(row,0,11);
            in(row,one(tip[0],15,s.main(),true),80,WRAP);
            TextView detail=in(row,label(tip[1],14,s.sub(),false),0,WRAP,1);
            detail.setLineSpacing(dp(3),1);
        }
        space(body,8);showSheet(body,WRAP);
    }
    void backToSettings() { options(); }
    String appVersion() {
        try {
            PackageManager pm=getPackageManager();
            PackageInfo info=Build.VERSION.SDK_INT>=33
                    ? pm.getPackageInfo(getPackageName(),PackageManager.PackageInfoFlags.of(0))
                    : legacyPackageInfo(pm);
            if(info!=null && info.versionName!=null && !info.versionName.isEmpty()) return info.versionName;
        } catch (PackageManager.NameNotFoundException ignored) { }
        return "1.1.1";
    }
    @SuppressWarnings("deprecation")
    private PackageInfo legacyPackageInfo(PackageManager pm) throws PackageManager.NameNotFoundException {
        return pm.getPackageInfo(getPackageName(),0);
    }
    private AlertDialog.Builder dialogBuilder() {
        return new AlertDialog.Builder(this,
                s.dark ? android.R.style.Theme_Material_Dialog_Alert : android.R.style.Theme_Material_Light_Dialog_Alert);
    }
    void checkUpdate() {
        if(checkingUpdate) { notice("正在检查更新…"); return; }
        checkingUpdate=true;
        String current=appVersion();
        notice("正在检查更新…");
        Thread t=new Thread(()->{
            try {
                Updater.Release release=Updater.fetchLatest(current);
                runOnUiThread(()->{
                    checkingUpdate=false;
                    if(isFinishing() || isDestroyed()) return;
                    if(!release.draft && Updater.isNewer(current,release.version)) {
                        StringBuilder msg=new StringBuilder();
                        msg.append("当前版本：v").append(current)
                           .append("\n最新版本：v").append(release.version);
                        String notes=release.briefNotes(600);
                        if(!notes.isEmpty()) msg.append("\n\n").append(notes);
                        dialogBuilder()
                            .setTitle("发现新版本")
                            .setMessage(msg.toString())
                            .setPositiveButton("下载更新",(d,w)->openUrl(release.downloadUrl()))
                            .setNeutralButton("查看发布页",(d,w)->openUrl(release.htmlUrl))
                            .setNegativeButton("稍后",null)
                            .show();
                    } else {
                        dialogBuilder()
                            .setTitle("检查更新")
                            .setMessage("当前已是最新版本 (v"+current+")")
                            .setPositiveButton("确定",null)
                            .show();
                    }
                });
            } catch (Exception ex) {
                runOnUiThread(()->{
                    checkingUpdate=false;
                    if(isFinishing() || isDestroyed()) return;
                    dialogBuilder()
                        .setTitle("检查更新")
                        .setMessage(Updater.describeError(ex))
                        .setPositiveButton("重试",(d,w)->checkUpdate())
                        .setNeutralButton("查看发布页",(d,w)->openUrl(Updater.RELEASES_URL))
                        .setNegativeButton("关闭",null)
                        .show();
                });
            }
        },"update-check");
        t.setDaemon(true);
        t.start();
    }
    void openUrl(String url) {
        String safe=Updater.safeHttpsUrl(url);
        if(safe==null) { notice("链接无效"); return; }
        try { startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(safe))); }
        catch (ActivityNotFoundException ex) { notice("没有可用的浏览器应用"); }
    }
}
