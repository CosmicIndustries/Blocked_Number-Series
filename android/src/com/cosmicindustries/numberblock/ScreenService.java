package com.cosmicindustries.numberblock;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract;
import android.telecom.Call;
import android.telecom.CallScreeningService;
import android.telecom.Connection;
import android.telecom.TelecomManager;

/** Checks every incoming call before the phone rings. Any error lets the call through. */
public class ScreenService extends CallScreeningService {

    @Override
    public void onScreenCall(Call.Details details) {
        Matcher.Action action = Matcher.Action.ALLOW;
        String number = null;
        String reason = null;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                    && details.getCallDirection() != Call.Details.DIRECTION_INCOMING) {
                respondToCall(details, new CallResponse.Builder().build());
                return;
            }
            Context app = getApplicationContext();
            SharedPreferences p = Rules.prefs(app);
            Uri handle = details.getHandle();
            number = handle == null ? null : handle.getSchemeSpecificPart();

            Matcher.Call call = new Matcher.Call();
            call.number = number;
            call.isAllowListed = Matcher.onList(p.getString("allow_list", ""), number);
            call.isBlockListed = Matcher.onList(p.getString("block_list", ""), number);
            call.isContact = isContact(app, number);
            call.ruleSetMatch = Rules.ruleSet(app).match(number, Rules.categories(app));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                call.callerIdFailed = details.getCallerNumberVerificationStatus() == Connection.VERIFICATION_STATUS_FAILED;
            }
            call.lastSoftBlockedNumber = p.getString("last_soft_number", "");
            call.lastSoftBlockedAt = p.getLong("last_soft_at", 0);
            call.now = System.currentTimeMillis();

            Matcher.Verdict v = Matcher.classify(call, Rules.config(app), Rules.areas(app));
            reason = v.reason;
            if (v.block && v.soft) {
                p.edit().putString("last_soft_number", number == null ? "" : number).putLong("last_soft_at", call.now).apply();
            }
            int mode = app.getSystemService(AudioManager.class).getMode();
            action = Matcher.decide(v.block, p.getBoolean("bounce", true),
                    app.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED,
                    mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION);
        } catch (Throwable t) {
            android.util.Log.w("NumberBlock", t);
            action = Matcher.Action.ALLOW;
        }

        CallResponse.Builder r = new CallResponse.Builder();
        if (action == Matcher.Action.REJECT) {
            r.setDisallowCall(true).setRejectCall(true).setSkipNotification(true);
        } else if (action == Matcher.Action.BOUNCE) {
            r.setSilenceCall(true);
        }
        respondToCall(details, r.build());

        Context app = getApplicationContext();
        if (action != Matcher.Action.ALLOW) {
            SharedPreferences p = Rules.prefs(app);
            p.edit().putInt("blocked_call_count", p.getInt("blocked_call_count", 0) + 1).apply();
            Rules.log(app, number, (action == Matcher.Action.BOUNCE ? "bounced: " : "rejected: ") + reason);
        }
        if (action == Matcher.Action.BOUNCE) bounce(app);
    }

    static boolean isContact(Context c, String number) {
        if (number == null || number.isEmpty()) return false;
        if (c.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return false;
        Uri uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
        try (Cursor cur = c.getContentResolver().query(uri, new String[]{ContactsContract.PhoneLookup._ID}, null, null, null)) {
            return cur != null && cur.moveToFirst();
        } catch (Exception e) {
            return false;
        }
    }

    @SuppressWarnings({"deprecation", "MissingPermission"})
    private static void bounce(Context app) {
        final TelecomManager tm = app.getSystemService(TelecomManager.class);
        final Handler h = new Handler(Looper.getMainLooper());
        h.postDelayed(new Runnable() {
            @Override public void run() {
                try {
                    tm.acceptRingingCall();
                    h.postDelayed(new Runnable() {
                        @Override public void run() {
                            try { tm.endCall(); } catch (SecurityException e) { android.util.Log.w("NumberBlock", e); }
                        }
                    }, 700);
                } catch (SecurityException e) {
                    android.util.Log.w("NumberBlock", e);
                }
            }
        }, 400);
    }
}
