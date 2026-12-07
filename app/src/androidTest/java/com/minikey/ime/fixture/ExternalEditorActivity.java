package com.minikey.ime.fixture;

import android.app.Activity;
import android.os.Bundle;
import android.content.Context;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Isolated editor in the test APK, with no dependency on the target app's runtime. */
public class ExternalEditorActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        if (getIntent().getBooleanExtra("glass", false)) {
            getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
            android.widget.FrameLayout root = new android.widget.FrameLayout(this);
            final boolean[] alternate = {false};
            android.view.View backdrop = new android.view.View(this);
            backdrop.setBackgroundColor(android.graphics.Color.rgb(184, 56, 47));
            root.addView(backdrop, new android.widget.FrameLayout.LayoutParams(-1, -1));
            root.addView(column, new android.widget.FrameLayout.LayoutParams(-1, -1));
            android.widget.Button change = new android.widget.Button(this);
            change.setText("Đổi nền fixture");
            change.setFocusable(false);
            change.setOnClickListener(v -> {
                alternate[0] = !alternate[0];
                backdrop.setBackgroundColor(alternate[0] ? android.graphics.Color.rgb(22, 138, 145)
                    : android.graphics.Color.rgb(184, 56, 47));
            });
            column.addView(change);
            column.setTag(root);
        }
        TextView title = new TextView(this);
        title.setText("MiniKey external editor fixture");
        column.addView(title);
        if (getIntent().getBooleanExtra("web", false)) {
            WebView web = new WebView(this);
            web.getSettings().setJavaScriptEnabled(false);
            web.getSettings().setBlockNetworkLoads(true);
            web.getSettings().setAllowFileAccess(false);
            web.getSettings().setAllowContentAccess(false);
            web.loadDataWithBaseURL(null, "<html><meta name='viewport' content='width=device-width,initial-scale=1'><body><textarea aria-label='Web test' rows='5'></textarea></body></html>", "text/html", "UTF-8", null);
            column.addView(web, new LinearLayout.LayoutParams(-1, 600));
        } else {
            EditText field = new EditText(this);
            field.setId(3001);
            field.setHint("External editor");
            field.setTextSize(22);
            field.setMinLines(3);
            field.setSaveEnabled(false);
            field.setInputType(getIntent().getIntExtra("type", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE));
            field.setImeOptions(getIntent().getIntExtra("action", EditorInfo.IME_ACTION_NONE));
            TextView result = new TextView(this);
            result.setText("Action:none");
            field.setOnEditorActionListener((view, action, event) -> { result.setText("Action:" + action); return true; });
            column.addView(field);
            column.addView(result);
            if (getIntent().getBooleanExtra("clipboard", false)) {
                android.widget.Button copy = new android.widget.Button(this);
                copy.setText("Copy mẫu kiểm thử");
                copy.setOnClickListener(view -> {
                    ((android.content.ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE))
                        .setPrimaryClip(android.content.ClipData.newPlainText("MiniKey fixture", "MiniKey automatic clipboard fixture"));
                    field.requestFocus();
                });
                column.addView(copy);
            }
            field.requestFocus();
            field.postDelayed(() -> ((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(field, InputMethodManager.SHOW_IMPLICIT), 400);
        }
        setContentView(column.getTag() instanceof android.view.View ? (android.view.View)column.getTag() : column);
    }
}
