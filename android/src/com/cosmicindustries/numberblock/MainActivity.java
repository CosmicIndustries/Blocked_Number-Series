package com.cosmicindustries.numberblock;

import android.Manifest;
import android.app.Activity;
import android.app.role.RoleManager;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.HashSet;
import java.util.Set;

public class MainActivity extends Activity {
    private TextView status, testResult, log;
    private EditText homeCodes, homeState, repeatMin, allow, block, testNumber;
    private CheckBox outsideArea, outOfState, bounce, spoofed, hidden;
    private final CheckBox[] cats = new CheckBox[Rules.CATEGORIES.length];

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        SharedPreferences p = Rules.prefs(this);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        l.setPadding(pad, pad, pad, pad);
        ScrollView sv = new ScrollView(this);
        sv.setFitsSystemWindows(true);
        sv.addView(l);

        status = text(l, "");
        button(l, "1. Turn on call screening", new Runnable() { public void run() {
            RoleManager rm = getSystemService(RoleManager.class);
            startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING), 1);
        }});
        button(l, "2. Allow answering calls and reading contacts", new Runnable() { public void run() {
            requestPermissions(new String[]{Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.READ_CONTACTS}, 2);
        }});

        header(l, "Where you live");
        homeCodes = edit(l, "Your area codes, e.g. 912, 478", p.getString("home_area_codes", ""), false);
        homeState = edit(l, "Your state, two letters, e.g. GA", p.getString("home_region", ""), false);
        outsideArea = check(l, "Block unknown callers outside my area codes", p.getBoolean("block_outside_area", true));
        outOfState = check(l, "Block unknown callers from out of state", p.getBoolean("block_out_of_state", true));
        text(l, "Contacts, your allow list and emergency numbers always ring. "
                + "If the same number calls again within the minutes below, it rings (0 turns this off).");
        repeatMin = edit(l, "Repeat-call minutes", String.valueOf(p.getInt("repeat_window_min", 3)), false);
        repeatMin.setInputType(InputType.TYPE_CLASS_NUMBER);

        header(l, "How blocked calls end");
        bounce = check(l, "Bounce blocked calls (answer and hang up, no voicemail)", p.getBoolean("bounce", true));
        spoofed = check(l, "Block calls whose caller ID failed the carrier check", p.getBoolean("bounce_spoofed", true));
        hidden = check(l, "Block hidden numbers", p.getBoolean("block_hidden", false));

        header(l, "Rule set categories");
        Set<String> en = Rules.categories(this);
        for (int i = 0; i < Rules.CATEGORIES.length; i++) {
            cats[i] = check(l, Rules.CATEGORIES[i].replace('_', ' '), en.contains(Rules.CATEGORIES[i]));
        }

        header(l, "Allow list (one number or prefix per line; 478 allows all of 478)");
        allow = edit(l, "e.g. 4785551234", p.getString("allow_list", ""), true);
        header(l, "Block list (one number or prefix per line)");
        block = edit(l, "e.g. 9415551234", p.getString("block_list", ""), true);

        button(l, "Save settings", new Runnable() { public void run() { save(); }});
        button(l, "Sync rule set and area codes from GitHub", new Runnable() { public void run() { sync(); }});

        header(l, "Test a number");
        testNumber = edit(l, "Number to test", "", false);
        testNumber.setInputType(InputType.TYPE_CLASS_PHONE);
        button(l, "Test (uses saved settings)", new Runnable() { public void run() { test(); }});
        testResult = text(l, "");

        header(l, "Recent blocked calls");
        log = text(l, "");
        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        RoleManager rm = getSystemService(RoleManager.class);
        boolean role = rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING);
        boolean ans = checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) == 0;
        boolean con = checkSelfPermission(Manifest.permission.READ_CONTACTS) == 0;
        SharedPreferences p = Rules.prefs(this);
        String warn = Matcher.parseAreaCodes(p.getString("home_area_codes", "")).isEmpty()
                && p.getString("home_region", "").trim().isEmpty()
                ? "\nSet your area codes and state below, or the location rules do nothing." : "";
        status.setText("NumberBlock 1.2\nCall screening: " + (role ? "on" : "OFF")
                + "\nAnswer calls (bounce): " + (ans ? "allowed" : "not allowed")
                + "\nContacts: " + (con ? "allowed" : "not allowed")
                + "\nBlocked so far: " + p.getInt("blocked_call_count", 0)
                + "\nRules loaded: " + Rules.ruleSet(this).size() + ", area codes: " + Rules.areas(this).size() + warn);
        log.setText(p.getString("log", "none yet"));
    }

    private void save() {
        Set<String> en = new HashSet<>();
        for (int i = 0; i < cats.length; i++) if (cats[i].isChecked()) en.add(Rules.CATEGORIES[i]);
        int rep;
        try { rep = Math.max(0, Math.min(60, Integer.parseInt(repeatMin.getText().toString().trim()))); }
        catch (NumberFormatException e) { rep = 3; }
        Rules.prefs(this).edit()
                .putString("home_area_codes", homeCodes.getText().toString())
                .putString("home_region", homeState.getText().toString().trim().toUpperCase())
                .putBoolean("block_outside_area", outsideArea.isChecked())
                .putBoolean("block_out_of_state", outOfState.isChecked())
                .putInt("repeat_window_min", rep)
                .putBoolean("bounce", bounce.isChecked())
                .putBoolean("bounce_spoofed", spoofed.isChecked())
                .putBoolean("block_hidden", hidden.isChecked())
                .putStringSet("enabled_categories", en)
                .putString("allow_list", allow.getText().toString())
                .putString("block_list", block.getText().toString())
                .apply();
        Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
        refresh();
    }

    private void sync() {
        new Thread(new Runnable() { public void run() {
            String msg;
            try { msg = "Synced: " + Rules.sync(MainActivity.this); }
            catch (Exception e) { msg = "Sync failed, kept the old files: " + e.getMessage(); }
            final String m = msg;
            runOnUiThread(new Runnable() { public void run() {
                Toast.makeText(MainActivity.this, m, Toast.LENGTH_LONG).show();
                refresh();
            }});
        }}).start();
    }

    private void test() {
        SharedPreferences p = Rules.prefs(this);
        String n = testNumber.getText().toString();
        Matcher.Call c = new Matcher.Call();
        c.number = n;
        c.isAllowListed = Matcher.onList(p.getString("allow_list", ""), n);
        c.isBlockListed = Matcher.onList(p.getString("block_list", ""), n);
        c.isContact = ScreenService.isContact(this, n);
        c.ruleSetMatch = Rules.ruleSet(this).match(n, Rules.categories(this));
        c.now = System.currentTimeMillis();
        testResult.setText(Matcher.classify(c, Rules.config(this), Rules.areas(this)).toString());
    }

    private TextView text(LinearLayout l, String s) { TextView t = new TextView(this); t.setText(s); t.setPadding(0, 8, 0, 8); l.addView(t); return t; }
    private void header(LinearLayout l, String s) { TextView t = text(l, s); t.setTextSize(17); t.setPadding(0, 28, 0, 6); }
    private CheckBox check(LinearLayout l, String s, boolean on) { CheckBox c = new CheckBox(this); c.setText(s); c.setChecked(on); l.addView(c); return c; }
    private EditText edit(LinearLayout l, String hint, String val, boolean multi) {
        EditText e = new EditText(this); e.setHint(hint); e.setText(val);
        if (multi) { e.setMinLines(3); e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE); }
        else e.setSingleLine(true);
        l.addView(e); return e;
    }
    private void button(LinearLayout l, String s, final Runnable r) {
        Button b = new Button(this); b.setText(s);
        b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { r.run(); }});
        l.addView(b);
    }
}
