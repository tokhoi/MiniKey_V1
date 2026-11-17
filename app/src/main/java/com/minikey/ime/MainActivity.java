package com.minikey.ime;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Single-screen configuration UI. No analytics, login, or advertising. */
public class MainActivity extends Activity {
    private static final int PICK_IMAGES=10, PICK_ZIP=11;
    private static final int INK=Color.rgb(28,37,67), PRIMARY=Color.rgb(82,103,223);
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private StickerRepository stickers;
    private SharedPreferences settings;
    private LinearLayout content, stickerList;
    private TextView countLabel;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        stickers=new StickerRepository(this);
        settings=getSharedPreferences("minikey",MODE_PRIVATE);
        render();
    }
    private int dp(float value) {return (int)(getResources().getDisplayMetrics().density*value+0.5f);}
    private GradientDrawable rounded(int fill,int radius) {
        GradientDrawable b=new GradientDrawable();b.setColor(fill);b.setCornerRadius(dp(radius));return b;
    }
    private TextView text(String value,int sp,boolean bold) {
        TextView v=new TextView(this);v.setText(value);v.setTextSize(sp);v.setTextColor(INK);
        if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        v.setLineSpacing(dp(2),1f);return v;
    }
    private void gap(int h) {View v=new View(this);content.addView(v,new LinearLayout.LayoutParams(1,dp(h)));}
    private Button button(String label,boolean primary,View.OnClickListener listener) {
        Button b=new Button(this);b.setText(label);b.setTextAllCaps(false);b.setTextSize(14);
        b.setTextColor(primary?Color.WHITE:INK);
        b.setBackground(rounded(primary?PRIMARY:Color.rgb(238,242,252),15));
        b.setPadding(dp(15),dp(10),dp(15),dp(10));b.setOnClickListener(listener);
        return b;
    }
    private void addButton(String value,boolean primary,View.OnClickListener action) {
        Button b=button(value,primary,action);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(48));
        lp.bottomMargin=dp(8);content.addView(b,lp);
    }
    private TextView section(String title) {
        TextView v=text(title,18,true);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(9);p.bottomMargin=dp(10);content.addView(v,p);return v;
    }
    private void render() {
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);scroll.setBackgroundColor(Color.rgb(248,250,255));
        content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20),dp(24),dp(20),dp(36));scroll.addView(content);
        setContentView(scroll);
        TextView name=text("⌨  MiniKey",28,true);name.setTextColor(PRIMARY);content.addView(name);
        TextView subtitle=text("Bàn phím nhẹ, sticker của bạn, AI khi cần.",14,false);
        subtitle.setTextColor(Color.rgb(92,101,121));content.addView(subtitle);gap(18);
        section("1. Bắt đầu");
        addButton("Bật MiniKey trong cài đặt",true,v->startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        addButton("Chọn MiniKey làm bàn phím",false,v->{
            InputMethodManager input=(InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE);
            input.showInputMethodPicker();
        });
        section("2. Thư viện sticker");
        TextView description=text("Nhập PNG/WebP hoặc ZIP. Nhấn vào ảnh để đặt tên, gắn yêu thích hoặc xóa. Gợi ý sticker theo tên ảnh khi gõ.",13,false);
        content.addView(description);gap(10);
        countLabel=text("",13,true);content.addView(countLabel);gap(7);
        LinearLayout actions=new LinearLayout(this);actions.setOrientation(LinearLayout.HORIZONTAL);
        Button pics=button("＋  Nhập hình",true,v->pickImages());
        Button zip=button("Nhập ZIP",false,v->pickZip());
        LinearLayout.LayoutParams a=new LinearLayout.LayoutParams(0,dp(47),1);
        a.rightMargin=dp(8);actions.addView(pics,a);
        actions.addView(zip,new LinearLayout.LayoutParams(0,dp(47),1));content.addView(actions);gap(12);
        stickerList=new LinearLayout(this);stickerList.setOrientation(LinearLayout.VERTICAL);
        content.addView(stickerList);
        updateStickers();
        section("3. Tùy chọn gõ");
        android.widget.Switch viSwitch=new android.widget.Switch(this);viSwitch.setText("Telex tiếng Việt mặc định");
        viSwitch.setTextColor(INK);viSwitch.setChecked(settings.getBoolean("vietnamese",true));
        viSwitch.setOnCheckedChangeListener((b,c)->settings.edit().putBoolean("vietnamese",c).apply());
        content.addView(viSwitch);gap(7);
        android.widget.Switch haptic=new android.widget.Switch(this);haptic.setText("Rung nhẹ khi chạm phím");haptic.setTextColor(INK);
        haptic.setChecked(settings.getBoolean("haptic",false));
        haptic.setOnCheckedChangeListener((b,c)->settings.edit().putBoolean("haptic",c).apply());content.addView(haptic);gap(7);
        android.widget.Switch suggestion=new android.widget.Switch(this);suggestion.setText("Gợi ý từ / sticker ngoại tuyến");suggestion.setTextColor(INK);
        suggestion.setChecked(settings.getBoolean("suggestions",true));
        suggestion.setOnCheckedChangeListener((b,c)->settings.edit().putBoolean("suggestions",c).apply());content.addView(suggestion);gap(7);
        TextView keyHeight=text("Chiều cao phím: "+settings.getInt("key_height",49)+" dp",13,false);content.addView(keyHeight);
        SeekBar height=new SeekBar(this);height.setMax(18);height.setProgress(settings.getInt("key_height",49)-42);
        height.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b,int value,boolean user) {
                int d=42+value;keyHeight.setText("Chiều cao phím: "+d+" dp");if(user)settings.edit().putInt("key_height",d).apply();
            }
            public void onStartTrackingTouch(SeekBar b) {}
            public void onStopTrackingTouch(SeekBar b) {}
        });content.addView(height);
        section("4. AI và dịch (tùy chọn)");
        TextView caution=text("Chỉ gửi đoạn văn bạn chọn khi bấm Dịch hoặc AI. API key được mã hóa bằng Android Keystore. ChatGPT Plus không cấp API key và API được tính phí riêng.",13,false);
        content.addView(caution);gap(10);
        TextView status=text(SecureApiKey.configured(this)?"● Đã lưu API key trên thiết bị":"○ Chưa thêm API key",13,true);
        content.addView(status);gap(8);
        EditText key=new EditText(this);key.setSingleLine(true);key.setTextSize(14);
        key.setHint("Nhập OpenAI API key (sk-...)");
        key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setBackground(rounded(Color.WHITE,12));key.setPadding(dp(13),dp(13),dp(13),dp(13));
        content.addView(key,new LinearLayout.LayoutParams(-1,dp(49)));gap(8);
        addButton("Lưu khóa API",true,v->{
            String value=key.getText().toString().trim();
            if(value.isEmpty()) {Toast.makeText(this,"Nhập khóa API trước.",Toast.LENGTH_SHORT).show();return;}
            try {SecureApiKey.save(this,value);key.setText("");status.setText("● Đã lưu API key trên thiết bị");
                Toast.makeText(this,"Đã lưu khóa mã hóa",Toast.LENGTH_SHORT).show();}
            catch(Exception e) {Toast.makeText(this,"Không lưu được khóa: "+e.getClass().getSimpleName(),Toast.LENGTH_LONG).show();}
        });
        addButton("Xóa khóa API",false,v->{
            try {SecureApiKey.save(this,"");status.setText("○ Chưa thêm API key");}
            catch(Exception e){Toast.makeText(this,"Không xóa được khóa",Toast.LENGTH_SHORT).show();}
        });
        TextView modelLabel=text("Model API (mặc định gpt-6-luna):",13,false);content.addView(modelLabel);
        EditText model=new EditText(this);model.setSingleLine(true);model.setTextSize(14);
        model.setText(settings.getString("model","gpt-6-luna"));model.setSelectAllOnFocus(true);
        content.addView(model,new LinearLayout.LayoutParams(-1,dp(48)));gap(7);
        addButton("Lưu tên model",false,v->{
            String m=model.getText().toString().trim();
            if(!m.matches("[a-zA-Z0-9._-]{1,60}")) {Toast.makeText(this,"Model ID không hợp lệ",Toast.LENGTH_SHORT).show();return;}
            settings.edit().putString("model",m).apply();
            Toast.makeText(this,"Đã lưu model",Toast.LENGTH_SHORT).show();
        });
        gap(15);
        TextView privacy=text("Bản thử nghiệm 0.1 · Không có đăng nhập, quảng cáo hay phân tích hành vi. Không dùng làm bàn phím chính cho thông tin nhạy cảm trước khi kiểm thử và rà soát mã nguồn.",12,false);
        privacy.setTextColor(Color.rgb(97,108,130));content.addView(privacy);
    }
    private void updateStickers() {
        if(stickerList==null)return;
        List<StickerRepository.Sticker> all=stickers.all();
        countLabel.setText("Đang có "+all.size()+" sticker");
        stickerList.removeAllViews();
        if(all.isEmpty()) {
            TextView hint=text("Chưa có sticker. Hãy nhập từ Thư viện ảnh hoặc file ZIP.",13,false);
            hint.setTextColor(Color.GRAY);stickerList.addView(hint);return;
        }
        int rowCount=(all.size()+3)/4;
        for(int row=0;row<Math.min(rowCount,12);row++) {
            LinearLayout line=new LinearLayout(this);line.setOrientation(LinearLayout.HORIZONTAL);
            for(int col=0;col<4;col++) {
                int i=row*4+col;
                if(i>=all.size()) break;
                StickerRepository.Sticker sticker=all.get(i);
                LinearLayout tile=new LinearLayout(this);tile.setOrientation(LinearLayout.VERTICAL);tile.setGravity(Gravity.CENTER);
                tile.setPadding(dp(3),dp(4),dp(3),dp(5));tile.setBackground(rounded(Color.WHITE,12));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(98),1);lp.setMargins(dp(2),dp(2),dp(2),dp(2));
                line.addView(tile,lp);
                ImageView img=new ImageView(this);img.setImageBitmap(StickerRepository.thumbnail(sticker.file,128));
                img.setScaleType(ImageView.ScaleType.FIT_CENTER);tile.addView(img,new LinearLayout.LayoutParams(-1,dp(63)));
                TextView label=text((sticker.favorite?"★ ":"")+sticker.name,10,false);label.setSingleLine(true);label.setEllipsize(android.text.TextUtils.TruncateAt.END);
                tile.addView(label);tile.setOnClickListener(v->editSticker(sticker));
            }
            stickerList.addView(line);
        }
        if(rowCount>12) {
            TextView additional=text("Đang hiển thị 48 hình đầu trong Cài đặt; tất cả hình vẫn có trong bàn phím.",12,false);
            stickerList.addView(additional);
        }
    }
    private void editSticker(StickerRepository.Sticker s) {
        String[] options={"Đổi tên / từ khóa",s.favorite?"Bỏ yêu thích":"Đánh dấu yêu thích","Xóa sticker"};
        new AlertDialog.Builder(this).setTitle(s.name).setItems(options,(dialog,index)->{
            if(index==0) {
                EditText name=new EditText(this);name.setSingleLine(true);name.setText(s.name);name.selectAll();
                new AlertDialog.Builder(this).setTitle("Tên và từ khóa sticker").setView(name)
                    .setPositiveButton("Lưu",(d,w)->{stickers.rename(s.id,name.getText().toString());updateStickers();})
                    .setNegativeButton("Hủy",null).show();
            } else if(index==1) {stickers.favorite(s.id,!s.favorite);updateStickers();}
            else new AlertDialog.Builder(this).setMessage("Xóa "+s.name+"?")
                .setPositiveButton("Xóa",(d,w)->{stickers.remove(s.id);updateStickers();})
                .setNegativeButton("Hủy",null).show();
        }).show();
    }
    private void pickImages() {
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("image/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
        intent.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/png","image/webp"});
        startActivityForResult(intent,PICK_IMAGES);
    }
    private void pickZip() {
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("application/zip");
        intent.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/zip","application/x-zip-compressed","application/octet-stream"});
        startActivityForResult(intent,PICK_ZIP);
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK || data==null)return;
        if(request!=PICK_IMAGES && request!=PICK_ZIP)return;
        List<Uri> uris=new ArrayList<>();
        if(data.getData()!=null)uris.add(data.getData());
        ClipData clip=data.getClipData();if(clip!=null)
            for(int i=0;i<clip.getItemCount();i++)uris.add(clip.getItemAt(i).getUri());
        if(uris.isEmpty())return;
        countLabel.setText("Đang nhập sticker...");
        io.execute(()->{
            int count=0,failed=0;
            for(Uri uri:uris) {
                try(InputStream input=getContentResolver().openInputStream(uri)) {
                    if(input==null) {failed++;continue;}
                    if(request==PICK_ZIP)count+=stickers.importZip(input);
                    else if(stickers.importImage(input,displayName(uri))) count++;
                    else failed++;
                } catch(Exception e) {failed++;}
            }
            final int good=count,bad=failed;
            runOnUiThread(()->{
                updateStickers();
                Toast.makeText(this,"Đã nhập "+good+" sticker"+(bad>0?", bỏ qua "+bad:""),Toast.LENGTH_LONG).show();
            });
        });
    }
    private String displayName(Uri uri) {
        String name=uri.getLastPathSegment();
        try(android.database.Cursor c=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if(c!=null&&c.moveToFirst())name=c.getString(0);
        } catch(Exception ignored) {}
        return name==null?"Sticker":name;
    }
    @Override protected void onDestroy() {io.shutdown();super.onDestroy();}
}
