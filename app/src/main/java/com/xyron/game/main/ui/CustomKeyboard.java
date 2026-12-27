package com.xyron.game.main.ui;

import android.app.Activity;
import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.xyron.game.R;
import com.xyron.game.main.SAMP;

import java.util.ArrayList;

public class CustomKeyboard {
    private static final int BASE_BOTTOM_MARGIN_DP = 14;

    public interface InputListener {
        void OnInputEnd(String str);
    }

    private LinearLayout mInputLayout = null;
    private EditText mInputEt = null;

    private Button mButtonSlash = null;
    private Button mButtonHistoryNext = null;
    private Button mButtonHistoryPrev = null;
    private Button mButtonSend = null;

    private final Activity mContext;
    private boolean mIsShowing = false;
    private String mSavedInput = null;
    private final int mMaxHistory = 20;
    private final ArrayList<String> mInputHistory;
    private int mCurrentHistoryMessage = 0;
    private int mHeightProviderPx = 0;
    private int mImeInsetsPx = 0;
    private final int mBaseBottomMarginPx;

    public boolean IsShowing() {
        return mIsShowing;
    }

    public CustomKeyboard(Activity act) {
        mContext = act;
        mBaseBottomMarginPx = Math.round(
                act.getResources().getDisplayMetrics().density * BASE_BOTTOM_MARGIN_DP
        );

        ConstraintLayout layout = (ConstraintLayout) act.getLayoutInflater().inflate(R.layout.layout_keyboard, null);
        mContext.addContentView(layout, new ConstraintLayout.LayoutParams(-1, -1));

        mInputLayout = layout.findViewById(R.id.main_input);
        mInputEt = layout.findViewById(R.id.main_et_input);
        mButtonSlash = layout.findViewById(R.id.main_but_input_slash);
        mButtonHistoryPrev = layout.findViewById(R.id.main_but_input_prev);
        mButtonHistoryNext = layout.findViewById(R.id.main_but_input_next);
        mButtonSend = layout.findViewById(R.id.main_but_input_send);
        mInputHistory = new ArrayList<>();

        ViewCompat.setOnApplyWindowInsetsListener(layout, (v, insets) -> {
            int imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            mImeInsetsPx = Math.max(0, imeBottom);
            if (mIsShowing) {
                applyBottomOffset(Math.max(mHeightProviderPx, mImeInsetsPx));
            }
            return insets;
        });

        mInputEt.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (mIsShowing) {
                    notifyDraftChanged(s != null ? s.toString() : "");
                }
            }
        });

        mButtonSlash.setOnClickListener(view -> {
            int pos = Math.max(0, mInputEt.getSelectionStart());
            if (mInputEt.getText() != null) {
                mInputEt.getText().insert(pos, "/");
            }
        });

        mButtonHistoryPrev.setOnClickListener(view -> {
            mCurrentHistoryMessage--;
            if (mCurrentHistoryMessage < 0) {
                mCurrentHistoryMessage = 0;
            }
            if (mCurrentHistoryMessage <= 0) {
                mInputEt.setText("");
                return;
            }

            mInputEt.setText(mInputHistory.get(mCurrentHistoryMessage - 1));
            mInputEt.setSelection(mInputEt.getText().length());
        });

        mButtonHistoryNext.setOnClickListener(view -> {
            mCurrentHistoryMessage++;
            if ((mCurrentHistoryMessage - 1) >= mInputHistory.size()) {
                mCurrentHistoryMessage--;
            }
            if (mCurrentHistoryMessage <= 0) {
                return;
            }

            mInputEt.setText(mInputHistory.get(mCurrentHistoryMessage - 1));
            mInputEt.setSelection(mInputEt.getText().length());
        });

        mButtonSend.setOnClickListener(view -> submitInput());

        mInputEt.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView textView, int actionId, KeyEvent keyEvent) {
                if (actionId == EditorInfo.IME_ACTION_DONE
                        || actionId == EditorInfo.IME_ACTION_NEXT
                        || actionId == EditorInfo.IME_ACTION_SEND
                        || (keyEvent != null
                        && keyEvent.getAction() == KeyEvent.ACTION_DOWN
                        && keyEvent.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                    submitInput();
                    return true;
                }
                return false;
            }
        });

        HideInputLayout();
    }

    public void onHeightChanged(int height) {
        mHeightProviderPx = Math.max(height, 0);
        applyBottomOffset(mIsShowing ? Math.max(mHeightProviderPx, mImeInsetsPx) : 0);
    }

    public void ShowInputLayout() {
        if (mIsShowing) {
            return;
        }

        mIsShowing = true;
        mCurrentHistoryMessage = 0;

        if (mSavedInput != null) {
            mInputEt.setText(mSavedInput);
            mInputEt.setSelection(mInputEt.getText().length());
        }

        notifyDraftChanged(mInputEt.getText() != null ? mInputEt.getText().toString() : "");
        applyBottomOffset(Math.max(mHeightProviderPx, mImeInsetsPx));
        mInputLayout.setVisibility(View.VISIBLE);

        mInputEt.postDelayed(() -> {
            if (!mIsShowing) {
                return;
            }
            mInputEt.requestFocus();
            mInputEt.setSelection(mInputEt.getText() != null ? mInputEt.getText().length() : 0);
            InputMethodManager imm = (InputMethodManager) mContext.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showSoftInput(mInputEt, InputMethodManager.SHOW_IMPLICIT);
            }
        }, 60);
    }

    public boolean isShowing() {
        return mIsShowing;
    }

    public void HideInputLayout() {
        mCurrentHistoryMessage = 0;

        if (mInputEt != null && mInputEt.getEditableText() != null) {
            mSavedInput = mInputEt.getEditableText().toString();
        }

        View currentFocus = mContext.getCurrentFocus();
        if (currentFocus != null) {
            InputMethodManager imm = (InputMethodManager) mContext.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(currentFocus.getWindowToken(), 0);
            }
        }

        applyBottomOffset(0);
        if (mInputLayout != null) {
            mInputLayout.setVisibility(View.GONE);
        }
        mIsShowing = false;
        notifyDraftChanged("");
    }

    private void applyBottomOffset(int keyboardHeight) {
        if (mInputLayout == null) {
            return;
        }

        ViewGroup.LayoutParams rawParams = mInputLayout.getLayoutParams();
        if (!(rawParams instanceof ViewGroup.MarginLayoutParams)) {
            return;
        }

        ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) rawParams;
        int targetBottom = mBaseBottomMarginPx;
        if (keyboardHeight > 0) {
            targetBottom += keyboardHeight;
        }

        int screenHeight = mContext.getResources().getDisplayMetrics().heightPixels;
        int barHeight = mInputLayout.getHeight() > 0 ? mInputLayout.getHeight() : Math.round(mBaseBottomMarginPx * 4.5f);
        int maxBottom = Math.max(mBaseBottomMarginPx, screenHeight - barHeight - mBaseBottomMarginPx);
        if (targetBottom > maxBottom) {
            targetBottom = maxBottom;
        }

        if (params.bottomMargin != targetBottom) {
            params.bottomMargin = targetBottom;
            mInputLayout.setLayoutParams(params);
        }
    }

    private void notifyDraftChanged(String draft) {
        if (mContext instanceof SAMP) {
            ((SAMP) mContext).onChatDraftChanged(draft);
        }
    }

    private void submitInput() {
        Editable editableText = mInputEt.getText();
        if (editableText == null) {
            return;
        }

        String str = editableText.toString();
        mInputEt.setText("");
        mSavedInput = "";
        notifyDraftChanged("");
        OnInputEnd(str);
    }

    private void OnInputEnd(String str) {
        if (mInputHistory.size() >= mMaxHistory) {
            mInputHistory.remove(mInputHistory.size() - 1);
        }
        mInputHistory.add(0, str);

        InputListener listener = (InputListener) mContext;
        listener.OnInputEnd(str);
    }
}
