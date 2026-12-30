package io.fastkim.chagok;

import java.util.*;
import java.time.Instant;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class BankTest {
    final long time=Instant.parse("2026-12-30T09:15:00Z").toEpochMilli();
    private JSONObject parse(String title,String label) throws Exception {
        return Listener.bank(title+"\n1,900원 "+label+" 입출금(0000)\n12.30 18:14",time,"sample");
    }
    @Test public void transferReview() throws Exception {
        JSONObject out=parse("출금","테스트");
        assertEquals("transfer",out.getString("payment"));
        assertEquals(1900,out.getInt("amount"));
        assertEquals("expense",out.getString("type"));
        assertEquals(out.getString("id"),parse("출금","테스트").getString("id"));
        JSONObject in=parse("입금","테스트");
        assertEquals("other-income",in.getString("category"));
        JSONObject card=new JSONObject().put("_group","sample").put("amount",1900).put("_minute",out.getLong("_minute"));
        assertTrue(Listener.possibleCard(out,Collections.singletonMap("a",card.toString())));
        assertFalse(Listener.possibleCard(in,Collections.singletonMap("a",card.toString())));
        card.put("_cancelMinute",out.getLong("_minute")+1);
        assertTrue(Listener.possibleCard(in,Collections.singletonMap("a",card.toString())));
        assertFalse(Listener.clean(out).toString().contains("테스트"));
    }
    @Test public void salary() throws Exception {
        assertEquals("salary",parse("입금","12월 급여").getString("category"));
        assertEquals("other-income",parse("입금","급여 반환").getString("category"));
        assertNull(parse("입금","인증번호"));
        assertNull(Listener.bank("출금\n잔액 700원",time,"sample"));
    }
}