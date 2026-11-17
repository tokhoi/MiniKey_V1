package com.minikey.ime;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Only invoked by an explicit user tap. Never captures keystrokes or sends automatic requests. */
public final class AiClient {
    private AiClient() {}
    public static String run(Context context,String instruction,String input) throws Exception {
        if(input==null || input.trim().isEmpty()) throw new IllegalArgumentException("Hãy chọn hoặc nhập đoạn văn bản trước.");
        if(input.length()>2400) throw new IllegalArgumentException("Văn bản tối đa 2400 ký tự.");
        String apiKey=SecureApiKey.read(context);
        if(apiKey==null || apiKey.isBlank()) throw new IllegalStateException("Chưa thiết lập OpenAI API key trong MiniKey.");
        String model=context.getSharedPreferences("minikey",Context.MODE_PRIVATE).getString("model","gpt-6-luna");
        JSONObject payload=new JSONObject();
        payload.put("model",model);
        payload.put("instructions",instruction+" Trả về đúng nội dung kết quả, không giải thích và không thêm dấu ngoặc kép.");
        payload.put("input",input);
        payload.put("store",false);
        payload.put("max_output_tokens",512);
        HttpURLConnection conn=(HttpURLConnection)new URL("https://api.openai.com/v1/responses").openConnection();
        conn.setRequestMethod("POST");conn.setConnectTimeout(12000);conn.setReadTimeout(25000);
        conn.setRequestProperty("Authorization","Bearer "+apiKey);
        conn.setRequestProperty("Content-Type","application/json; charset=utf-8");
        conn.setDoOutput(true);
        try {
            try(OutputStream out=conn.getOutputStream()) {out.write(payload.toString().getBytes(StandardCharsets.UTF_8));}
            int status=conn.getResponseCode();
            InputStream response=status>=200 && status<300?conn.getInputStream():conn.getErrorStream();
            byte[] bytes=readLimited(response,512*1024);
            JSONObject result=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
            if(status<200 || status>=300) {
                String msg=result.optJSONObject("error")!=null?result.optJSONObject("error").optString("message",""):"";
                throw new IllegalStateException("OpenAI HTTP "+status+(msg.isEmpty()?"":": "+msg.substring(0,Math.min(160,msg.length()))));
            }
            // Responses HTTP JSON: output[].content[].{type:output_text,text:...}
            StringBuilder text=new StringBuilder();
            JSONArray output=result.optJSONArray("output");
            if(output!=null) for(int i=0;i<output.length();i++) {
                JSONObject message=output.optJSONObject(i);if(message==null) continue;
                JSONArray contents=message.optJSONArray("content");if(contents==null) continue;
                for(int j=0;j<contents.length();j++) {
                    JSONObject content=contents.optJSONObject(j);
                    if(content!=null && "output_text".equals(content.optString("type"))) {
                        if(text.length()>0) text.append('\n');
                        text.append(content.optString("text",""));
                    }
                }
            }
            if(text.length()==0) throw new IllegalStateException("API không trả về văn bản. Hãy thử lại.");
            return text.toString().trim();
        } finally {conn.disconnect();}
    }
    private static byte[] readLimited(InputStream stream,int max) throws Exception {
        if(stream==null) return "{}".getBytes(StandardCharsets.UTF_8);
        try(InputStream in=stream;ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            byte[] b=new byte[8192];int n;
            while((n=in.read(b))!=-1) {
                if(out.size()+n>max) throw new IllegalStateException("Phản hồi quá dài.");
                out.write(b,0,n);
            }
            return out.toByteArray();
        }
    }
}
