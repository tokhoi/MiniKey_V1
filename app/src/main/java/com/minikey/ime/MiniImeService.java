package com.minikey.ime;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.inputmethodservice.InputMethodService;
import android.net.Uri;
import android.os.Build;
import android.text.InputType;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputContentInfo;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Lightweight IME: no telemetry, no background networking, minimal permissions. */
public final class MiniImeService extends InputMethodService {
    private static final int BG=Color.BLACK, INK=Color.rgb(245,245,247);
    private static final int LAVENDER=Color.rgb(36,37,39), PRIMARY=Color.rgb(76,111,255);
    private static final int LETTERS=0, EMOJI=1, STICKERS=2, AI=3;
    private static final String[] DICTIONARY={
        "anh","bạn","bây giờ","bình thường","buổi","chào","chào bạn","chắc","chỉ","chính",
        "cho","chưa","chúng ta","cảm ơn","cần","có","công việc","cũng","đang","đã",
        "đây","đến","được","đi","điện thoại","đồng ý","em","gì","giúp","gửi",
        "hẹn","hôm nay","hiểu","học","không","khỏe","khi","làm","lại","là",
        "mình","mọi người","mới","muốn","ngày mai","ngay","người","nhắn","nhé","nhưng",
        "nhiều","nói","nữa","ở","phải","rồi","sao","sẽ","sớm","thật",
        "thêm","thích","thôi","thông tin","thời gian","tôi","tốt","trong","trước","từ",
        "vậy","về","vì","việc","với","xin","xin chào","yêu","you","thank",
        "thanks","hello","okay","please","good","have","the","will","would","can"
    };
    private static final String[] EMOJIS={
        "😀","😃","😄","😁","😆","😅","😂","🤣","🥹","😊","😇","🙂","🙃","😉","😍","🥰",
        "😘","😋","😎","🤩","🥳","😏","😔","😢","😭","😤","😡","🤯","🥺","😴","😵","🤔",
        "😬","😶","🙄","😮","😱","🤗","🤭","🫠","❤️","🩷","🧡","💛","💚","💙","💜","🖤",
        "✨","⭐","🔥","💯","🎉","🎁","💐","🌷","🌸","🌞","🌙","🍀","🫶","💕","💖","💔",
        "👍","👎","👌","✌️","🤞","👋","👏","🙏","💪","👀","✅","❌","💬","😺","🐱","🐻"
    };

    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private StickerRepository stickers;
    private SharedPreferences prefs;
    private LinearLayout root, toolbar, suggestionRow, panel;
    private String composing="";
    private int mode=LETTERS;
    private boolean telex=true, shift=false, numberMode=false, password=false, numberField=false;
    private boolean stickerFav=false, stickerRecent=false, stickerFilter=false;
    private String aiText="", aiResult="";
    private boolean aiSelected=false;
    private InputConnection aiConnection;

