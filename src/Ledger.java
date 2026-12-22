package app.uprex.dobby;

import org.json.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

final class Ledger {
    final JSONObject data;
    final String stamp;
    final LocalDateTime asOf;
    final JSONObject customers;

    Ledger(String raw) throws Exception {
        data = new JSONObject(raw);
        asOf = LocalDateTime.parse(data.getString("as_of"));
        if (!"INR".equals(data.getString("currency")) || asOf.isAfter(LocalDateTime.now().plusMinutes(5)))
            throw new IllegalArgumentException();
        stamp = data.getString("company") + " · " + asOf.toString().replace('T', ' ');
        amount(data, "sales");
        customers = data.getJSONObject("customers");
        for (Iterator<String> it = customers.keys(); it.hasNext();) {
            JSONObject row = customers.getJSONObject(it.next());
            if (row.getString("name").trim().isEmpty()) throw new IllegalArgumentException();
            amount(row, "amount");
        }
    }

    static String amount(JSONObject row, String key) throws Exception {
        String value = row.get(key).toString();
        if (!value.matches("-?[0-9]{1,15}(?:\\.[0-9]{1,9})?")) throw new IllegalArgumentException();
        return new BigDecimal(value).setScale(2, java.math.RoundingMode.HALF_UP)
            .stripTrailingZeros().toPlainString();
    }

    static String answer(String input, Ledger ledger) throws Exception {
        String q = input.toLowerCase(Locale.ROOT);
        boolean balance = q.matches("(?s).*(பாக்கி|நிலுவை|கடன்|செலுத்த|balance|outstanding|baaki|paaki|bakki|due).*");
        boolean sales = q.matches("(?s).*(சேல்ஸ்|விற்பன|sales|வியாபாரம்).*");
        // Whisper Small can split or substitute the first syllable in this spoken question.
        if (q.contains("எவ்வளவு") && (q.contains("விருப்பனை") || q.contains("குறப்பனை"))) {
            sales = true;
        }
        if (!balance && !sales) {
            if (q.contains("erp") || q.contains("invoice") || q.contains("ரூபாய்") ||
                q.contains("எவ்வளவு") || q.contains("எவ்ளோ"))
                return "Ask about today’s sales or a customer balance.";
            return null;
        }
        if (ledger == null) return "Please import your BrightERP snapshot first.";
        if (!balance) {
            if (!ledger.asOf.toLocalDate().equals(java.time.LocalDate.now()))
                return "Please import today’s snapshot.";
            if (q.matches("(?s).*(நேற்று|மாத|வார|yesterday|month|week).*"))
                return "Only today’s sales total is available.";
            return "Today’s sales total is " + amount(ledger.data,"sales") + " rupees.";
        }
        JSONObject match = null;
        for (Iterator<String> it = ledger.customers.keys(); it.hasNext();) {
            String id = it.next();
            JSONObject row = ledger.customers.getJSONObject(id);
            String name = row.getString("name").toLowerCase(Locale.ROOT);
            String alias = row.optString("tamil", "").trim();
            if (containsName(q,name) || (!alias.isEmpty() && containsName(q,alias))) {
                if (match != null) return "Multiple customers match. Please say the full name.";
                match = row;
            }
        }
        if (match == null) return "I could not find that customer in the snapshot.";
        
        String name = match.getString("name");
        return name + " has an outstanding balance of " + amount(match,"amount") + " rupees.";
    }

    static boolean containsName(String question,String name) {
        String boundary = "[\\p{L}\\p{M}\\p{N}]";
        return java.util.regex.Pattern.compile("(?<!"+boundary+")"+java.util.regex.Pattern.quote(name)
            +"(?:க்கு|இன்|இடம்)?(?!"+boundary+")").matcher(question).find();
    }
}
