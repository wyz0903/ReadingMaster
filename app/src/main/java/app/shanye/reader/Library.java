package app.shanye.reader;

import android.content.*;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.database.sqlite.*;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.*;

final class Library extends SQLiteOpenHelper {
    private static final String COLUMNS = "id,title,author,encoding,chars,parts,size,position,done,chapter,last_read";
    final Context app;
    final File dir;
    static final class Book {
        String id,title,author,encoding,chapter,searchKey;
        int chars,parts,size,position;
        long lastRead;
        boolean done;
        Book(Cursor c) {
            id = c.getString(0); title = c.getString(1); author = c.getString(2);
            encoding = c.getString(3); chars = c.getInt(4); parts = c.getInt(5);
            size = c.getInt(6); position = c.getInt(7); done = c.getInt(8) == 1;
            chapter = c.getString(9); lastRead = c.getLong(10);
        }
        int permille() {
            return done ? 1000 : (int)Math.min(999,1000L*position/Math.max(1,size));
        }
        String percent() { return format(permille()); }
        static String format(int x) { return x/10 + (x%10==0 ? "" : "."+(x%10)) + "%"; }
        String count() {
            return chars<10000 ? chars+" 字" : String.format(Locale.CHINA,"%.1f 万字",chars/10000f);
        }
    }
    static final class Loaded {
        final Book book;
        final Novel novel;
        final boolean duplicate;
        TreeMap<Integer,Long> bookmarks;
        Loaded(Book b, Novel n, boolean d) { book = b; novel = n; duplicate = d; }
    }
    Library(Context context) {
        super(context.getApplicationContext(), "shelf.db", null, 1);
        app = context.getApplicationContext();
        dir = app.getDir("books", Context.MODE_PRIVATE);
        setWriteAheadLoggingEnabled(true);
    }
    @Override public void onConfigure(SQLiteDatabase db) { db.setForeignKeyConstraintsEnabled(true); }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE books(id TEXT PRIMARY KEY,title TEXT,author TEXT,encoding TEXT,chars INTEGER,parts INTEGER,size INTEGER,position INTEGER DEFAULT 0,done INTEGER DEFAULT 0,chapter TEXT,last_read INTEGER)");
        db.execSQL("CREATE TABLE marks(book TEXT REFERENCES books(id) ON DELETE CASCADE,pos INTEGER,created INTEGER,PRIMARY KEY(book,pos))");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int from, int to) { }
    ArrayList<Book> list() {
        ArrayList<Book> list = new ArrayList<>();
        try(Cursor c = getReadableDatabase().rawQuery("SELECT "+COLUMNS+" FROM books ORDER BY last_read DESC,rowid DESC",null)) {
            while(c.moveToNext()) list.add(new Book(c));
        }
        return list;
    }
    Book get(String id) {
        try(Cursor c = getReadableDatabase().rawQuery("SELECT "+COLUMNS+" FROM books WHERE id=?",new String[]{id})) {
            return c.moveToNext() ? new Book(c) : null;
        }
    }
    String name(Uri uri, String fallback) {
        try(Cursor c = app.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) return c.getString(0);
        } catch (RuntimeException ignored) { }
        return fallback;
    }
    private AssetFileDescriptor source(Uri uri, int limit) throws IOException {
        if (uri == null || !ContentResolver.SCHEME_CONTENT.equals(uri.getScheme()))
            throw new IOException("请通过系统文件选择器打开文件");
        AssetFileDescriptor fd=app.getContentResolver().openAssetFileDescriptor(uri,"r");
        if(fd==null) throw new IOException("无法读取文件");
        if(fd.getLength()>limit) {
            fd.close();throw tooLarge(limit);
        }
        return fd;
    }
    private static IOException tooLarge(int limit) {
        return new IOException("单个文件不能超过 "+limit/1024/1024+" MiB");
    }
    private static void copy(InputStream input, OutputStream out, int limit) throws IOException {
        byte[] buf=new byte[32768];
        int n,total=0;
        while((n=input.read(buf))!=-1) {
            if((total+=n)>limit)throw tooLarge(limit);
            out.write(buf,0,n);
        }
    }
    void copyFont(Uri uri, File target) throws IOException {
        int limit=48*1024*1024;
        try(AssetFileDescriptor fd=source(uri,limit);InputStream in=fd.createInputStream();
            OutputStream out=new FileOutputStream(target)) {copy(in,out,limit);}
    }
    private byte[] bytes(Uri uri) throws IOException {
        try(AssetFileDescriptor fd=source(uri,Novel.LIMIT);InputStream input=fd.createInputStream()) {
            long length=fd.getLength();
            if(length>0 && length<=Novel.LIMIT) {
                byte[] data=new byte[(int)length];
                new DataInputStream(input).readFully(data);
                if(input.read()!=-1)throw new IOException("文件已变动，请重新选择");
                return data;
            }
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            copy(input,out,Novel.LIMIT);
            return out.toByteArray();
        }
    }
    Loaded add(Uri uri, int encoding, boolean batch) throws Exception {
        String name = name(uri,"未命名.txt");
        Novel.Decoded d = Novel.decode(bytes(uri),encoding);
        Novel novel = Novel.read(d.text,name);
        byte[] body = novel.text.getBytes(StandardCharsets.UTF_8);
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(body);
        StringBuilder hex = new StringBuilder(hash.length*2);
        for(byte x: hash) hex.append(Character.forDigit((x&255)>>>4,16)).append(Character.forDigit(x&15,16));
        String id = hex.toString();
        Book previous = get(id);
        File file = new File(dir,id);
        if (previous == null || !file.isFile()) {
            File temp = File.createTempFile("import",".tmp",dir);
            try {
                Files.write(temp.toPath(),body);
                if (!temp.renameTo(file)) throw new IOException("保存失败，请检查可用空间");
            } finally { if (temp.exists()) temp.delete(); }
        }
        if (previous != null) return new Loaded(previous,novel,true);
        ContentValues values = new ContentValues();
        values.put("id",id); values.put("title",novel.title); values.put("author",novel.author);
        values.put("encoding",d.encoding); values.put("chars",novel.characters);
        values.put("parts",novel.chapters.size()); values.put("size",novel.text.length());
        values.put("chapter",novel.chapters.get(0).title); values.put("last_read",batch?0:System.currentTimeMillis());
        getWritableDatabase().insertOrThrow("books",null,values);
        return new Loaded(get(id),novel,false);
    }
    Loaded withBookmarks(Loaded loaded) {
        loaded.bookmarks=marks(loaded.book);
        return loaded;
    }
    private String cachedId;
    private java.lang.ref.WeakReference<Novel> cached=new java.lang.ref.WeakReference<>(null);
    void remember(Loaded loaded) {
        cachedId=loaded.book.id;
        cached=new java.lang.ref.WeakReference<>(loaded.novel);
    }
    Loaded load(String id) throws IOException {
        Book book = get(id);
        if (book == null) throw new IOException("书籍不存在");
        File file=new File(dir,book.id);
        if(!file.isFile()) throw new IOException("书籍副本缺失，请从原文件重新导入");
        Novel n=id.equals(cachedId)?cached.get():null;
        if(n==null) n=new Novel(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
        return new Loaded(book,n,false);
    }
    void remove(Book b) {
        getWritableDatabase().delete("books","id=?",new String[]{b.id});
        if(b.id.equals(cachedId))cached.clear();
        new File(dir,b.id).delete();
    }
    void rename(Book b, String title, String author) {
        getWritableDatabase().execSQL("UPDATE books SET title=?,author=? WHERE id=?",new Object[]{title,author,b.id});
    }
    void save(Book b) {
        b.lastRead = System.currentTimeMillis();
        getWritableDatabase().execSQL("UPDATE books SET position=?,done=?,chapter=?,last_read=? WHERE id=?",
                new Object[]{b.position,b.done?1:0,b.chapter,b.lastRead,b.id});
    }
    TreeMap<Integer,Long> marks(Book book) {
        TreeMap<Integer,Long> marks = new TreeMap<>();
        try(Cursor c = getReadableDatabase().rawQuery("SELECT pos,created FROM marks WHERE book=?",new String[]{book.id})) {
            while (c.moveToNext()) marks.put(c.getInt(0),c.getLong(1));
        }
        return marks;
    }
    void bookmark(Book b, int pos, Long stamp) {
        if (stamp == null) getWritableDatabase().execSQL("DELETE FROM marks WHERE book=? AND pos=?",new Object[]{b.id,pos});
        else getWritableDatabase().execSQL("INSERT OR REPLACE INTO marks VALUES(?,?,?)",new Object[]{b.id,pos,stamp});
    }
}
