package com.cosmicindustries.numberblock;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Pure decision logic for NumberBlock. No Android types, so it runs and is tested on a PC.
 *
 * Order of checks for an incoming call (first match wins):
 *  1. emergency / crisis / short codes  -> always ALLOW
 *  2. your allow list                   -> ALLOW
 *  3. saved contact                     -> ALLOW
 *  4. your block list                   -> BLOCK
 *  5. a rule from the synced rule set   -> BLOCK (only categories you switched on)
 *  6. caller ID failed carrier check    -> BLOCK (if switched on; soft)
 *  7. hidden / no number                -> BLOCK only if switched on (soft)
 *  8. outside your area codes           -> BLOCK if switched on (soft)
 *  9. out of your state                 -> BLOCK if switched on (soft)
 * A "soft" block lets the same number through if it calls again within the repeat window,
 * so a real person (a doctor, a school office) who calls twice in a row reaches you.
 */
public final class Matcher {
    public enum Action { ALLOW, BOUNCE, REJECT }

    /** Emergency, crisis and N11 service numbers. Never blocked, whatever any setting says. */
    static final Set<String> PROTECTED;
    static {
        Set<String> s = new HashSet<>();
        Collections.addAll(s, "911", "988", "112", "999", "000", "110", "119", "933",
                "211", "311", "411", "511", "611", "711", "811");
        PROTECTED = Collections.unmodifiableSet(s);
    }

    public static String digits(String s) {
        return s == null ? "" : s.replaceAll("[^0-9]", "");
    }

    /** National form for NANP numbers: 10 digits, leading "1" removed from 11-digit numbers. */
    public static String norm(String s) {
        String d = digits(s);
        return d.length() == 11 && d.startsWith("1") ? d.substring(1) : d;
    }

    /** Full digits with the NANP country code, the form the rule set uses (e.g. 1800...). */
    public static String withCountry(String s) {
        String d = digits(s);
        return d.length() == 10 && isNanpNational(d) ? "1" + d : d;
    }

    static boolean isNanpNational(String d) {
        return d.length() == 10 && d.charAt(0) >= '2' && d.charAt(3) >= '2';
    }

    /** True for emergency, crisis and service codes, and any short code under 7 digits. */
    public static boolean isProtected(String raw) {
        String d = digits(raw);
        if (d.isEmpty()) return false;
        if (d.length() < 7) return true;
        String n = norm(raw);
        return PROTECTED.contains(n);
    }

    /** NANP area code of a number, or null for international or malformed numbers. */
    public static String areaCode(String raw) {
        String d = digits(raw);
        if (raw != null && raw.trim().startsWith("+") && !d.startsWith("1")) return null;
        String n = norm(raw);
        return isNanpNational(n) ? n.substring(0, 3) : null;
    }

    /** User settings that the decision depends on. */
    public static final class Config {
        public Set<String> homeAreaCodes = new HashSet<>();
        public String homeRegion = "";          // e.g. "GA"
        public boolean blockOutsideAreaCodes;
        public boolean blockOutOfState;
        public boolean blockFailedCallerId = true;
        public boolean blockHidden;
        public int repeatWindowMinutes = 3;     // 0 = off
    }

    /** What the call is, as far as the phone can tell. */
    public static final class Call {
        public String number;                   // raw handle, may be null for hidden numbers
        public boolean isContact;
        public boolean isAllowListed;
        public boolean isBlockListed;
        public String ruleSetMatch;             // description of a matched rule, or null
        public boolean callerIdFailed;          // STIR/SHAKEN verification failed
        public String lastSoftBlockedNumber;    // last number given a soft block
        public long lastSoftBlockedAt;          // when, in ms
        public long now;
    }

