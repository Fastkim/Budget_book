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
    LinearLayout apps, pending;

    void show(String text) { Toast.makeText(this,text,Toast.LENGTH_LONG).show(); }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout view=new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        int margin=(int)(20*getResources().getDisplayMetrics().density);
        view.setPadding(margin,margin,margin,margin);
        ScrollView page=new ScrollView(this);
        page.addView(view);
        if(android.os.Build.VERSION.SDK_INT>=35) page.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            return insets;
        });
        setContentView(page);
        TextView help=new TextView(this);
        help.setText("차곡 · 거래 알림 기록\n\n알림 접근 권한은 다른 앱의 알림도 볼 수 있는 권한입니다. 아래에서 선택한 은행과 카드 앱만 처리합니다. 알림 원문은 보관하지 않으며 추출한 금액과 분류는 이 휴대폰에 저장됩니다. 연결하면 거래일·금액·분류·유형·기록 ID와 신한체크 가맹점명·시각·취소 여부를 Supabase로 전송합니다.\n신한체크 전액 취소는 30분 내 일치하는 승인이 한 건이면 반영합니다. 슈퍼SOL은 급여가 명시된 입금만 자동 기록해요. 다른 입출금은 아래에서 확인하세요.");
        view.addView(help);
        EditText key=new EditText(this);
        key.setHint("선택 · 차곡 기기 연결 코드");
        key.setInputType(129);
        key.setSaveEnabled(false);
        view.addView(key);
        Button link=new Button(this);
        link.setText("연결하고 미전송 기록 모두 업로드");
        link.setOnClickListener(v->{
            String value=key.getText().toString().trim();
            if(!value.matches("[A-Za-z0-9_-]{43}")) { show("연결 코드를 확인하세요."); return; }
            getSharedPreferences("device",0).edit().putString("key",value).remove("status").apply();
            key.setText("");
            Upload.enqueue(this);
            show("전송 예약됨 · 앱을 다시 열어 건수를 확인하세요.");
        });
        view.addView(link);
        Button stop=new Button(this);
        stop.setText("이 기기 자동 전송 중지");
        stop.setOnClickListener(v->{
            getSharedPreferences("device",0).edit().clear().apply();
            getSystemService(android.app.job.JobScheduler.class).cancel(1);
            show("전송 중지 · 차곡 웹에서도 기기 연결을 해제하세요.");
        });
        view.addView(stop);
        Button grant=new Button(this);
        grant.setText("알림 접근 설정 열기");
        grant.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
        view.addView(grant);
        count=new TextView(this);
        view.addView(count);
        pending=new LinearLayout(this);
        pending.setOrientation(LinearLayout.VERTICAL);
        view.addView(pending);
        Button export=new Button(this);
        export.setText("기록을 차곡 JSON으로 저장");
        export.setOnClickListener(v->startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
            .putExtra(Intent.EXTRA_TITLE,"chagok-phone.json"),1));
        view.addView(export);
        apps=new LinearLayout(this);
        apps.setOrientation(LinearLayout.VERTICAL);
        view.addView(apps);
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
    private final SharedPreferences.OnSharedPreferenceChangeListener listener=(prefs,name)->refresh();
    private void refresh() {
        SharedPreferences review=getSharedPreferences("review",0);
        SharedPreferences rows=getSharedPreferences("rows",0);
        Map<String,?> records=rows.getAll();
        pending.removeAllViews();
        int total=0;
        for(Map.Entry<String,?> entry:review.getAll().entrySet()) {
            String id=entry.getKey();
            if(records.containsKey(id) || "skip".equals(entry.getValue())) continue;
            try {
                JSONObject bank=new JSONObject((String)entry.getValue());
                boolean card=Listener.possibleCard(bank,records);
                boolean income=bank.getString("type").equals("income");
                String summary=bank.getString("date")+" "+bank.getString("_clock")+" · "+
                    String.format(Locale.KOREA,"%,d원",bank.getLong("amount"))+(income?" 입금":" 출금");
                String warning=card?"카드 승인 또는 취소와 겹칠 수 있어요.":"본인 계좌 이체와 카드대금은 제외하세요.";
                Button button=new Button(this);
                button.setText(summary+" · 확인하기\n"+warning);
                button.setOnClickListener(v->new android.app.AlertDialog.Builder(this)
                    .setTitle(summary).setMessage(warning+"\n제외하면 가계부와 백업에 포함되지 않아요.")
                    .setNegativeButton("나중에",null)
                    .setNeutralButton("합계에서 제외",(dialog,i)->review.edit().putString(id,"skip").apply())
                    .setPositiveButton(income?"기타 수입 기록":"기타 지출 기록",(dialog,i)->{
                        rows.edit().putString(id,Listener.clean(bank).toString()).apply();
                        review.edit().remove(id).apply();
                        Upload.enqueue(this);
                    }).show());
                pending.addView(button);
                total++;
            } catch(org.json.JSONException ignored) { show("확인할 내역을 읽지 못했어요."); }
            catch(Exception ignored) { show("거래 비교에 실패했어요."); }
        }
        count.setText("확인 대기 "+total+"건 · 저장 "+records.size()+"건 · 전송 "+getSharedPreferences("sent",0).getAll().size()+"건 "+getSharedPreferences("device",0).getString("status",""));
    }
    @Override protected void onPause() {
        for(String name:new String[]{"review","rows","sent","device"})
            getSharedPreferences(name,0).unregisterOnSharedPreferenceChangeListener(listener);
        super.onPause();
    }
    @Override protected void onResume() {
        super.onResume();
        Upload.enqueue(this);
        for(String name:new String[]{"review","rows","sent","device"})
            getSharedPreferences(name,0).registerOnSharedPreferenceChangeListener(listener);
        refresh();
    }
    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if(code!=1 || result!=RESULT_OK || data==null || data.getData()==null) return;
        try(OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")) {
            JSONArray rows=new JSONArray();
            for(Object value:getSharedPreferences("rows",0).getAll().values()) {
                JSONObject row=Listener.clean(new JSONObject((String)value));
                if(!row.optBoolean("cancelled")) rows.put(row);
            }
            JSONObject backup=new JSONObject().put("version",1).put("entries",rows);
            out.write(backup.toString().getBytes(StandardCharsets.UTF_8));
            show("저장했어요. 차곡 데이터 관리에서 가져오세요.");
        } catch(Exception e) { show("파일을 저장하지 못했어요."); }
    }
}