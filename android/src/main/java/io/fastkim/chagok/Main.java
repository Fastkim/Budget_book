package io.fastkim.chagok;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.*;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

public class Main extends Activity {
    TextView count;
    LinearLayout apps;

    void show(String text) { Toast.makeText(this,text,Toast.LENGTH_LONG).show(); }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout view=new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        int margin=(int)(20*getResources().getDisplayMetrics().density);
        view.setPadding(margin,margin,margin,margin);
        setContentView(view);
        TextView help=new TextView(this);
        help.setText("차곡 · 거래 알림 기록\n\n알림 접근 권한은 다른 앱의 알림도 볼 수 있는 권한입니다. 아래에서 선택한 은행과 카드 앱만 처리합니다. 알림 원문은 보관하지 않으며 추출한 금액과 분류는 이 휴대폰에 저장됩니다.\n카드 승인과 급여 입금만 지원합니다. 같은 결제에 대해 한 앱만 선택하세요.");
        view.addView(help);
        Button grant=new Button(this);
        grant.setText("알림 접근 설정 열기");
        grant.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
        view.addView(grant);
        count=new TextView(this);
        view.addView(count);
        Button export=new Button(this);
        export.setText("기록을 차곡 JSON으로 저장");
        export.setOnClickListener(v->startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
            .putExtra(Intent.EXTRA_TITLE,"chagok-phone.json"),1));
        view.addView(export);
        ScrollView scroll=new ScrollView(this);
        view.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        apps=new LinearLayout(this);
        apps.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(apps);
        PackageManager pm=getPackageManager();
        List<ResolveInfo> list=pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0);
        list.sort(new ResolveInfo.DisplayNameComparator(pm));
        SharedPreferences prefs=getSharedPreferences("apps",0);
        Set<String> seen=new HashSet<>();
        for(ResolveInfo info:list) {
            String pkg=info.activityInfo.packageName;
            if(!seen.add(pkg)||pkg.equals(getPackageName())) continue;
            CheckBox item=new CheckBox(this);
            item.setText(info.loadLabel(pm)+"\n"+pkg);
            item.setChecked(prefs.getBoolean(pkg,false));
            item.setOnCheckedChangeListener((v,checked)->prefs.edit().putBoolean(pkg,checked).apply());
            apps.addView(item);
        }
    }
    @Override protected void onResume() {
        super.onResume();
        count.setText("휴대폰에 저장한 기록 "+getSharedPreferences("rows",0).getAll().size()+"건");
    }
    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if(code!=1 || result!=RESULT_OK || data==null || data.getData()==null) return;
        try(OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")) {
            JSONArray rows=new JSONArray();
            for(Object value:getSharedPreferences("rows",0).getAll().values()) rows.put(new JSONObject((String)value));
            JSONObject backup=new JSONObject().put("version",1).put("entries",rows);
            out.write(backup.toString().getBytes(StandardCharsets.UTF_8));
            show("저장했어요. 차곡 데이터 관리에서 가져오세요.");
        } catch(Exception e) { show("파일을 저장하지 못했어요."); }
    }
}