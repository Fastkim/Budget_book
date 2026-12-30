package io.fastkim.chagok;

import java.util.*;
import java.time.Instant;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class ShinhanTest {
    final long time=Instant.parse("2026-12-30T09:15:00Z").toEpochMilli();
    final Map<String,String> rows=new HashMap<>();
    JSONObject receive(String kind,String minute) throws Exception {
        String text="[신한체크"+kind+"] 예시(0000)\n- "+kind+"일시: 12/30 18:"+minute+
            "\n- "+kind+"금액: 700원\n- 가맹점명: 테스트 상점\n- 잔여금액: 9,999원";
        JSONObject row=Listener.shinhan(text,time,"test",rows);
        if(row!=null) rows.put(row.getString("id"),row.toString());
        return row;
    }
    @Test public void reversal() throws Exception {
        JSONObject a=receive("승인","11");
        assertEquals(700,a.getLong("amount"));
        assertEquals("테스트 상점 · 18:11",a.getString("note"));
        assertNull(receive("승인","11"));
        JSONObject b=receive("취소","12");
        assertEquals(a.getString("id"),b.getString("id"));
        assertTrue(b.getBoolean("cancelled"));
        assertFalse(Listener.clean(b).has("_group"));
        assertNull(receive("취소","12"));
        assertNull(receive("승인","11"));
    }
    @Test public void ambiguous() throws Exception {
        assertNull(receive("취소","10"));
        receive("승인","11");
        receive("승인","12");
        assertNull(receive("취소","13"));
        assertNull(Listener.parse("입금\n700원 선물하기 입출금(0000)",time,"test"));
        assertNull(Listener.parse("출금\n700원 선물하기 입출금(0000)",time,"test"));
    }
}