package com.cosmicindustries.numberblock;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Plain-Java tests (no JUnit needed). Run: see android/build.sh test. Exits 1 on any failure. */
public class MatcherTest {
    static int pass, fail;
    static void check(String name, boolean ok) {
        if (ok) pass++; else { fail++; System.out.println("FAIL: " + name); }
    }
    static void expect(String name, Matcher.Verdict v, boolean block) {
        check(name + " -> " + v, v.block == block);
    }

    public static void main(String[] a) throws Exception {
        String root = a.length > 0 ? a[0] : "..";
        RuleSet rs = RuleSet.parse(new String(Files.readAllBytes(Paths.get(root, "blocked_numbers.json")), StandardCharsets.UTF_8));
        Map<String, String> areas = RuleSet.parseAreaCodes(new String(Files.readAllBytes(Paths.get(root, "nanp_area_codes.json")), StandardCharsets.UTF_8));

        // --- data checks
        check("rule set loads", rs.size() >= 60);
        check("area table size", areas.size() > 400);
        check("941 is FL", "FL".equals(areas.get("941")));
        check("774 is MA", "MA".equals(areas.get("774")));
        String[] ga = {"229", "404", "470", "478", "678", "706", "762", "770", "912", "943"};
        for (String g : ga) check(g + " is GA", "GA".equals(areas.get(g)));
        int gaCount = 0;
        for (String v : areas.values()) if ("GA".equals(v)) gaCount++;
        check("exactly 10 GA codes", gaCount == ga.length);
        check("800 non-geographic", areas.containsKey("800") && areas.get("800") == null);

        // --- normalising
        check("norm +1", Matcher.norm("+1 (941) 555-0134").equals("9415550134"));
        check("withCountry", Matcher.withCountry("9415550134").equals("19415550134"));
        check("areaCode", "774".equals(Matcher.areaCode("+17745550199")));
        check("areaCode intl", Matcher.areaCode("+447911123456") == null);
        check("parseAreaCodes", Matcher.parseAreaCodes("912, 478;abc 12 1234").equals(new HashSet<>(java.util.Arrays.asList("912", "478"))));

        // --- protected numbers never block, even with everything on
        Matcher.Config strict = new Matcher.Config();
        strict.homeAreaCodes = Matcher.parseAreaCodes("912, 478");
        strict.homeRegion = "GA";
        strict.blockOutsideAreaCodes = true;
        strict.blockOutOfState = true;
        strict.blockHidden = true;
        for (String n : new String[]{"911", "988", "112", "933", "211", "*67", "22000"}) {
            Matcher.Call c = call(n); c.isBlockListed = true; c.ruleSetMatch = "x"; c.callerIdFailed = true;
            expect("protected " + n, Matcher.classify(c, strict, areas), false);
        }
        Set<String> all = new HashSet<>();
        Collections.addAll(all, Rules.CATEGORIES); all.add("emergency");
        check("rule set never matches 911", rs.match("911", all) == null);
        check("rule set never matches 988", rs.match("988", all) == null);
        check("spam rule matches 0000", rs.match("9125550000", Collections.singleton("spam")) != null);
        check("toll-free off by default", rs.match("18005551234", new HashSet<String>()) == null);
        check("toll-free when on", rs.match("8005551234", Collections.singleton("toll_free")) != null);

        // --- the new spam numbers
        Matcher.Config state = new Matcher.Config();
        state.homeRegion = "GA"; state.blockOutOfState = true;
        expect("941 unknown, out of state", Matcher.classify(call("+19415550134"), state, areas), true);
        expect("774 unknown, out of state", Matcher.classify(call("7745550199"), state, areas), true);
        expect("404 in state", Matcher.classify(call("4045550100"), state, areas), false);
        expect("912 in state", Matcher.classify(call("19125550100"), state, areas), false);
        expect("toll-free not out of state", Matcher.classify(call("8005550100"), state, areas), false);
        expect("international out of state", Matcher.classify(call("+447911123456"), state, areas), true);
        expect("unassigned code", Matcher.classify(call("5555550100"), state, areas), true);
        Matcher.Call contact941 = call("9415550134"); contact941.isContact = true;
        expect("941 contact rings", Matcher.classify(contact941, state, areas), false);
        Matcher.Call allowed774 = call("7745550199"); allowed774.isAllowListed = true;
        expect("774 allow-listed rings", Matcher.classify(allowed774, state, areas), false);
        Matcher.Config noHome = new Matcher.Config(); noHome.blockOutOfState = true; noHome.blockOutsideAreaCodes = true;
        expect("no home set: nothing blocked by location", Matcher.classify(call("9415550134"), noHome, areas), false);
        Matcher.Config off = new Matcher.Config(); off.homeRegion = "GA";
        expect("out-of-state switch off", Matcher.classify(call("9415550134"), off, areas), false);
        Matcher.Config lower = new Matcher.Config(); lower.homeRegion = " ga "; lower.blockOutOfState = true;
        expect("state code case-insensitive", Matcher.classify(call("4045550100"), lower, areas), false);

        // --- outside area codes
        Matcher.Config area = new Matcher.Config();
        area.homeAreaCodes = Matcher.parseAreaCodes("912 478"); area.blockOutsideAreaCodes = true;
        expect("478 home", Matcher.classify(call("4785550100"), area, areas), false);
        expect("912 home", Matcher.classify(call("+19125550100"), area, areas), false);
        expect("404 outside area", Matcher.classify(call("4045550100"), area, areas), true);
        expect("800 outside area", Matcher.classify(call("8005550100"), area, areas), true);
        Matcher.Call prefixAllowed = call("4045550100");
        prefixAllowed.isAllowListed = Matcher.onList("# MGA\n404\n", "4045550100");
        expect("area code allow-listed", Matcher.classify(prefixAllowed, area, areas), false);

        // --- repeat caller gets through the second time, only for soft blocks
        Matcher.Call first = call("9415550134"); first.now = 1_000_000;
        Matcher.Verdict v1 = Matcher.classify(first, state, areas);
        check("first call soft", v1.block && v1.soft);
        Matcher.Call again = call("+1 941 555 0134"); again.lastSoftBlockedNumber = "9415550134";
        again.lastSoftBlockedAt = 1_000_000; again.now = 1_000_000 + 2 * 60_000;
        expect("repeat within 3 min rings", Matcher.classify(again, state, areas), false);
        again.now = 1_000_000 + 4 * 60_000;
        expect("repeat after 4 min blocked", Matcher.classify(again, state, areas), true);
        Matcher.Call hardAgain = call("9415550134"); hardAgain.isBlockListed = true;
        hardAgain.lastSoftBlockedNumber = "9415550134"; hardAgain.lastSoftBlockedAt = 1_000_000; hardAgain.now = 1_060_000;
        expect("block list ignores repeat window", Matcher.classify(hardAgain, state, areas), true);
        Matcher.Config noRepeat = new Matcher.Config(); noRepeat.homeRegion = "GA"; noRepeat.blockOutOfState = true; noRepeat.repeatWindowMinutes = 0;
        again.now = 1_000_000 + 60_000;
        expect("repeat window off", Matcher.classify(again, noRepeat, areas), true);

        // --- caller ID and hidden numbers
        Matcher.Call spoof = call("4045550100"); spoof.callerIdFailed = true;
        expect("failed caller ID", Matcher.classify(spoof, state, areas), true);
        expect("hidden allowed by default", Matcher.classify(call(null), state, areas), false);
        expect("hidden blocked when on", Matcher.classify(call(null), strict, areas), true);

        // --- lists
        check("onList exact", Matcher.onList("9415550134", "+1 (941) 555-0134"));
        check("onList miss", !Matcher.onList("9415550134", "9415550135"));
        check("onList ignores short junk", !Matcher.onList("94\n", "9415550134"));

        // --- bounce / reject decision (unchanged from 1.1)
        check("allow", Matcher.decide(false, true, true, false) == Matcher.Action.ALLOW);
        check("bounce", Matcher.decide(true, true, true, false) == Matcher.Action.BOUNCE);
        check("reject when in another call", Matcher.decide(true, true, true, true) == Matcher.Action.REJECT);
        check("reject without permission", Matcher.decide(true, true, false, false) == Matcher.Action.REJECT);
        check("reject when bounce off", Matcher.decide(true, false, true, false) == Matcher.Action.REJECT);

        System.out.println(pass + " passed, " + fail + " failed");
        if (fail > 0) System.exit(1);
    }

    static Matcher.Call call(String n) { Matcher.Call c = new Matcher.Call(); c.number = n; c.now = 10_000_000; return c; }
}
