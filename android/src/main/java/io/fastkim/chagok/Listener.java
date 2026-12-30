package io.fastkim.chagok;

import android.app.Notification;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import java.util.regex.*;
import org.json.JSONObject;

public class Listener extends NotificationListenerService {
    static final Pattern MONEY = Pattern.compile("(?<![\\d,])([1-9]\\d{0,2}(?:,\\d{3})+|[1-9]\\d{0,11})\\s*원");
    static final Pattern SKIP = Pattern.compile("인증|비밀번호|OTP|취소|거절|실패|예정|환불|해외|한도|광고|이체|카드대금|출금|포인트|적립|요청|대출|안내|이벤트|할인|미승인|보류|자동납부",Pattern.CASE_INSENSITIVE);
    static JSONObject parse(String text,long time,String source) throws Exception {
        if (SKIP.matcher(text).find()) return null;
        boolean income = text.contains("입금") && (text.contains("월급") || text.contains("급여"));
        boolean expense = text.contains("승인") && !text.contains("입금");
        if (!income && !expense) return null;
        Matcher amounts=MONEY.matcher(text.split("잔액|누적|잔고",2)[0]);
        if (!amounts.find()) return null;
        long amount=Long.parseLong(amounts.group(1).replace(",",""));
        if (amounts.find() || amount>999999999999L) return null;
        String category=income?"salary":"other";
        if (expense) {
            if (text.matches("(?s).*(스타벅스|커피|카페|투썸).*")) category="cafe";
            else if(text.matches("(?s).*(주유|교통|택시|철도).*")) category="transport";
            else if(text.matches("(?s).*(쿠팡|쇼핑|마트).*")) category="shopping";
            else if(text.matches("(?s).*(약국|병원|의원).*")) category="health";
            else if(text.matches("(?s).*(식당|배달|김밥|치킨).*")) category="food";
        }
        String date=Instant.ofEpochMilli(time).atZone(ZoneId.of("Asia/Seoul")).toLocalDate().toString();
        String id=UUID.nameUUIDFromBytes((source+"|"+time+"|"+amount).getBytes(StandardCharsets.UTF_8)).toString();
        return new JSONObject().put("id",id).put("type",income?"income":"expense")
            .put("amount",amount).put("date",date).put("category",category)
            .put("payment",income?"transfer":"card").put("note",income?"급여 입금":"카드 승인");
    }

    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        if(!getSharedPreferences("apps",0).getBoolean(sbn.getPackageName(),false)) return;
        Notification n=sbn.getNotification();
        if ((n.flags & (Notification.FLAG_GROUP_SUMMARY|Notification.FLAG_ONGOING_EVENT))!=0) return;
        CharSequence body=n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if(body==null) body=n.extras.getCharSequence(Notification.EXTRA_TEXT);
        if(body==null) return;
        String title=String.valueOf(n.extras.getCharSequence(Notification.EXTRA_TITLE,""));
        try {
            JSONObject row=parse(title+"\n"+body,sbn.getPostTime(),sbn.getKey());
            if(row!=null) {
                getSharedPreferences("rows",0).edit().putString(row.getString("id"),row.toString()).apply();
                Upload.enqueue(this);
            }
        } catch(Exception ignored) { /* Never log financial notification text. */ }
    }
}