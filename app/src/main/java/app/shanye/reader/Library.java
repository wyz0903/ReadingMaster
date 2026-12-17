package app.shanye.reader;

import android.content.*;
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
        String id,title,author,encoding,chapter;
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
    byte[] bytes(Uri uri, int limit) throws IOException {
        if (uri == null || !ContentResolver.SCHEME_CONTENT.equals(uri.getScheme()))
            throw new IOException("请通过系统文件选择器打开文件");
        try (InputStream input = app.getContentResolver().openInputStream(uri);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (input == null) throw new IOException("无法读取文件");
            byte[] buf = new byte[32768];
            int n;
            while ((n = input.read(buf)) != -1) {
                if (out.size()+n > limit) throw new IOException("单个文件不能超过 "+limit/1024/1024+" MB");
                out.write(buf,0,n);
            }
            return out.toByteArray();
        }
    }
    Loaded add(Uri uri, int encoding) throws Exception {
        String name = name(uri,"未命名.txt");
        Novel.Decoded d = Novel.decode(bytes(uri,Novel.LIMIT),encoding);
        Novel novel = Novel.read(d.text,name);
        byte[] body = novel.text.getBytes(StandardCharsets.UTF_8);
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(body);
        StringBuilder hex = new StringBuilder();
        for(byte x: hash) hex.append(String.format(Locale.US,"%02x",x & 255));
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
        values.put("chapter",novel.chapters.get(0).title); values.put("last_read",System.currentTimeMillis());
        getWritableDatabase().insertOrThrow("books",null,values);
        return new Loaded(get(id),novel,false);
    }
    Loaded load(String id) throws IOException {
        Book book = get(id);
        if (book == null) throw new IOException("书籍不存在");
        Novel n = new Novel(new String(Files.readAllBytes(new File(dir,book.id).toPath()), StandardCharsets.UTF_8));
        return new Loaded(book,n,false);
    }
    void remove(Book b) {
        getWritableDatabase().delete("books","id=?",new String[]{b.id});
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
