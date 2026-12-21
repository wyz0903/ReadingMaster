package app.shanye.reader;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.util.TypedValue;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;

abstract class Ui extends Activity {
    static final int FULL=-1, WRAP=-2, CENTER=Gravity.CENTER, START=Gravity.START|Gravity.CENTER_VERTICAL;
    Style s;
    float density;
    FrameLayout root, sheet;
    private Toast toast;
    int dp(float d) { return Math.round(d*density); }
    int measure(int value) { return value < 0 ? value : dp(value); }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        density=getResources().getDisplayMetrics().density;
        s=new Style(this);
        root=new FrameLayout(this);
        Window window=getWindow();
        if(Build.VERSION.SDK_INT>=30) window.setDecorFitsSystemWindows(false);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT>=29) window.setNavigationBarContrastEnforced(false);
        if (Build.VERSION.SDK_INT>=30) root.setOnApplyWindowInsetsListener((v,insets)->{
            Insets system=insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            Insets keyboard=insets.getInsets(WindowInsets.Type.ime());
            v.setPadding(system.left,system.top,system.right,Math.max(system.bottom,keyboard.bottom));
            return WindowInsets.CONSUMED;
        });
        setContentView(root);
        chrome(false,s.base());
    }
    void chrome(boolean full, int color) {
        root.setBackgroundColor(color);
        if(Build.VERSION.SDK_INT>=30) {
            WindowInsetsController ctl=getWindow().getInsetsController();
            if (ctl==null) return;
            int lights=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            ctl.setSystemBarsAppearance(s.dark?0:lights,lights);
            ctl.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            if(full) ctl.hide(WindowInsets.Type.systemBars()); else ctl.show(WindowInsets.Type.systemBars());
        } else {
            int mode=s.dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            if(full) mode|=View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            getWindow().getDecorView().setSystemUiVisibility(mode);
        }
    }
    void notice(String message) {
        if(toast!=null) toast.cancel();
        toast=Toast.makeText(this,message,Toast.LENGTH_SHORT);
        toast.show();
    }
    void keyboard(EditText focus) {
        InputMethodManager imm=getSystemService(InputMethodManager.class);
        if (focus==null) imm.hideSoftInputFromWindow(root.getWindowToken(),0);
        else {
            focus.requestFocus();
            focus.postDelayed(()->{if (focus.isAttachedToWindow()) imm.showSoftInput(focus,InputMethodManager.SHOW_IMPLICIT);},180);
        }
    }
    LinearLayout box(boolean row) {
        LinearLayout b=new LinearLayout(this);
        b.setOrientation(row?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        b.setGravity(row?START:Gravity.TOP|Gravity.START);
        return b;
    }
    <T extends View> T in(LinearLayout p,T v,int w,int h) { return in(p,v,w,h,0); }
    <T extends View> T in(LinearLayout p,T v,int w,int h,float weight) {
        p.addView(v,new LinearLayout.LayoutParams(measure(w),measure(h),weight));
        return v;
    }
    <T extends View> T frame(FrameLayout p,T v,int w,int h,int gravity) {
        p.addView(v,new FrameLayout.LayoutParams(measure(w),measure(h),gravity));
        return v;
    }
    void space(LinearLayout p,int size) { in(p,new Space(this),size,size); }
    void spring(LinearLayout p) { in(p,new Space(this),0,0,1); }
    void divider(LinearLayout p) {
        View v=new View(this); v.setBackgroundColor(s.line()); p.addView(v,new LinearLayout.LayoutParams(FULL,1));
    }
    void pad(View v, int x, int y) { v.setPadding(dp(x),dp(y),dp(x),dp(y)); }
    void pad(View v,int a,int b,int c,int d) { v.setPadding(dp(a),dp(b),dp(c),dp(d)); }
    GradientDrawable shape(int color,int radius) {
        GradientDrawable d=new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius));
        return d;
    }
    void clickable(View v,int background,int radius,Runnable action) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(Style.alpha(s.accent(),40)),shape(background,radius),shape(Color.WHITE,radius)));
        v.setOnClickListener(x->action.run());
        v.setFocusable(true);
    }
    TextView label(String text,int size,int color,boolean bold) {
        TextView t=new TextView(this);
        t.setText(text); t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP,size);
        t.setGravity(START); t.setIncludeFontPadding(false);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    TextView one(String text,int size,int color,boolean bold) {
        TextView t=label(text,size,color,bold);
        t.setMaxLines(1); t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }
    Drawable icon(int id,int size,int color) {
        Drawable d=getDrawable(id).mutate();
        d.setTint(color); d.setBounds(0,0,dp(size),dp(size));
        return d;
    }
    ImageView button(int id,String description,Runnable action) {
        ImageView v=new ImageView(this);
        v.setImageDrawable(icon(id,22,s.main()));
        v.setContentDescription(description); pad(v,11,11);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        clickable(v,0,30,action);
        return v;
    }
    TextView pill(String text,boolean active,Runnable action) {
        TextView t=one(text,15,active?s.onAccent():s.main(),false);
        t.setGravity(CENTER); pad(t,11,0);
        clickable(t,active?Style.AMBER:s.base(),9,action);
        return t;
    }
    TextView link(String text,int color,Runnable action) {
        TextView t=one(text,14,color,false);
        t.setGravity(CENTER);pad(t,7,0);clickable(t,0,6,action);
        return t;
    }
    TextView navigation(LinearLayout parent,String title,String value,Runnable action) {
        LinearLayout row=in(parent,box(true),FULL,52);
        clickable(row,0,7,action);
        in(row,one(title,16,s.main(),false),WRAP,FULL);space(row,14);
        TextView summary=in(row,one(value,14,s.sub(),false),0,FULL,1);
        summary.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        summary.setCompoundDrawablePadding(dp(5));
        summary.setCompoundDrawables(null,null,icon(R.drawable.ic_right,16,s.faint()),null);
        return summary;
    }
    TextView tool(int id,String name,int color,Runnable action) {
        TextView t=one(name,12,color,false);
        t.setGravity(CENTER);
        t.setCompoundDrawables(null,icon(id,23,color),null,null);
        t.setCompoundDrawablePadding(dp(5));
        pad(t,0,9);
        clickable(t,0,9,action);
        return t;
    }
    EditText input(String hint,String value) {
        EditText edit=new EditText(this);
        edit.setTextSize(TypedValue.COMPLEX_UNIT_DIP,15);
        edit.setSingleLine(true); edit.setHint(hint); edit.setText(value); edit.setSelection(value.length());
        edit.setGravity(START);edit.setIncludeFontPadding(false);
        edit.setTextColor(s.main()); edit.setHintTextColor(s.sub());
        edit.setBackground(shape(s.base(),9)); pad(edit,12,0);
        if(value.isEmpty() && (hint.contains("搜索")||hint.contains("查找"))) {
            edit.setCompoundDrawables(icon(R.drawable.ic_search,17,s.faint()),null,null,null);
            edit.setCompoundDrawablePadding(dp(8));
        }
        return edit;
    }
    SeekBar seek(int max,int value) {
        return new ReaderWidgets.Range(this,max,value);
    }
    static abstract class Slider implements SeekBar.OnSeekBarChangeListener {
        @Override public void onStartTrackingTouch(SeekBar bar) { }
        @Override public void onStopTrackingTouch(SeekBar bar) { }
    }
    static abstract class Typing implements TextWatcher {
        @Override public void beforeTextChanged(CharSequence s,int start,int count,int after) { }
        @Override public void onTextChanged(CharSequence s,int start,int before,int count) { }
    }
    LinearLayout sheetBody() {
        LinearLayout body=box(false);
        GradientDrawable bg=shape(s.panel(),0);
        float r=dp(19);
        bg.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});
        body.setBackground(bg);
        pad(body,20,9,20,12);
        View grab=in(body,new View(this),30,3);
        grab.setBackground(shape(s.track(),2));
        ((LinearLayout.LayoutParams)grab.getLayoutParams()).gravity=CENTER;
        space(body,3);
        return body;
    }
    void closeIcon(LinearLayout top) {
        ImageView close=in(top,button(R.drawable.ic_close,"关闭",this::closeSheet),44,44);
        close.setImageDrawable(icon(R.drawable.ic_close,18,s.sub()));
        pad(close,13,13);
        ((LinearLayout.LayoutParams)close.getLayoutParams()).rightMargin=-dp(12);
    }
    LinearLayout panel(String title) {return panel(title,null,null);}
    LinearLayout panel(String title,String text,Runnable action) {
        LinearLayout body=sheetBody();
        LinearLayout top=in(body,box(true),FULL,49);
        in(top,one(title,18,s.main(),true),0,FULL,1);
        if(text!=null) in(top,link(text,s.sub(),action),WRAP,44);
        closeIcon(top);
        space(body,5);
        return body;
    }
    void showSheet(LinearLayout body,int height) {
        boolean initial=sheet==null;
        replaceSheet();
        sheet=new ReaderWidgets.Sheet(this);
        sheet.setBackgroundColor(0x46061014);
        sheet.setOnClickListener(v->closeSheet());
        body.setClickable(true);
        if(height==WRAP) {
            ScrollView scroll=new ScrollView(this);
            scroll.addView(body,new ScrollView.LayoutParams(FULL,WRAP));
            frame(sheet,scroll,FULL,WRAP,Gravity.BOTTOM);
        } else frame(sheet,body,FULL,Math.min(height,usableHeight()),Gravity.BOTTOM);
        frame(root,sheet,FULL,FULL,Gravity.BOTTOM);
        if(initial) {
            View content=sheet.getChildAt(0);
            content.setTranslationY(dp(42));
            content.animate().translationY(0).setDuration(190).setInterpolator(new DecelerateInterpolator(1.7f)).start();
        }
    }
    void replaceSheet() {
        if (sheet!=null) { keyboard(null); root.removeView(sheet); sheet=null; }
    }
    void closeSheet() { replaceSheet();root.setBackgroundColor(s.base()); }
    int usableHeight() { return (int)((root.getHeight()-root.getPaddingTop()-root.getPaddingBottom())/density); }
}