    @Override public void onCreate() {
        super.onCreate();stickers=new StickerRepository(this);prefs=getSharedPreferences("minikey",MODE_PRIVATE);
    }
    @Override public View onCreateInputView() {
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);
        root.setPadding(dp(4),dp(2),dp(4),dp(4));
        toolbar=new LinearLayout(this);toolbar.setGravity(Gravity.CENTER_VERTICAL);root.addView(toolbar,new LinearLayout.LayoutParams(-1,dp(42)));
        suggestionRow=new LinearLayout(this);suggestionRow.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(suggestionRow,new LinearLayout.LayoutParams(-1,dp(34)));
        panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);root.addView(panel);
        render();return root;
    }
    @Override public void onStartInput(EditorInfo info, boolean restarting) {
        super.onStartInput(info,restarting);
        composing="";mode=LETTERS;shift=false;numberMode=false;aiResult="";aiText="";
        telex=prefs.getBoolean("vietnamese",true);
        int cls=info.inputType & InputType.TYPE_MASK_CLASS;
        int variation=info.inputType & InputType.TYPE_MASK_VARIATION;
        password=cls==InputType.TYPE_CLASS_TEXT && (variation==InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation==InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD || variation==InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD) ||
            cls==InputType.TYPE_CLASS_NUMBER && variation==InputType.TYPE_NUMBER_VARIATION_PASSWORD;
        numberField=cls==InputType.TYPE_CLASS_NUMBER || cls==InputType.TYPE_CLASS_PHONE || cls==InputType.TYPE_CLASS_DATETIME;
        if(numberField)numberMode=true;
        if(root!=null)render();
    }
    @Override public void onFinishInput() {
        composing="";aiText="";aiResult="";aiConnection=null;
        super.onFinishInput();
    }
    @Override public void onDestroy() {io.shutdownNow();super.onDestroy();}
    private int dp(float n) {return (int)(getResources().getDisplayMetrics().density*n+0.5f);}
    private GradientDrawable bg(int color,int radius) {
        GradientDrawable drawable=new GradientDrawable();drawable.setColor(color);drawable.setCornerRadius(dp(radius));return drawable;
    }
    private TextView label(String s,int size,boolean bold) {
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(INK);t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif-light",Typeface.NORMAL));
        t.setSingleLine(true);
        return t;
    }
    private void tap(View v) {if(prefs.getBoolean("haptic",false))v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);}
    private TextView tool(String text,String description,Runnable action) {
        int size=("VI".equals(text)||"EN".equals(text)||"ABC".equals(text))?14:22;
        TextView button=label(text,size,false);
        button.setContentDescription(description);button.setBackgroundColor(Color.TRANSPARENT);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(40),1);
        toolbar.addView(button,lp);
        button.setOnClickListener(v->{tap(v);action.run();});return button;
    }
    private void render() {
        if(root==null)return;
        toolbar.removeAllViews();panel.removeAllViews();suggestionRow.removeAllViews();
        tool(telex?"VI":"EN","Đổi ngôn ngữ",()->{
            finish();telex=!telex;prefs.edit().putBoolean("vietnamese",telex).apply();mode=LETTERS;render();
        });
        if(!password)tool("▧","Sticker",()->{finish();mode=STICKERS;render();});
        tool("⚙︎","Cài đặt",()->{
            finish();Intent i=new Intent(this,MainActivity.class);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);
        });
        if(!password)tool("✦","Trợ lý AI",this::openAi);
        tool(mode==LETTERS?"⌨︎":"ABC","Bàn phím chữ",()->{finish();mode=LETTERS;render();});
        if(!password)tool("☺︎","Emoji",()->{finish();mode=EMOJI;render();});
        if(mode==LETTERS) renderKeys();
        if(mode==EMOJI) renderEmojis();
        if(mode==STICKERS) renderStickers();
        if(mode==AI) renderAi();
        updateSuggestions();
    }
    private TextView addKey(LinearLayout line,String shown,float weight,boolean special,Runnable action) {
        TextView key=label(shown,shown.length()>5?14:25,false);
        boolean flatControl=Arrays.asList("⇧","⬆","⌫","123","?123","◎",",",".","↵").contains(shown);
        key.setBackground(flatControl?null:bg(LAVENDER,4));
        key.setElevation(0);key.setContentDescription(shown);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(prefs.getInt("key_height",44)),weight);
        p.setMargins(dp(2),dp(2),dp(2),dp(2));line.addView(key,p);
        key.setOnClickListener(v->{tap(v);action.run();});return key;
    }
    private LinearLayout addRow() {
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);panel.addView(row,new LinearLayout.LayoutParams(-1,-2));return row;
    }
    private void renderKeys() {
        panel.removeAllViews();
        if(numberMode) {
            String[] rows={"1234567890","@#$%&-+()","*/:;!'\""};
            for(String r:rows) {
                LinearLayout line=addRow();
                for(char c:r.toCharArray()) {
                    final char k=c;
                    addKey(line,String.valueOf(k),1,false,()->literal(String.valueOf(k)));
                }
            }
        } else {
            String[] rows={"qwertyuiop","asdfghjkl"};
            for(int rowIndex=0;rowIndex<rows.length;rowIndex++) {
                LinearLayout line=addRow();
                if(rowIndex==1)line.setPadding(dp(15),0,dp(15),0);
                for(char c:rows[rowIndex].toCharArray()) addLetter(line,c);
            }
            LinearLayout r3=addRow();
            addKey(r3,shift?"⬆":"⇧",1.3f,true,()->{shift=!shift;renderKeys();});
            for(char c:"zxcvbnm".toCharArray())addLetter(r3,c);
            TextView del=addKey(r3,"⌫",1.3f,true,this::backspace);
            del.setOnLongClickListener(v->{
                finish();InputConnection ic=getCurrentInputConnection();if(ic!=null)ic.deleteSurroundingText(20,0);
                return true;
            });
        }
        LinearLayout last=addRow();
        addKey(last,numberMode?"ABC":"?123",1.2f,true,()->{finish();numberMode=!numberMode;renderKeys();});
        addKey(last,",",.7f,false,()->literal(","));
        addKey(last,"◎",.65f,true,()->InputMethodManagerSafe.showPicker(this));
        TextView space=addKey(last,"MiniKey",4.5f,false,()->literal(" "));
        space.setContentDescription(telex?"Khoảng trắng, Tiếng Việt":"Khoảng trắng, English");
        space.setTextSize(16);
        space.setOnTouchListener(new View.OnTouchListener() {
            private float start;
            @Override public boolean onTouch(View v,MotionEvent e) {
                if(e.getAction()==MotionEvent.ACTION_DOWN) {start=e.getX();return true;}
                if(e.getAction()==MotionEvent.ACTION_UP) {
                    float dx=e.getX()-start;
                    if(Math.abs(dx)<dp(25))literal(" ");
                    else {
                        finish();InputConnection ic=getCurrentInputConnection();
                        if(ic!=null) {
                            int moves=Math.min(8,Math.max(1,(int)(Math.abs(dx)/dp(33))));
                            int code=dx>0?KeyEvent.KEYCODE_DPAD_RIGHT:KeyEvent.KEYCODE_DPAD_LEFT;
                            for(int i=0;i<moves;i++) {
                                ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code));
                                ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code));
                            }
                        }
                    }
                    tap(v);return true;
                }
                return true;
            }
        });
        addKey(last,".",.7f,false,()->literal("."));
        addKey(last,"↵",1.15f,true,this::enter);
    }
    private void addLetter(LinearLayout line,char c) {
        char shown=Character.toUpperCase(c);
        char typed=shift?shown:Character.toLowerCase(c);
        addKey(line,String.valueOf(shown),1,false,()->typeLetter(typed));
    }
    private void typeLetter(char c) {
        InputConnection ic=getCurrentInputConnection();if(ic==null)return;
        if(password || numberField) {ic.commitText(String.valueOf(c),1);return;}
        composing=TelexEngine.add(composing,c,telex);
        ic.setComposingText(composing,1);
        if(shift) {shift=false;renderKeys();}
        updateSuggestions();
    }
    private void literal(String value) {
        finish();InputConnection ic=getCurrentInputConnection();if(ic!=null)ic.commitText(value,1);
        if(".".equals(value)||"!".equals(value)||"?".equals(value)) shift=true;
        if(mode==LETTERS && shift)renderKeys();
        updateSuggestions();
    }
    private void finish() {
        InputConnection ic=getCurrentInputConnection();
        if(ic!=null && !composing.isEmpty())ic.finishComposingText();
        composing="";
    }
    private void backspace() {
        InputConnection ic=getCurrentInputConnection();if(ic==null)return;
        if(!composing.isEmpty()) {
            composing=composing.substring(0,composing.length()-1);
            if(composing.isEmpty())ic.setComposingText("",1);
            else ic.setComposingText(composing,1);
        } else ic.deleteSurroundingTextInCodePoints(1,0);
        updateSuggestions();
    }
    private void enter() {
        finish();InputConnection ic=getCurrentInputConnection();if(ic==null)return;
        int action=getCurrentInputEditorInfo()!=null?getCurrentInputEditorInfo().imeOptions & EditorInfo.IME_MASK_ACTION:EditorInfo.IME_ACTION_NONE;
        if(action!=EditorInfo.IME_ACTION_NONE && action!=EditorInfo.IME_ACTION_UNSPECIFIED) ic.performEditorAction(action);
        else ic.commitText("\n",1);
    }
    private void updateSuggestions() {
        if(suggestionRow==null)return;
        suggestionRow.removeAllViews();
        if(mode!=LETTERS || password || numberField || !prefs.getBoolean("suggestions",true)) {
            suggestionRow.setVisibility(View.GONE);return;
        }
        String search=TelexEngine.simplify(composing).trim();
        if(search.isEmpty()) {
            suggestionRow.setVisibility(View.GONE);
            return;
        }
        suggestionRow.setVisibility(View.VISIBLE);
        List<String> options=new ArrayList<>();
        for(String word:DICTIONARY) {
            if(!TelexEngine.simplify(word).startsWith(search) || word.equalsIgnoreCase(composing))continue;
            options.add(word);if(options.size()==2)break;
        }
        for(String word:options) {
            TextView item=label(word,14,false);item.setBackground(bg(LAVENDER,4));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(32),1);
            lp.setMargins(dp(3),0,dp(3),0);suggestionRow.addView(item,lp);
            item.setOnClickListener(v->{
                InputConnection ic=getCurrentInputConnection();if(ic==null)return;
                ic.setComposingText(word,1);ic.finishComposingText();ic.commitText(" ",1);
                composing="";updateSuggestions();
            });
        }
        List<StickerRepository.Sticker> matched=stickers.search(search,false,false);
        if(!matched.isEmpty()) {
            StickerRepository.Sticker sticker=matched.get(0);
            TextView image=label("▧ "+sticker.name,13,false);
            image.setBackground(bg(LAVENDER,4));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(32),1);
            lp.setMargins(dp(3),0,dp(3),0);suggestionRow.addView(image,lp);
            image.setOnClickListener(v->sendSticker(sticker));
        }
        if(options.isEmpty() && matched.isEmpty()) {
            TextView word=label(composing,13,false);suggestionRow.addView(word,new LinearLayout.LayoutParams(-1,dp(32)));
        }
    }
    private void renderEmojis() {
        panel.removeAllViews();
        ScrollView scroll=new ScrollView(this);panel.addView(scroll,new LinearLayout.LayoutParams(-1,dp(245)));
        GridLayout grid=new GridLayout(this);grid.setColumnCount(8);grid.setPadding(dp(3),dp(6),dp(3),dp(8));
        scroll.addView(grid);
        int width=(int)(getResources().getDisplayMetrics().widthPixels- dp(18))/8;
        for(String emoji:EMOJIS) {
            TextView item=label(emoji,27,false);
            GridLayout.LayoutParams lp=new GridLayout.LayoutParams();lp.width=width;lp.height=dp(49);
            grid.addView(item,lp);item.setOnClickListener(v->{tap(v);literal(emoji);});
        }
    }
    private void renderStickers() {
        panel.removeAllViews();
        LinearLayout filters=new LinearLayout(this);filters.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(filters,new LinearLayout.LayoutParams(-1,dp(39)));
        filter(filters,"Tất cả",!stickerFav&&!stickerRecent&&!stickerFilter,()->{stickerFav=false;stickerRecent=false;stickerFilter=false;renderStickers();});
        filter(filters,"★",stickerFav,()->{stickerFav=!stickerFav;stickerRecent=false;stickerFilter=false;renderStickers();});
        filter(filters,"Gần đây",stickerRecent,()->{stickerFav=false;stickerRecent=!stickerRecent;stickerFilter=false;renderStickers();});
        filter(filters,"Theo từ",stickerFilter,()->{stickerFav=false;stickerRecent=false;stickerFilter=!stickerFilter;renderStickers();});
        filter(filters,"+",false,()->{Intent i=new Intent(this,MainActivity.class);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);});
        ScrollView scroll=new ScrollView(this);panel.addView(scroll,new LinearLayout.LayoutParams(-1,dp(223)));
        GridLayout grid=new GridLayout(this);grid.setColumnCount(4);grid.setPadding(dp(4),dp(4),dp(4),dp(12));scroll.addView(grid);
        String query=stickerFilter?lastTypedWord():"";
        List<StickerRepository.Sticker> found=stickers.search(query,stickerFav,stickerRecent);
        if(found.isEmpty()) {
            TextView empty=label(stickers.all().isEmpty()?"Chưa có sticker · Nhấn + để nhập ảnh":
                "Không tìm thấy sticker"+(query.isEmpty()?"":" cho “"+query+"”"),14,false);
            panel.addView(empty,new LinearLayout.LayoutParams(-1,dp(36)));return;
        }
        int tileWidth=(getResources().getDisplayMetrics().widthPixels-dp(32))/4;
        for(StickerRepository.Sticker s:found) {
            LinearLayout tile=new LinearLayout(this);tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);tile.setBackground(bg(LAVENDER,4));
            GridLayout.LayoutParams lp=new GridLayout.LayoutParams();
            lp.width=tileWidth-dp(4);lp.height=dp(88);lp.setMargins(dp(2),dp(2),dp(2),dp(2));grid.addView(tile,lp);
            ImageView image=new ImageView(this);image.setImageBitmap(StickerRepository.thumbnail(s.file,112));
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            tile.addView(image,new LinearLayout.LayoutParams(-1,dp(62)));
            TextView name=label((s.favorite?"★ ":"")+s.name,10,false);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);tile.addView(name,new LinearLayout.LayoutParams(-1,dp(20)));
            tile.setOnClickListener(v->sendSticker(s));
            tile.setOnLongClickListener(v->{stickers.favorite(s.id,!s.favorite);renderStickers();return true;});
        }
    }
    private void filter(LinearLayout parent,String label,boolean active,Runnable act) {
        TextView item=label(label,12,active);item.setTextColor(active?Color.WHITE:INK);
        item.setBackground(bg(active?PRIMARY:LAVENDER,11));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(30),1);
        lp.setMargins(dp(2),0,dp(2),0);parent.addView(item,lp);
        item.setOnClickListener(v->act.run());
    }
    private String lastTypedWord() {
        InputConnection ic=getCurrentInputConnection();if(ic==null)return "";
        CharSequence before=ic.getTextBeforeCursor(60,0);if(before==null)return "";
        String value=before.toString().trim();
        int index=Math.max(value.lastIndexOf(' '),value.lastIndexOf('\n'));
        return value.substring(index+1);
    }
    private void sendSticker(StickerRepository.Sticker s) {
        finish();InputConnection ic=getCurrentInputConnection();if(ic==null)return;
        stickers.used(s.id);
        Uri uri=s.uri();boolean committed=false;
        try {
            InputContentInfo info=new InputContentInfo(uri,new ClipDescription(s.name,new String[]{s.mime()}),null);
            committed=ic.commitContent(info,InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,null);
        } catch(Exception ignored) {}
        if(!committed) {
            // Fallback chooser is explicit and may return user to the messaging app.
            try {
                Intent send=new Intent(Intent.ACTION_SEND);send.setType(s.mime());send.putExtra(Intent.EXTRA_STREAM,uri);
                send.setClipData(ClipData.newUri(getContentResolver(),s.name,uri));
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                Intent chooser=Intent.createChooser(send,"Gửi sticker bằng...");chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(chooser);
            } catch(Exception e) {Toast.makeText(this,"Ứng dụng không hỗ trợ nhận ảnh từ bàn phím.",Toast.LENGTH_SHORT).show();}
        } else if(mode==STICKERS && stickerRecent)renderStickers();
    }
    private void openAi() {
        if(password)return;
        finish();
        InputConnection ic=getCurrentInputConnection();if(ic==null)return;
        aiConnection=ic;
        CharSequence selected=ic.getSelectedText(0);
        aiSelected=selected!=null && selected.length()>0;
        if(aiSelected) aiText=selected.toString();
        else {
            // Only consider the last short line near the caret, never entire chat history.
            CharSequence before=ic.getTextBeforeCursor(180,0);
            String tail=before==null?"":before.toString();
            int newline=tail.lastIndexOf('\n');
            aiText=tail.substring(newline+1).trim();
        }
        aiResult="";mode=AI;render();
    }
    private TextView aiBox(String content,int size) {
        TextView t=label(content,size,false);t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        t.setSingleLine(false);t.setMaxLines(5);t.setPadding(dp(12),dp(9),dp(12),dp(9));
        t.setBackground(bg(LAVENDER,8));return t;
    }
    private void renderAi() {
        panel.removeAllViews();
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(64));p.setMargins(dp(5),dp(6),dp(5),dp(7));
        TextView excerpt=aiBox(aiText.isBlank()?"Chọn một đoạn hoặc gõ nội dung trước khi dùng AI.":
            "Nội dung: "+aiText,13);
        panel.addView(excerpt,p);
        if(!aiResult.isBlank()) {
            TextView result=aiBox(aiResult,14);result.setTextIsSelectable(true);
            LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,dp(97));rp.setMargins(dp(5),0,dp(5),dp(7));panel.addView(result,rp);
            LinearLayout buttons=addRow();
            addKey(buttons,"Chèn kết quả",2,true,()->commitAi(false));
            if(aiSelected)addKey(buttons,"Thay đoạn chọn",2,true,()->commitAi(true));
            addKey(buttons,"Đóng",1,true,()->{mode=LETTERS;render();});
        } else {
            LinearLayout r1=addRow();
            addKey(r1,"Dịch sang Anh",1.5f,true,()->requestAi("Dịch văn bản sau sang tiếng Anh tự nhiên. Giữ nguyên ý nghĩa, tên riêng và dấu câu."));
            addKey(r1,"Dịch sang Việt",1.5f,true,()->requestAi("Dịch văn bản sau sang tiếng Việt tự nhiên. Giữ nguyên ý nghĩa, tên riêng và dấu câu."));
            LinearLayout r2=addRow();
            addKey(r2,"Viết gọn",1.5f,true,()->requestAi("Viết lại văn bản ngắn gọn, rõ nghĩa, giữ đúng ngôn ngữ gốc và thông tin."));
            addKey(r2,"Lịch sự hơn",1.5f,true,()->requestAi("Viết lại văn bản lịch sự, tự nhiên, giữ đúng ngôn ngữ gốc và thông tin."));
            LinearLayout r3=addRow();
            addKey(r3,"Quay về bàn phím",1,true,()->{mode=LETTERS;render();});
        }
    }
    private void requestAi(String instruction) {
        if(aiText.trim().isEmpty()) {Toast.makeText(this,"Chọn văn bản trước khi dùng AI.",Toast.LENGTH_SHORT).show();return;}
        final InputConnection connection=aiConnection;
        if(connection!=getCurrentInputConnection()) {Toast.makeText(this,"Ô nhập đã thay đổi. Hãy chọn lại văn bản.",Toast.LENGTH_SHORT).show();return;}
        panel.removeAllViews();
        TextView loading=aiBox("Đang xử lý… Không gửi phím gõ tự động.",14);
        panel.addView(loading,new LinearLayout.LayoutParams(-1,dp(110)));
        String content=aiText;
        io.execute(()->{
            String out,error=null;
            try {out=AiClient.run(getApplicationContext(),instruction,content);}
            catch(Exception ex) {out="";error=ex.getMessage();}
            final String result=out,problem=error;
            android.os.Handler handler=new android.os.Handler(getMainLooper());
            handler.post(()->{
                if(root==null || mode!=AI)return;
                if(problem!=null) {
                    aiResult="";renderAi();
                    Toast.makeText(this,problem.length()>150?problem.substring(0,150):problem,Toast.LENGTH_LONG).show();
                } else {aiResult=result;renderAi();}
            });
        });
    }
    private void commitAi(boolean replace) {
        if(aiResult.isEmpty() || aiConnection!=getCurrentInputConnection()) {
            Toast.makeText(this,"Ô nhập đã thay đổi, không thể chèn.",Toast.LENGTH_SHORT).show();return;
        }
        InputConnection ic=getCurrentInputConnection();if(ic==null)return;
        if(replace && aiSelected) {
            CharSequence selected=ic.getSelectedText(0);
            if(selected==null || !selected.toString().equals(aiText)) {
                Toast.makeText(this,"Đoạn chọn đã thay đổi, hãy thử lại.",Toast.LENGTH_LONG).show();return;
            }
            ic.commitText(aiResult,1);
        } else ic.commitText(aiResult,1);
        aiText="";aiResult="";mode=LETTERS;render();
    }
    private static final class InputMethodManagerSafe {
        static void showPicker(Context ctx) {
            android.view.inputmethod.InputMethodManager manager=(android.view.inputmethod.InputMethodManager)
                ctx.getSystemService(Context.INPUT_METHOD_SERVICE);
            if(manager!=null)manager.showInputMethodPicker();
        }
    }
}
