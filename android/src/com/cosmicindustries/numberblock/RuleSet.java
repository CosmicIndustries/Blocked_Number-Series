package com.cosmicindustries.numberblock;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** The synced rule set (blocked_numbers.json) and area code table (nanp_area_codes.json). */
public final class RuleSet {
    static final class Rule {
        final String id, matchType, value, category, description;
        final Pattern pattern;
        Rule(String id, String matchType, String value, String category, String description) {
            this.id = id; this.matchType = matchType; this.category = category; this.description = description;
            this.value = "range".equals(matchType) ? value.trim() : value.replace(" ", "").replace("-", "");
            this.pattern = "pattern".equals(matchType)
                    ? Pattern.compile(Pattern.quote(this.value).replace("X", "\\E\\d\\Q")) : null;
        }
        boolean matches(String d) {
            switch (matchType) {
                case "prefix": return d.startsWith(value);
                case "suffix": return d.endsWith(value);
                case "contains": return d.contains(value);
                case "exact": return d.equals(value);
                case "pattern": return pattern.matcher(d).find();
                case "range": return inRange(d, value);
                default: return false;
            }
        }
        private static boolean inRange(String d, String spec) {
            String[] p = spec.split("-", 2);
            if (p.length != 2) return false;
            String a = p[0].trim(), b = p[1].trim();
            if (d.length() < a.length()) return false;
            try {
                long x = Long.parseLong(d.substring(0, a.length()));
                return Long.parseLong(a) <= x && x <= Long.parseLong(b);
            } catch (NumberFormatException e) { return false; }
        }
    }

    final List<Rule> rules = new ArrayList<>();

    public static RuleSet parse(String json) throws Exception {
        RuleSet rs = new RuleSet();
        JSONArray a = new JSONObject(json).getJSONArray("rules");
        for (int i = 0; i < a.length(); i++) {
            JSONObject r = a.getJSONObject(i);
            try {
                rs.rules.add(new Rule(r.getString("id"), r.getString("match_type"), r.getString("value"),
                        r.getString("category"), r.optString("description", "")));
            } catch (Exception skip) { /* malformed rule: skip, never fail the whole set */ }
        }
        return rs;
    }

    /** Description of the first matching rule in an enabled category, or null. Emergency never matches. */
    public String match(String raw, Set<String> enabledCategories) {
        if (Matcher.isProtected(raw)) return null;
        String d = Matcher.withCountry(raw);
        if (d.isEmpty()) return null;
        for (Rule r : rules) {
            if ("emergency".equals(r.category) || !enabledCategories.contains(r.category)) continue;
            if (r.matches(d)) return r.description.isEmpty() ? r.id : r.description;
        }
        return null;
    }

    public int size() { return rules.size(); }

    /** Area code -> region (state/province/country code); null value for non-geographic codes. */
    public static Map<String, String> parseAreaCodes(String json) throws Exception {
        Map<String, String> m = new HashMap<>();
        JSONObject codes = new JSONObject(json).getJSONObject("area_codes");
        Iterator<String> it = codes.keys();
        while (it.hasNext()) {
            String k = it.next();
            JSONObject v = codes.getJSONObject(k);
            m.put(k, v.isNull("region") ? null : v.getString("region"));
        }
        return m;
    }
}
