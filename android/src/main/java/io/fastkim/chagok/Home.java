package io.fastkim.chagok;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import androidx.browser.customtabs.CustomTabsIntent;
import org.json.JSONObject;
import java.util.*;

public class Home extends Activity {
    private static final int INK=0xff282038, PURPLE=0xff62418f, SOFT=0xfff7f4fc;
    private TextView status;
    private LinearLayout recent;

    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    private GradientDrawable shape(int color) {
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(18));
        return bg;
    }
    private LinearLayout section(LinearLayout parent,int bg) {
        LinearLayout group=new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setPadding(dp(18),dp(14),dp(18),dp(14));
        group.setBackground(shape(bg));
        add(parent,group,14);
        return group;
    }
    private void add(LinearLayout parent,View child,int margin) {
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        params.topMargin=dp(margin);
        parent.addView(child,params);
    }
    private TextView label(LinearLayout parent,String text,int size,int color,boolean bold) {
        TextView v=new TextView(this);
        v.setText(text);
        v.setTextColor(color);
        v.setTextSize(size);
        if(bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        if(size>=19 && android.os.Build.VERSION.SDK_INT>=28) v.setAccessibilityHeading(true);
        v.setLineSpacing(dp(2),1);
        add(parent,v,5);
        return v;
    }
    private void action(LinearLayout parent,String title,boolean primary,View.OnClickListener handler) {
        Button b=new Button(this);
        b.setAllCaps(false);
        b.setText(title);
        b.setTextSize(16);
        b.setTextColor(primary?Color.WHITE:PURPLE);
        b.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x336b5493),shape(primary?PURPLE:0xffeee8fa),null));
        b.setMinHeight(dp(52));
        b.setPadding(dp(12),dp(10),dp(12),dp(10));
        b.setOnClickListener(handler);
        add(parent,b,10);
    }
    private void open(String page) {
        Uri url=Uri.parse("https://fastkim.github.io/Budget_book/?galaxy="+page);
        try {
            new CustomTabsIntent.Builder().setShowTitle(true).setShareState(CustomTabsIntent.SHARE_STATE_OFF)
                .build().launchUrl(this,url);
        } catch(android.content.ActivityNotFoundException e) {
            Toast.makeText(this,"웹 브라우저를 설치해 주세요.",Toast.LENGTH_LONG).show();
        }
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView scroll=new ScrollView(this);
        scroll.setBackgroundColor(SOFT);
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18),dp(8),dp(18),dp(30));
        scroll.addView(body);
        if(android.os.Build.VERSION.SDK_INT>=35) scroll.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            return insets;
        });
        setContentView(scroll);
        label(body,"차곡",30,PURPLE,true);
        LinearLayout book=section(body,Color.WHITE);
        label(book,"나의 가계부",21,INK,true);
        label(book,"Google 계정으로 PC와 같은 기록을 확인해요.",14,0xff594f6d,false);
        action(book,"가계부 열기",true,v->open("dashboard"));
        action(book,"전체 내역",false,v->open("transactions"));
        action(book,"월별 · 연별 통계",false,v->open("statistics"));
        action(book,"데이터 관리 · 연결 코드",false,v->open("data"));
        LinearLayout phone=section(body,Color.WHITE);
        label(phone,"이 휴대폰의 거래 알림",20,INK,true);
        status=label(phone,"",15,INK,false);
        action(phone,"확인 대기 · 알림 설정",true,v->startActivity(new Intent(this,Main.class)));
        action(phone,"최근 알림 새로고침",false,v->refresh());
        recent=new LinearLayout(this);
        recent.setOrientation(LinearLayout.VERTICAL);
        add(phone,recent,6);
        label(body,"휴대폰 알림 목록과 클라우드 기록은 다를 수 있어요. 가계부에서 최신 내역을 확인하세요.",13,0xff594f6d,false);
    }
    @Override protected void onResume() { super.onResume(); refresh(); }
    private void refresh() {
        Map<String,?> rows=getSharedPreferences("rows",0).getAll();
        int pending=0;
        for(Map.Entry<String,?> e:getSharedPreferences("review",0).getAll().entrySet())
            if(!rows.containsKey(e.getKey())&&!"skip".equals(e.getValue())) pending++;
        boolean linked=getSharedPreferences("device",0).contains("key");
        status.setText((linked?"연결 코드 등록됨":"자동 전송 꺼짐")+"  ·  확인 대기 "+pending+"건");
        recent.removeAllViews();
        ArrayList<JSONObject> items=new ArrayList<>();
        for(Object value:rows.values()) try {items.add(new JSONObject((String)value));}catch(org.json.JSONException ignored){}
        items.sort(Comparator.comparing((JSONObject o)->o.optString("date")).thenComparingLong(o->o.optLong("_minute")).reversed());
        if(items.isEmpty()) label(recent,"아직 기록된 거래 알림이 없어요.",14,0xff594f6d,false);
        for(JSONObject o:items.subList(0,Math.min(5,items.size()))) {
            String kind=o.optBoolean("cancelled")?"취소":"income".equals(o.optString("type"))?"수입":"지출";
            label(recent,o.optString("date")+"  ·  "+kind+"  "+String.format(Locale.KOREA,"%,d원",o.optLong("amount")),15,INK,true);
            label(recent,o.optString("note"),14,0xff594f6d,false);
        }
    }
}
