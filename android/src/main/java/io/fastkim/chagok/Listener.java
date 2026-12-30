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


    private static String field(String text,String label) {
        Matcher m=Pattern.compile("(?m)^\\s*-?[ \\t]*"+label+"[ \\t]*[:：][ \\t]*([^\\r\\n]+)$").matcher(text);
        if(!m.find()) return "";
        String value=m.group(1).trim();
        return m.find() ? "" : value;
    }
    static JSONObject shinhan(String text,long time,String pkg,java.util.Map<String,?> saved) throws Exception {
        Matcher header=Pattern.compile("\\[신한체크(승인|취소)\\][^\\r\\n]*?\\((\\d{4})\\)").matcher(text);
        if(!header.find() || text.contains("부분취소")) return null;
        String action=header.group(1), last=header.group(2);
        if(header.find()) return null;
        String merchant=field(text,"가맹점명");
        String when=field(text,action+"일시");
        Matcher price=MONEY.matcher(field(text,action+"금액"));
        if(!price.matches() || merchant.isEmpty() || merchant.length()>90 ||
           !when.matches("\\d{2}/\\d{2} \\d{2}:\\d{2}")) return null;
        long amount=Long.parseLong(price.group(1).replace(",",""));
        if(amount>999999999999L) return null;
        ZoneId zone=ZoneId.of("Asia/Seoul");
        java.time.ZonedDateTime posted=Instant.ofEpochMilli(time).atZone(zone);
        int year=posted.getYear();
        if(when.startsWith("12/") && posted.getMonthValue()==1) year--;
        java.time.LocalDateTime dt=java.time.LocalDateTime.parse(year+"-"+when.replace('/','-').replace(' ','T'));
        long minute=dt.atZone(zone).toEpochSecond()/60;
        if(Math.abs(minute-time/60000)>1440) return null;
        String group=UUID.nameUUIDFromBytes((pkg+"|"+last+"|"+merchant+"|"+amount).getBytes(StandardCharsets.UTF_8)).toString();
        String id=UUID.nameUUIDFromBytes((group+"|"+minute).getBytes(StandardCharsets.UTF_8)).toString();
        if(action.equals("취소")) {
            JSONObject match=null;
            for(Object value:saved.values()) {
                JSONObject candidate=new JSONObject((String)value);
                if(!group.equals(candidate.optString("_group"))) continue;
                long delta=minute-candidate.getLong("_minute");
                if(delta<0 || delta>30) continue;
                if(candidate.optLong("_cancelMinute",-1)==minute) return null;
                if(candidate.optBoolean("cancelled")) continue;
                if(match!=null) return null;
                match=candidate;
            }
            return match==null ? null : match.put("cancelled",true).put("_cancelMinute",minute);
        }
        if(saved.containsKey(id)) return null;
        String cat=merchant.matches(".*(커피|카페|스타벅스).*")?"cafe":
            merchant.matches(".*(주유|택시|철도).*")?"transport":
            merchant.matches(".*(쇼핑|마트|쿠팡).*")?"shopping":"other";
        return new JSONObject().put("id",id).put("date",dt.toLocalDate().toString()).put("type","expense")
            .put("amount",amount).put("payment","card").put("category",cat)
            .put("note",merchant+" · "+when.substring(6)).put("_group",group).put("_minute",minute);
    }

    // Parse only the selected banking app's structured transfer alert.
    static JSONObject bank(String text,long time,String pkg) throws Exception {
        String normalized=text.trim().replaceAll("\\s+"," ");
        Matcher m=Pattern.compile("^(입금|출금) ([0-9,]+) *원 (.{1,80}?) 입출금\\((\\d{4})\\) (\\d{2}\\.\\d{2} \\d{2}:\\d{2})$").matcher(normalized);
        if(!m.matches() || !MONEY.matcher(m.group(2)+"원").matches()) return null;
        long amount=Long.parseLong(m.group(2).replace(",",""));
        if(amount>999999999999L) return null;
        String label=m.group(3);
        if(label.matches(".*(OTP|비밀번호|인증번호|예정|실패|거절|광고).*")) return null;
        boolean income=m.group(1).equals("입금");
        boolean salary=income && label.matches("(?:[0-9]{1,2}월 *)?(?:월급|급여|급여이체|급여입금|월급입금)");
        String when=m.group(5);
        ZoneId zone=ZoneId.of("Asia/Seoul");
        java.time.ZonedDateTime posted=Instant.ofEpochMilli(time).atZone(zone);
        int year=posted.getYear()-(when.startsWith("12.") && posted.getMonthValue()==1?1:0);
        java.time.LocalDateTime dt=java.time.LocalDateTime.parse(year+"-"+when.replace('.','-').replace(' ','T'));
        long minute=dt.atZone(zone).toEpochSecond()/60;
        if(Math.abs(minute-time/60000)>1440) return null;
        String id=UUID.nameUUIDFromBytes((pkg+"|"+year+"|"+normalized).getBytes(StandardCharsets.UTF_8)).toString();
        return new JSONObject().put("id",id).put("date",dt.toLocalDate().toString())
            .put("type",income?"income":"expense").put("amount",amount)
            .put("category",salary?"salary":income?"other-income":"other")
            .put("payment","transfer").put("note",salary?"급여 입금":income?"계좌 입금":"계좌 출금")
            .put("_minute",minute).put("_clock",when.substring(6));
    }

    static boolean possibleCard(JSONObject bank,java.util.Map<String,?> rows) throws Exception {
        boolean deposit=bank.getString("type").equals("income");
        for(Object raw:rows.values()) {
            JSONObject card=new JSONObject((String)raw);
            if(!card.has("_group") || card.getLong("amount")!=bank.getLong("amount")) continue;
            String key=deposit?"_cancelMinute":"_minute";
            if(card.has(key) && Math.abs(bank.getLong("_minute")-card.getLong(key))<=3) return true;
        }
        return false;
    }

    static JSONObject clean(JSONObject row) {
        row.remove("_clock"); row.remove("_group"); row.remove("_minute"); row.remove("_cancelMinute");
        return row;
    }

    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        if(!getSharedPreferences("apps",0).getBoolean(sbn.getPackageName(),false)) return;
        Notification n=sbn.getNotification();
        if ((n.flags & (Notification.FLAG_GROUP_SUMMARY|Notification.FLAG_ONGOING_EVENT))!=0) return;
        CharSequence body=n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if(body==null) {
            CharSequence[] lines=n.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
            body=lines==null? n.extras.getCharSequence(Notification.EXTRA_TEXT):String.join("\n",lines);
        }
        if(body==null) return;
        String title=String.valueOf(n.extras.getCharSequence(Notification.EXTRA_TITLE,""));
        try {
            String text=title+"\n"+body;
            if(title.trim().equals("입금") || title.trim().equals("출금") || text.contains("입출금(")) {
                JSONObject bankRow=bank(text,sbn.getPostTime(),sbn.getPackageName());
                if(bankRow==null) return;
                String id=bankRow.getString("id");
                android.content.SharedPreferences rows=getSharedPreferences("rows",0);
                android.content.SharedPreferences review=getSharedPreferences("review",0);
                if(rows.contains(id)||review.contains(id)) return;
                if(bankRow.getString("category").equals("salary")) {
                    rows.edit().putString(id,clean(bankRow).toString()).apply();
                    Upload.enqueue(this);
                } else review.edit().putString(id,bankRow.toString()).apply();
                return;
            }
            JSONObject row=text.contains("[신한체크")
                ? shinhan(text,sbn.getPostTime(),sbn.getPackageName(),getSharedPreferences("rows",0).getAll())
                : parse(text,sbn.getPostTime(),sbn.getKey());
            if(row!=null) {
                getSharedPreferences("rows",0).edit().putString(row.getString("id"),row.toString()).apply();
                Upload.enqueue(this);
            }
        } catch(Exception ignored) { /* Never log financial notification text. */ }
    }
}