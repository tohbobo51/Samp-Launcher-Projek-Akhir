package com.xyron.game.launcher.util;

import android.annotation.SuppressLint;
import android.content.Context;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.widget.EditText;

import com.xyron.game.main.SAMP;

@SuppressLint("AppCompatCustomView")
public class CustomEditText extends EditText {
    private Context mContext = null;

    public CustomEditText(Context context, AttributeSet attrs) {
        super(context, attrs);
        mContext = context;
    }

    public void SetBackListener(Context context) {
        mContext = context;
    }

    @Override
    public boolean onKeyPreIme(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && event != null) {
            if (event.getAction() == KeyEvent.ACTION_UP && mContext instanceof SAMP) {
                ((SAMP) mContext).onBackPressed();
            }
            return true;
        }
        return super.onKeyPreIme(keyCode, event);
    }
}
