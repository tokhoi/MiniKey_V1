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
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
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
            field.requestFocus();
            field.postDelayed(() -> ((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(field, InputMethodManager.SHOW_IMPLICIT), 400);
        }
        setContentView(column);
    }
}
