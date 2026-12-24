package com.cosmicindustries.numberblock;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Settings, the stored rule set and area code table, and syncing them from GitHub. */
final class Rules {
    static final String BASE = "https://raw.githubusercontent.com/CosmicIndustries/Blocked_Number-Series/main/";
    static final String RULES_FILE = "blocked_numbers.json";
    static final String AREA_FILE = "nanp_area_codes.json";
    static final String[] CATEGORIES = {"spam", "blocked", "toll_free", "premium", "special", "reserved", "unassigned"};

    private static RuleSet cachedRules;
    private static Map<String, String> cachedAreas;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("numberblock_prefs", Context.MODE_PRIVATE); }

    static Set<String> categories(Context c) {
        return new HashSet<>(prefs(c).getStringSet("enabled_categories", new HashSet<String>()));
    }

    static Matcher.Config config(Context c) {
        SharedPreferences p = prefs(c);
        Matcher.Config cfg = new Matcher.Config();
        cfg.homeAreaCodes = Matcher.parseAreaCodes(p.getString("home_area_codes", ""));
        cfg.homeRegion = p.getString("home_region", "");
        cfg.blockOutsideAreaCodes = p.getBoolean("block_outside_area", true);
        cfg.blockOutOfState = p.getBoolean("block_out_of_state", true);
        cfg.blockFailedCallerId = p.getBoolean("bounce_spoofed", true);
        cfg.blockHidden = p.getBoolean("block_hidden", false);
        cfg.repeatWindowMinutes = p.getInt("repeat_window_min", 3);
        return cfg;
    }

    private static String read(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream i = in) {
            byte[] b = new byte[8192];
            for (int n; (n = i.read(b)) > 0; ) {
                out.write(b, 0, n);
                if (out.size() > 2_000_000) throw new IOException("file too large");
            }
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String stored(Context c, String name) throws IOException {
        File f = new File(c.getFilesDir(), name);
        return read(f.exists() ? new FileInputStream(f) : c.getAssets().open(name));
    }

    static synchronized RuleSet ruleSet(Context c) {
        if (cachedRules == null) {
            try { cachedRules = RuleSet.parse(stored(c, RULES_FILE)); }
            catch (Exception e) { cachedRules = new RuleSet(); } // fail open: no rules, never a crash
        }
        return cachedRules;
    }

    static synchronized Map<String, String> areas(Context c) {
        if (cachedAreas == null) {
            try { cachedAreas = RuleSet.parseAreaCodes(stored(c, AREA_FILE)); }
            catch (Exception e) { cachedAreas = new java.util.HashMap<>(); }
        }
        return cachedAreas;
    }

    private static String fetch(String name) throws IOException {
        URLConnection u = new URL(BASE + name).openConnection();
        u.setConnectTimeout(10000);
        u.setReadTimeout(10000);
        return read(u.getInputStream());
    }

    /** Downloads both files, checks they parse and aren't empty, then saves them. Returns a summary. */
    static String sync(Context c) throws Exception {
        String r = fetch(RULES_FILE);
        RuleSet rs = RuleSet.parse(r);
        if (rs.size() == 0) throw new IOException("empty rule set");
        String a = fetch(AREA_FILE);
        Map<String, String> m = RuleSet.parseAreaCodes(a);
        if (m.size() < 300) throw new IOException("area code table looks incomplete");
        write(c, RULES_FILE, r);
        write(c, AREA_FILE, a);
        synchronized (Rules.class) { cachedRules = rs; cachedAreas = m; }
        return rs.size() + " rules, " + m.size() + " area codes";
    }

    private static void write(Context c, String name, String s) throws IOException {
        try (OutputStream o = c.openFileOutput(name, Context.MODE_PRIVATE)) {
            o.write(s.getBytes(StandardCharsets.UTF_8));
        }
    }

    static void log(Context c, String number, String what) {
        SharedPreferences p = prefs(c);
        String line = new java.text.SimpleDateFormat("MMM d HH:mm", java.util.Locale.US).format(new java.util.Date())
                + "  " + (number == null || number.isEmpty() ? "hidden" : number) + "  " + what;
        String old = p.getString("log", "");
        String[] lines = old.isEmpty() ? new String[0] : old.split("\n");
        StringBuilder sb = new StringBuilder(line);
        for (int i = 0; i < lines.length && i < 29; i++) sb.append('\n').append(lines[i]);
        p.edit().putString("log", sb.toString()).apply();
    }
}