    public static final class Verdict {
        public final boolean block;
        public final boolean soft;
        public final String reason;
        Verdict(boolean block, boolean soft, String reason) { this.block = block; this.soft = soft; this.reason = reason; }
        static Verdict allow(String why) { return new Verdict(false, false, why); }
        static Verdict hard(String why) { return new Verdict(true, false, why); }
        static Verdict soft(String why) { return new Verdict(true, true, why); }
        @Override public String toString() { return (block ? (soft ? "BLOCK(soft) " : "BLOCK ") : "ALLOW ") + reason; }
    }

    /** areaRegions maps an area code to its state/province/country code (null = non-geographic). */
    public static Verdict classify(Call c, Config cfg, Map<String, String> areaRegions) {
        String num = c.number == null ? "" : c.number;
        if (isProtected(num)) return Verdict.allow("emergency or service number");
        if (c.isAllowListed) return Verdict.allow("on your allow list");
        if (c.isContact) return Verdict.allow("saved contact");
        if (c.isBlockListed) return Verdict.hard("on your block list");
        if (c.ruleSetMatch != null) return Verdict.hard("rule set: " + c.ruleSetMatch);

        Verdict soft = softCheck(num, c, cfg, areaRegions);
        if (soft == null) return Verdict.allow("no rule matched");
        if (cfg.repeatWindowMinutes > 0 && !digits(num).isEmpty()
                && norm(num).equals(norm(c.lastSoftBlockedNumber))
                && c.now - c.lastSoftBlockedAt >= 0
                && c.now - c.lastSoftBlockedAt <= cfg.repeatWindowMinutes * 60_000L) {
            return Verdict.allow("called again within " + cfg.repeatWindowMinutes + " min");
        }
        return soft;
    }

    private static Verdict softCheck(String num, Call c, Config cfg, Map<String, String> areaRegions) {
        if (c.callerIdFailed && cfg.blockFailedCallerId) return Verdict.soft("caller ID failed the carrier check");
        if (digits(num).isEmpty()) return cfg.blockHidden ? Verdict.soft("hidden number") : null;
        String npa = areaCode(num);
        if (cfg.blockOutsideAreaCodes && !cfg.homeAreaCodes.isEmpty()
                && (npa == null || !cfg.homeAreaCodes.contains(npa))) {
            return Verdict.soft(npa == null ? "international number" : "outside your area codes (" + npa + ")");
        }
        String home = cfg.homeRegion == null ? "" : cfg.homeRegion.trim().toUpperCase();
        if (cfg.blockOutOfState && !home.isEmpty()) {
            if (npa == null) return Verdict.soft("international number");
            if (!areaRegions.containsKey(npa)) return Verdict.soft("unassigned area code (" + npa + ")");
            String region = areaRegions.get(npa);
            if (region != null && !home.equals(region)) {
                return Verdict.soft("out of state (" + npa + ", " + region + ")");
            }
            // region == null: toll-free or other non-geographic code; not "out of state".
        }
        return null;
    }

    /** How a blocked call is handled: bounce (answer, hang up, no voicemail) or a plain reject. */
    public static Action decide(boolean blocked, boolean bounceOn, boolean permitted, boolean inAnotherCall) {
        if (!blocked) return Action.ALLOW;
        return bounceOn && permitted && !inAnotherCall ? Action.BOUNCE : Action.REJECT;
    }

    /** Parse "912, 478 478x" style text into a set of 3-digit area codes. */
    public static Set<String> parseAreaCodes(String text) {
        Set<String> out = new HashSet<>();
        if (text == null) return out;
        for (String t : text.split("[^0-9]+")) if (t.length() == 3 && t.charAt(0) >= '2') out.add(t);
        return out;
    }

    /** True if number is on a list of numbers or prefixes, one per line ("478555" allows a prefix). */
    public static boolean onList(String list, String raw) {
        if (list == null) return false;
        String n = norm(raw);
        if (n.isEmpty()) return false;
        for (String line : list.split("\n")) {
            String e = norm(line.replaceAll("#.*", ""));
            if (e.length() >= 3 && n.startsWith(e)) return true;
        }
        return false;
    }

    private Matcher() {}
}
