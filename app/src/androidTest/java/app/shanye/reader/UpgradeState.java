package app.shanye.reader;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.TreeMap;

/** Runs against either release without invoking the reader or its preference migration. */
public class UpgradeState extends Instrumentation {
    protected boolean snapshot;
    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        snapshot=args!=null && "state".equals(args.getString("mode"));
        start();
    }

    private static String digest(SQLiteDatabase db,String sql) throws Exception {
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(Cursor c=db.rawQuery(sql,null)) {
            while(c.moveToNext()) {
                for(int j=0;j<c.getColumnCount();j++) {
                    md.update(c.getString(j).getBytes(StandardCharsets.UTF_8));
                    md.update((byte)0);
                }
            }
        }
        StringBuilder out=new StringBuilder();
        for(byte b:md.digest()) out.append(String.format(Locale.US,"%02x",b&255));
        return out.toString();
    }

    @Override public void onStart() {
        Bundle response=new Bundle();
        Context context=getTargetContext();
        try(SQLiteDatabase db=SQLiteDatabase.openDatabase(context.getDatabasePath("shelf.db").getAbsolutePath(),
                    null,SQLiteDatabase.OPEN_READONLY)) {
            JSONObject state=new JSONObject();
            for (String file:new String[]{"reading","reading_defaults"}) {
                state.put(file,new JSONObject(new TreeMap<>(context.getSharedPreferences(file,Context.MODE_PRIVATE).getAll())));
            }
            try(Cursor c=db.rawQuery("SELECT chapter,position,size,parts,done, title='沙丘' FROM books ORDER BY last_read DESC,rowid DESC",null)) {
                state.put("books",c.getCount());
                if(c.moveToFirst()) {
                    state.put("chapter",c.getString(0));state.put("position",c.getInt(1));
                    state.put("size",c.getInt(2));state.put("chapters",c.getInt(3));
                    state.put("done",c.getInt(4));state.put("dune",c.getInt(5)==1);
                }
            }
            try(Cursor c=db.rawQuery("SELECT COUNT(*) FROM marks",null)) {
                c.moveToFirst();state.put("marks",c.getInt(0));
            }
            state.put("shelf",digest(db,"SELECT id,position,size,chapter,done,parts FROM books ORDER BY id"));
            state.put("bookmarks",digest(db,"SELECT book,pos,created FROM marks ORDER BY book,pos"));
            response.putString("state",state.toString());
            finish(Activity.RESULT_OK,response);
        } catch (Exception ex) {
            response.putString("failure",ex.toString());finish(Activity.RESULT_CANCELED,response);
        }
    }
}
