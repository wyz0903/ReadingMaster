package app.shanye.reader;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import android.window.OnBackInvokedDispatcher;
import java.io.*;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

public final class MainActivity extends Controls {
    private static final int IMPORT=10,FONT=11;
    private int encoding;
    private boolean busy;
    private String pending;
    private LinearLayout shelf;
    private ListView scroll;
    private ArrayList<Library.Book> books;
    private boolean searching;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        db=new Library(this);
        sort=Math.max(0,Math.min(ORDERS.length-1,s.store.getInt("shelfOrder",0)));
        if(Build.VERSION.SDK_INT>=33)
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
        if (state!=null) encoding=state.getInt("encoding",0);
        String restored=state==null?null:state.getString("open");
        home();
        if (restored!=null) open(restored);
        else if (state==null) accept(getIntent());
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("encoding",encoding);
        state.putString("open",page==null?pending:page.book.id);
    }
    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent);setIntent(intent);accept(intent); }
    private void accept(Intent intent) {
        if(intent==null || busy) return;
        Uri uri=null;
        if(Intent.ACTION_VIEW.equals(intent.getAction())) uri=intent.getData();
        if(Intent.ACTION_SEND.equals(intent.getAction())) {
            Object stream=intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if(stream instanceof Uri) uri=(Uri)stream;
        }
        if (uri!=null && "content".equals(uri.getScheme())) {
            encoding=0;add(Collections.singleton(uri));
        }
    }
    @Override protected void onDestroy() {
        flushProgress();replaceSheet();
        worker.execute(db::close);
        super.onDestroy();
    }
    // API 33+ calls the OnBackInvokedDispatcher registered in onCreate.
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Override public void onBackPressed() { back(); }
    private void back() {
        if(busy) return;
        if(sheet!=null) closeSheet();
        else if(menuLayer!=null) hideMenu();
        else if(page!=null || searching) home();
        else moveTaskToBack(true);
    }
    private <T> void work(String message, Callable<T> job,Consumer<T> complete) {
        if(busy) return;
        closeSheet();hideMenu();busy=true;
        FrameLayout overlay=frame(root,new FrameLayout(this),FULL,FULL,CENTER);
        overlay.setBackgroundColor(0x6013211e);overlay.setClickable(true);
        overlay.setAlpha(0);
        overlay.postDelayed(()->{if(overlay.getParent()==root)overlay.animate().alpha(1f).setDuration(110).start();},140);
        LinearLayout card=frame(overlay,box(true),WRAP,72,CENTER);
        card.setBackground(shape(s.panel(),18));pad(card,22,10);
        in(card,new ProgressBar(this),26,26);space(card,14);
        in(card,one(message,15,s.main(),true),WRAP,FULL);
        worker.execute(()->{
            try {
                T result=job.call();
                runOnUiThread(()->{
                    busy=false;pending=null;
                    if(isDestroyed()) return;
                    root.removeView(overlay);
                    complete.accept(result);
                });
            } catch (Exception | OutOfMemoryError ex) {
                runOnUiThread(()->{
                    busy=false;pending=null;
                    if(isDestroyed()) return;
                    root.removeView(overlay);
                    String reason=ex instanceof IOException ? ex.getMessage() :
                            (ex instanceof OutOfMemoryError?"文件过大，请分卷后导入":"读取失败，请检查文件及访问权限");
                    notice(reason==null?"无法读取此文件":reason);
                });
            }
        });
    }
    private void open(String id) {
        pending=id;
        work("正在打开书籍",()->db.withBookmarks(db.load(id)),this::read);
    }
    private void add(Collection<Uri> uris) {
        if(uris.isEmpty() || busy) return;
        flushProgress();
        int choice=encoding;
        if(uris.size()==1) {
            Uri uri=uris.iterator().next();
            work("正在识别章节",()->db.withBookmarks(db.add(uri,choice,false)),this::read);
            return;
        }
        work("正在导入 "+uris.size()+" 本书",()->{
            int imported=0,duplicates=0,failed=0;
            for(Uri file:uris) {
                try {
                    if(db.add(file,choice,true).duplicate) duplicates++;
                    else imported++;
                } catch(Exception ex) { failed++; }
            }
            return "新增 "+imported+" 本"+(duplicates>0?"，重复 "+duplicates+" 本":"")+
                (failed>0?"，失败 "+failed+" 本，单独导入可查看原因":"");
        },summary->{stateFilter=0;home();notice(summary);});
    }
    private void picker(boolean font,int enc) {
        closeSheet();encoding=enc;
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        if(!font) intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true).putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"text/plain","text/*","application/octet-stream"});
        try {startActivityForResult(intent,font?FONT:IMPORT);}
        catch(ActivityNotFoundException e) {notice("没有可用的系统文件选择器");}
    }
    @Override void chooseFont() { picker(true,0); }
    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if(result!=RESULT_OK || data==null) return;
        Uri uri=data.getData();
        if(code==IMPORT) {
            LinkedHashSet<Uri> files=new LinkedHashSet<>();
            if(uri!=null)files.add(uri);
            ClipData clips=data.getClipData();
            if(clips!=null)for(int i=0;i<clips.getItemCount();i++)files.add(clips.getItemAt(i).getUri());
            files.remove(null);
            add(files);
        }
        if(code==FONT && uri!=null) {
            work("正在载入字体",()->{
                String name=db.name(uri,"自定义.ttf");
                if(!name.toLowerCase(Locale.ROOT).matches(".*\\.(ttf|otf|ttc)$"))
                    throw new IOException("请选择 TTF、OTF 或 TTC 字体文件");
                File tmp=File.createTempFile("font","tmp",getFilesDir());
                try {
                    db.copyFont(uri,tmp);
                    Typeface typeface=new Typeface.Builder(tmp).build();
                    if (typeface==null) throw new IOException("字体文件无效");
                    if(!tmp.renameTo(s.fontDestination())) throw new IOException("保存字体失败");
                    return new AbstractMap.SimpleEntry<>(typeface,name.substring(0,name.lastIndexOf('.')));
                } finally { if (tmp.exists()) tmp.delete(); }
            },entry->{
                s.setFont(entry.getKey(),entry.getValue());s.save();
                if (page!=null) {refreshStyle();typography();}
                notice("已应用自定义字体");
            });
        }
    }
    private void importOptions() { importOptions(0); }
    private void importOptions(int selected) {
        LinearLayout body=panel("导入 TXT");
        String name=selected==0?"自动识别":Novel.ENCODINGS[selected];
        navigation(body,"文本编码",name,()->encodingChooser(selected));
        divider(body);
        TextView hint=in(body,label("可一次选择多个 TXT，重复内容会自动跳过。遇到乱码时可指定编码。",14,s.sub(),false),FULL,WRAP);
        hint.setLineSpacing(dp(4),1);pad(hint,0,14,0,22);
        in(body,pill("选择文件",true,()->picker(false,selected)),FULL,48);
        space(body,5);
        showSheet(body,WRAP);
    }
    private void encodingChooser(int selected) {
        LinearLayout body=panel("文本编码","返回导入",()->importOptions(selected));
        for(int i=0;i<Novel.ENCODINGS.length;i++) {
            int choice=i;
            String name=i==0?"自动识别":i==2?"GB18030 / GBK":Novel.ENCODINGS[i];
            TextView option=in(body,one(name,16,choice==selected?s.accent():s.main(),false),FULL,50);
            if(choice==selected) option.setCompoundDrawables(null,null,icon(R.drawable.ic_check,18,s.accent()),null);
            clickable(option,0,6,()->importOptions(choice));
        }
        showSheet(body,WRAP);
    }

    @Override void home() {
        clearViews();chrome(false,s.base());searching=false;
        LinearLayout base=frame(root,box(false),FULL,FULL,CENTER);
        base.setBackgroundColor(s.base());
        LinearLayout header=in(base,box(true),FULL,65);pad(header,19,0,8,0);
        TextView brand=in(header,one(getString(R.string.app_name),21,s.main(),true),0,FULL,1);
        brand.setLetterSpacing(-.026f);
        brand.setAutoSizeTextTypeUniformWithConfiguration(15,21,1,android.util.TypedValue.COMPLEX_UNIT_DIP);
        in(header,button(R.drawable.ic_search,"搜索书架",()->filter(header)),44,44);
        in(header,button(s.dark?R.drawable.ic_sun:R.drawable.ic_moon,s.dark?"日间模式":"夜间模式",()->{
            s.dark=!s.dark;s.save();home();
        }),44,44);
        in(header,button(R.drawable.ic_tune,"设置与更新",this::shelfOptions),44,44);
        in(header,button(R.drawable.ic_plus,"导入 TXT",this::importOptions),44,44);
        scroll=in(base,new ListView(this),FULL,0,1);
        scroll.setDivider(null);
        scroll.setSelector(new ColorDrawable(Color.TRANSPARENT));
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);pad(scroll,0,0,0,36);
        shelf=box(false);pad(shelf,18,6,18,0);
        scroll.addHeaderView(shelf,null,false);
        books=null;query="";
        loadShelf();
    }
    private void loadShelf() {
        ListView target=scroll;
        target.postDelayed(()->{
            if(!isDestroyed() && scroll==target && books==null && shelf.getChildCount()==0) {
                in(shelf,one("正在读取书架…",14,s.sub(),false),FULL,68);scroll.setAdapter(null);
            }
        },180);
        worker.execute(()->{
            try {
                ArrayList<Library.Book> data=db.list();
                runOnUiThread(()->{
                    if(!isDestroyed() && scroll==target) {books=data;populate(query);}
                });
            } catch(android.database.SQLException e) {
                runOnUiThread(()->{
                    if(!isDestroyed() && scroll==target) {
                        shelf.removeAllViews();
                        in(shelf,pill("书架读取失败，点此重试",false,this::home),FULL,50);
                        scroll.setAdapter(null);
                    }
                });
            }
        });
    }
    @Override void read(Library.Loaded loaded) {
        db.remember(loaded);
        super.read(loaded);
        books=null;scroll=null;shelf=null;
    }
    private void filter(LinearLayout header) {
        searching=true;header.removeAllViews();pad(header,8,0,16,0);
        in(header,button(R.drawable.ic_back,"关闭搜索",()->{keyboard(null);home();}),44,44);
        EditText edit=input("搜索书名或作者","");
        edit.setBackground(shape(s.panel(),14));in(header,edit,0,47,1);
        edit.addTextChangedListener(new Typing(){
            @Override public void afterTextChanged(Editable text) {populate(text.toString().trim());}
        });
        populate("");keyboard(edit);
    }
    private static final String[] STATES={"全部","未读","在读","已读完"},ORDERS={"最近阅读","书名","阅读进度"};
    private int stateFilter,sort;
    private String query="";
    private void sortOptions() {
        LinearLayout body=panel("排列顺序");
        for(int i=0;i<ORDERS.length;i++) {
            int index=i;
            TextView option=in(body,one(ORDERS[i],16,i==sort?s.accent():s.main(),false),FULL,49);
            if(i==sort)option.setCompoundDrawables(null,null,icon(R.drawable.ic_check,18,s.accent()),null);
            clickable(option,0,6,()->{
                sort=index;s.store.edit().putInt("shelfOrder",sort).apply();closeSheet();populate(query);
            });
        }
        showSheet(body,WRAP);
    }
    private static String fold(String value) {
        return java.text.Normalizer.normalize(value,java.text.Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
    }
    private void populate(String key) {
        query=key;
        if(books==null)return;
        shelf.removeAllViews();
        String[] terms=fold(key).trim().split("\\s+");
        ArrayList<Library.Book> matches=new ArrayList<>(books.size());
        booksLoop: for(Library.Book b:books) {
            if(stateFilter!=0 && stateFilter!=(b.done?3:b.position==0?1:2))continue;
            if(!key.isEmpty()) {
                if(b.searchKey==null)b.searchKey=fold(b.title+" "+b.author);
                for(String term:terms)if(!b.searchKey.contains(term))continue booksLoop;
            }
            matches.add(b);
        }
        if(sort==1) {
            java.text.Collator collator=java.text.Collator.getInstance(Locale.CHINA);
            matches.sort((l,r)->collator.compare(l.title,r.title));
        } else if(sort==2) matches.sort((l,r)->Integer.compare(r.permille(),l.permille()));
        if(books.isEmpty()&&!searching) {empty();scroll.setAdapter(null);return;}
        if(!searching && stateFilter==0) {recent(books.get(0));space(shelf,13);}
        LinearLayout filters=in(shelf,box(true),FULL,44);
        for(int i=0;i<STATES.length;i++){
            int index=i;
            TextView tab=in(filters,one(STATES[i],15,i==stateFilter?s.onAccent():s.sub(),i==stateFilter),0,FULL,1);
            tab.setGravity(CENTER);
            tab.setSelected(i==stateFilter);
            clickable(tab,i==stateFilter?Style.AMBER:0,9,()->{
                if(stateFilter!=index) {stateFilter=index;populate(query);}
            });
        }
        LinearLayout caption=in(shelf,box(true),FULL,46);
        String label=searching?"搜索结果":"书架";
        in(caption,one(label,18,s.main(),true),WRAP,FULL);
        space(caption,8);
        in(caption,one(matches.size()+" 本",13,s.sub(),false),0,FULL,1);
        TextView order=in(caption,link(ORDERS[sort],stateFilter>0?s.accent():s.sub(),this::sortOptions),WRAP,44);
        order.setCompoundDrawables(null,null,icon(R.drawable.ic_down,14,s.sub()),null);
        order.setCompoundDrawablePadding(dp(4));
        order.setContentDescription("排列顺序，"+ORDERS[sort]);
        in(caption,button(s.grid?R.drawable.ic_list:R.drawable.ic_grid,s.grid?"列表视图":"网格视图",()->{
            s.grid=!s.grid;s.save();populate(key);
        }),44,44);
        space(shelf,9);
        if(matches.isEmpty()) {
            TextView no=in(shelf,label(searching?"没有找到相关书籍":"此分类下暂无书籍",15,s.sub(),false),FULL,92);
            no.setGravity(CENTER);
            if(stateFilter>0)in(shelf,pill("查看全部",false,()->{stateFilter=0;populate(key);}),FULL,46);
        }
        int usable=root.getWidth()>0?root.getWidth()-root.getPaddingLeft()-root.getPaddingRight():
            getResources().getDisplayMetrics().widthPixels;
        int available=(int)(usable/density)-36;
        boolean grid=s.grid;
        int cols=grid?Math.max(2,Math.min(7,(available+16)/109)):1;
        int height=Math.round((available-(cols-1)*16)*1.44f/cols);
        int total=matches.size()+(grid&&!searching&&stateFilter==0?1:0);
        scroll.setAdapter(new BaseAdapter() {
            @Override public int getCount(){return (total+cols-1)/cols;}
            @Override public Object getItem(int index){return index;}
            @Override public long getItemId(int index){return index;}
            @Override public View getView(int index,View recycled,ViewGroup parent) {
                LinearLayout holder=recycled instanceof LinearLayout l?l:box(grid);
                holder.removeAllViews();pad(holder,18,0);
                if(grid) tiles(holder,matches,index*cols,cols,total,height);
                else row(holder,matches.get(index));
                return holder;
            }
        });
    }
    private void empty() {
        space(shelf,32);
        FrameLayout hero=in(shelf,new FrameLayout(this),FULL,188);
        rounded(hero,22);
        frame(hero,new Artwork(this,null),FULL,FULL,CENTER);
        LinearLayout words=frame(hero,box(false),FULL,FULL,CENTER);pad(words,24,25);
        in(words,one("本地书架",23,0xfffcf8e8,true),FULL,42);
        in(words,one("随时接着读",15,0xffffedcc,false),FULL,30);
        space(shelf,38);
        TextView txt=in(shelf,label("书架还是空的",19,s.main(),true),FULL,39);txt.setGravity(CENTER);
        TextView sub=in(shelf,label("导入本地 TXT，随时接着读",14,s.sub(),false),FULL,30);sub.setGravity(CENTER);
        space(shelf,23);
        TextView action=in(shelf,pill("导入第一本书",true,this::importOptions),200,50);
        ((LinearLayout.LayoutParams)action.getLayoutParams()).gravity=CENTER;
    }
    void rounded(View view,int radius) {
        view.setBackground(shape(s.line(),radius));view.setClipToOutline(true);
    }
    private Artwork cover(Library.Book book) {
        Artwork a=new Artwork(this,book);
        rounded(a,5);a.setElevation(dp(3));return a;
    }
    private void recent(Library.Book b) {
        LinearLayout row=in(shelf,box(true),FULL,173);pad(row,14,12);
        clickable(row,s.tint(),18,()->open(b.id));
        row.setOnLongClickListener(v->{details(b);return true;});
        in(row,cover(b),98,143);space(row,16);
        LinearLayout text=in(row,box(false),0,144,1);
        in(text,one(b.lastRead==0 && b.position==0?"新加入":"最近阅读",12,s.accent(),true),FULL,20);
        space(text,4);
        TextView title=in(text,one(b.title,21,s.main(),true),FULL,32);
        title.setTypeface(s.serif,Typeface.BOLD);
        in(text,one(b.author.isEmpty()?b.count():b.author,13,s.sub(),false),FULL,24);
        spring(text);
        in(text,one(b.chapter,13,s.sub(),false),FULL,25);
        LinearLayout track=in(text,box(true),FULL,38);
        TextView resume=in(track,one(b.position==0?"开始阅读":"继续阅读",14,s.accent(),true),WRAP,FULL);
        resume.setCompoundDrawables(null,null,icon(R.drawable.ic_right,15,s.accent()),null);
        resume.setCompoundDrawablePadding(dp(2));spring(track);
        in(track,one(b.percent(),13,s.sub(),false),WRAP,FULL);
        LinearLayout bar=in(text,box(true),FULL,2);
        bar.setBackground(shape(s.track(),1));
        int filled=Math.max(7,b.permille());
        View progress=in(bar,new View(this),0,FULL,filled);
        progress.setBackground(shape(Style.AMBER,1));
        in(bar,new Space(this),0,FULL,1000-filled);
        space(text,4);
    }

    private void tiles(LinearLayout row,List<Library.Book> matches,int start,int cols,int total,int height) {
        row.setGravity(Gravity.TOP);
        for(int i=start;i<start+cols;i++) {
            if(i>start)space(row,16);
            if(i>=total) {spring(row);continue;}
            if(i==matches.size()) {
                ImageView tile=in(row,button(R.drawable.ic_add,"导入本地书",this::importOptions),0,height,1);
                tile.setScaleType(ImageView.ScaleType.CENTER);
                tile.setImageDrawable(icon(R.drawable.ic_add,27,s.faint()));
                clickable(tile,s.line(),7,this::importOptions);continue;
            }
            Library.Book book=matches.get(i);
            LinearLayout tile=in(row,box(false),0,WRAP,1);
            clickable(tile,0,8,()->open(book.id));
            tile.setOnLongClickListener(v->{details(book);return true;});
            in(tile,cover(book),FULL,height);
            space(tile,9);
            in(tile,one(book.title,15,s.main(),true),FULL,23);
            LinearLayout line=in(tile,box(true),FULL,34);
            in(line,one(book.done?"已读完":book.percent(),12,s.sub(),false),0,FULL,1);
            ImageView more=in(line,button(R.drawable.ic_more,book.title+" 管理",()->details(book)),34,34);
            pad(more,7,7);
            space(tile,12);
        }
    }
    private void row(LinearLayout holder,Library.Book book) {
        LinearLayout line=in(holder,box(true),FULL,110);
        clickable(line,0,12,()->open(book.id));
        line.setOnLongClickListener(v->{details(book);return true;});
        in(line,cover(book),61,89);space(line,16);
        LinearLayout text=in(line,box(false),0,WRAP,1);
        in(text,one(book.title,17,s.main(),true),FULL,30);
        in(text,one((book.author.isEmpty()?"":book.author+"  ·  ")+book.count(),13,s.sub(),false),FULL,25);
        in(text,one(book.percent()+(book.chapter.isEmpty()?"":"  ·  "+book.chapter),13,s.accent(),false),FULL,25);
        in(line,button(R.drawable.ic_more,"管理 "+book.title,()->details(book)),44,44);
        divider(holder);
    }
    private void details(Library.Book b) {
        LinearLayout body=panel("书籍信息");
        LinearLayout row=in(body,box(true),FULL,119);
        in(row,cover(b),71,104);space(row,16);
        LinearLayout words=in(row,box(false),0,WRAP,1);
        in(words,one(b.title,19,s.main(),true),FULL,33);
        in(words,one(b.author.isEmpty()?"作者未标注":b.author,14,s.sub(),false),FULL,25);
        in(words,one(b.count()+"  ·  "+b.parts+" 个章节  ·  "+b.encoding,13,s.sub(),false),FULL,27);
        in(words,one("已读 "+b.percent()+"  ·  "+b.chapter,13,s.accent(),false),FULL,24);
        space(body,12);
        in(body,pill("继续阅读",true,()->open(b.id)),FULL,49);
        space(body,9);
        TextView edit=in(body,one("编辑书名与作者",15,s.main(),false),FULL,52);
        clickable(edit,0,8,()->{
            LinearLayout form=panel("编辑信息");
            EditText name=in(form,input("书名",b.title),FULL,51);space(form,12);
            EditText author=in(form,input("作者",b.author),FULL,51);space(form,18);
            in(form,pill("保存",true,()->{
                String title=name.getText().toString().trim();
                if(title.isEmpty()) {notice("书名不能为空");return;}
                try {db.rename(b,title,author.getText().toString().trim());home();}
                catch(android.database.SQLException e) {notice("无法保存，请检查存储空间");}
            }),FULL,49);showSheet(form,WRAP);
        });
        divider(body);
        TextView remove=in(body,one("从书架移除",15,s.warn(),false),FULL,52);
        clickable(remove,0,8,()->{
            LinearLayout confirm=panel("移除《"+b.title+"》？");
            TextView message=in(confirm,label("将删除应用中的副本、阅读进度和书签。手机中的原始 TXT 会保留。",15,s.sub(),false),FULL,WRAP);
            message.setLineSpacing(dp(5),1);space(confirm,20);
            LinearLayout actions=in(confirm,box(true),FULL,50);
            in(actions,pill("取消",false,this::closeSheet),0,FULL,1);space(actions,10);
            TextView yes=in(actions,pill("确认移除",true,()->{}),0,FULL,1);
            clickable(yes,s.warn(),13,()->{
                try {db.remove(b);home();}
                catch(android.database.SQLException e) {notice("无法移除，请稍后重试");}
            });yes.setTextColor(Color.WHITE);
            showSheet(confirm,WRAP);
        });
        showSheet(body,WRAP);
    }
    private void shelfOptions() {
        LinearLayout body=panel("设置");
        navigation(body,"检查更新","v"+appVersion(),this::checkUpdate);
        navigation(body,"操作说明","",this::instructions);
        space(body,4);divider(body);
        TextView hint=in(body,label("ReadingMaster v"+appVersion()+" · 阅读全程离线，仅在手动检查更新时连接 GitHub。",13,s.sub(),false),FULL,WRAP);
        hint.setLineSpacing(dp(4),1);pad(hint,0,14,0,8);
        showSheet(body,WRAP);
    }
    @Override void backToSettings() {
        if(page==null) shelfOptions();
        else options();
    }
}
