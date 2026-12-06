package com.minikey.ime

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.webkit.WebView
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Local fixture: no content is persisted and the WebView cannot load external URLs. */
class ImeTestActivity : Activity() {
    lateinit var field: EditText
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(20, 20, 20, 20) }
        field = EditText(this).apply {
            id = 2001; hint = "Native: gõ thử ở đây"; textSize = 20f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            imeOptions = EditorInfo.IME_ACTION_NONE
            isSaveEnabled = false; minLines = 3
        }
        column.addView(TextView(this).apply { text = "MiniKey · native / WebView offline" })
        column.addView(field, LinearLayout.LayoutParams(-1, -2))
        column.addView(WebView(this).apply {
            settings.javaScriptEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.blockNetworkLoads = true
            loadDataWithBaseURL(null, """<html><meta name="viewport" content="width=device-width,initial-scale=1">
                <body><p>Web: Telex / Enter / email / password</p>
                <textarea rows="3" placeholder="Web textarea"></textarea><br>
                <input type="search" placeholder="Search"><br><input type="email" placeholder="Email"><br>
                <input type="url" placeholder="URL"><br><input type="number" placeholder="Number"><br>
                <input type="password" placeholder="Test password">
                </body></html>""", "text/html", "UTF-8", null)
        }, LinearLayout.LayoutParams(-1, 800))
        setContentView(ScrollView(this).apply { addView(column) })
    }
}
