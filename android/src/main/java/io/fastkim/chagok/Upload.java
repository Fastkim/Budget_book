package io.fastkim.chagok;

import android.app.job.*;
import android.content.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.io.*;
import org.json.*;

public class Upload extends JobService {
    private volatile Thread worker;
    static void enqueue(Context c) {
        if(c.getSharedPreferences("device",0).getString("key","").isEmpty()) return;
        c.getSystemService(JobScheduler.class).schedule(new JobInfo.Builder(1,new ComponentName(c,Upload.class))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build());
    }
    @Override public boolean onStartJob(JobParameters params) {
        worker=new Thread(()->{
            boolean retry=false;
            try {
                SharedPreferences settings=getSharedPreferences("device",0);
                SharedPreferences sent=getSharedPreferences("sent",0);
                String key=settings.getString("key","");
                for(java.util.Map.Entry<String,?> row:getSharedPreferences("rows",0).getAll().entrySet()) {
                    if(worker!=Thread.currentThread() || key.isEmpty() || !key.equals(settings.getString("key",""))) break;
                    JSONObject payload=Listener.clean(new JSONObject((String)row.getValue()));
                    boolean cancelled=payload.optBoolean("cancelled");
                    if(sent.contains(row.getKey()) && sent.getBoolean(row.getKey(),false)==!cancelled) continue;
                    int status=post(key,payload);
                    if(status>=200 && status<300) sent.edit().putBoolean(row.getKey(),!cancelled).apply();
                    else {
                        retry=status>=500 || status==429;
                        settings.edit().putString("status","전송 오류 "+status+" · 연결 코드를 확인하세요.").apply();
                        break;
                    }
                }
            } catch(Exception ignored) { retry=true; }
            if(worker==Thread.currentThread()) jobFinished(params,retry);
        });
        worker.start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters params) {
        worker=null;
        return true;
    }
    private int post(String key,JSONObject row) throws Exception {
        HttpURLConnection http=(HttpURLConnection)new URL("https://ptoqbpkbmnbazhwnrctw.supabase.co/rest/v1/rpc/chagok_receive").openConnection();
        try {
            http.setConnectTimeout(10000);
            http.setReadTimeout(15000);
            http.setInstanceFollowRedirects(false);
            http.setRequestMethod("POST");
            http.setRequestProperty("apikey","sb_publishable_y_egeP9tFY_TiV8GnOFUIQ_aI6GKAjY");
            http.setRequestProperty("Content-Type","application/json");
            http.setDoOutput(true);
            try(OutputStream out=http.getOutputStream()) {
                out.write(new JSONObject().put("secret",key).put("event",row).toString().getBytes(StandardCharsets.UTF_8));
            }
            return http.getResponseCode();
        } finally { http.disconnect(); }
    }
}