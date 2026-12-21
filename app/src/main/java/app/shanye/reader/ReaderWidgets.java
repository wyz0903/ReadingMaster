package app.shanye.reader;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.view.*;
import android.widget.*;

/** Controls with native touch/keyboard behavior and predictable sizes across OEM themes. */
final class ReaderWidgets {
    private ReaderWidgets() {}

    static final class Range extends SeekBar {
        final Ui host;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final float d;
        Range(Ui host,int max,int value) {
            super(host);this.host=host;d=host.density;
            setBackground(null);
            setProgressDrawable(new ColorDrawable(Color.TRANSPARENT));setThumb(null);
            setPadding(host.dp(12),0,host.dp(12),0);
            setMax(max);setProgress(value);
            setKeyProgressIncrement(1);
        }
        @Override protected synchronized void onDraw(Canvas canvas) {
            float x0=getPaddingLeft(),x1=getWidth()-getPaddingRight(),y=getHeight()/2f;
            float x=x0+(x1-x0)*getProgress()/Math.max(1,getMax());
            float w=d*1.35f;
            Style style=host.s;
            p.setColor(style.track());
            canvas.drawRoundRect(x0,y-w,x1,y+w,w,w,p);
            p.setColor(Style.AMBER);
            canvas.drawRoundRect(x0,y-w,x,y+w,w,w,p);
            float radius=(isPressed()?9.3f:8f)*d;
            if(isPressed() || (isFocused() && !isInTouchMode())) {
                p.setColor(Style.alpha(style.accent(),42));canvas.drawCircle(x,y,13*d,p);
            }
            p.setColor(0x14000000);canvas.drawCircle(x,y+d,radius+d,p);
            p.setColor(style.dark?0xffc4cec9:0xffc4cecc);canvas.drawCircle(x,y,radius+d*.48f,p);
            p.setColor(style.dark?0xffebefec:Color.WHITE);canvas.drawCircle(x,y,radius,p);
        }
    }

    static final class Toggle extends CompoundButton {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Ui host;
        float t;
        ValueAnimator animation;
        Toggle(Ui host,boolean checked,String name) {
            super(host);this.host=host;
            setButtonDrawable(null);setBackground(null);setContentDescription(name);
            setChecked(checked);setGravity(Gravity.CENTER);
            setClickable(true);setFocusable(true);
        }
        @Override public CharSequence getAccessibilityClassName(){return Switch.class.getName();}
        @Override public void setChecked(boolean value) {
            super.setChecked(value);
            if(animation!=null) animation.cancel();
            float dest=value?1f:0f;
            if(!isLaidOut() || !ValueAnimator.areAnimatorsEnabled()) { t=dest;invalidate();return; }
            animation=ValueAnimator.ofFloat(t,dest);
            animation.addUpdateListener(v->{t=(float)v.getAnimatedValue();invalidate();});
            animation.setDuration(155);animation.start();
        }
        @Override protected void onDraw(Canvas canvas) {
            float d=host.density,y=getHeight()/2f,right=getWidth(),left=right-39*d;
            paint.setColor(Style.mix(host.s.track(),Style.AMBER,t));
            canvas.drawRoundRect(left,y-d*11.5f,right,y+d*11.5f,12*d,12*d,paint);
            float x=left+(11.5f+16*t)*d;
            paint.setColor(0x18000000);canvas.drawCircle(x,y+d*.75f,d*9.6f,paint);
            paint.setColor(Style.mix(Color.WHITE,host.s.onAccent(),t));canvas.drawCircle(x,y,d*9.25f,paint);
        }
    }

    static final class Paper extends View {
        final int index;
        final Ui host;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path check=new Path();
        Paper(Ui host,int index) {
            super(host);this.host=host;this.index=index;setFocusable(true);
            setContentDescription(Style.PAPERS[index]);
        }
        @Override protected void onDraw(Canvas canvas) {
            float d=host.density,x=getWidth()/2f,y=getHeight()/2f;
            float r=Math.min(15.5f*d,Math.min(x,y)-d*4);
            boolean active=isSelected();
            p.setStyle(Paint.Style.FILL);p.setColor(Style.BG[index]);
            canvas.drawCircle(x,y,r,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.65f*d);
            p.setColor(index==5?0x41ffffff:0x26000000);canvas.drawCircle(x,y,r,p);
            if (active || isPressed() || (isFocused() && !isInTouchMode())) {
                p.setStrokeWidth(1.5f*d);p.setColor(host.s.main());canvas.drawCircle(x,y,r+3*d,p);
            }
            if (active) {
                p.setColor(Style.FG[index]);p.setStrokeWidth(1.8f*d);
                p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
                check.reset();check.moveTo(x-5.5f*d,y);check.lineTo(x-1.5f*d,y+4*d);check.lineTo(x+6*d,y-4*d);
                canvas.drawPath(check,p);
            } else if (index==5) {
                p.setStyle(Paint.Style.FILL);p.setColor(0xffc2c7cd);
                canvas.drawCircle(x,y,6.5f*d,p);p.setColor(Style.BG[index]);
                canvas.drawCircle(x+3.2f*d,y-2.5f*d,5.8f*d,p);
            }
        }
    }

    /** Only drag from the sheet header. Lists and sliders keep their own scroll gestures. */
    static final class Sheet extends FrameLayout {
        private final Ui host;
        private float downY,downX;
        private boolean possible,drag;
        Sheet(Ui host) { super(host);this.host=host; }
        @Override public boolean onInterceptTouchEvent(android.view.MotionEvent e) {
            if(getChildCount()==0) return false;
            int action=e.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN) {
                downY=e.getY();downX=e.getX();drag=false;
                float local=downY-getChildAt(0).getTop();
                possible=local>=0 && local<host.dp(58);
            }
            if(possible && action==MotionEvent.ACTION_MOVE && e.getY()-downY>host.dp(7)
                    && e.getY()-downY>Math.abs(e.getX()-downX)) drag=true;
            return drag;
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if(!drag) return super.onTouchEvent(e);
            View content=getChildAt(0);
            float delta=Math.max(0,e.getY()-downY);
            if(e.getActionMasked()==MotionEvent.ACTION_MOVE) content.setTranslationY(delta);
            if(e.getActionMasked()==MotionEvent.ACTION_UP || e.getActionMasked()==MotionEvent.ACTION_CANCEL) {
                drag=false;possible=false;
                if(delta>host.dp(54) && e.getActionMasked()==MotionEvent.ACTION_UP) {
                    content.animate().translationY(content.getHeight()).setDuration(155)
                        .withEndAction(()->{ if(host.sheet==this) host.closeSheet(); }).start();
                } else content.animate().translationY(0).setDuration(140).start();
            }
            return true;
        }
    }
}
