package com.web2apk.runtime;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class WebPushReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(final Context context, Intent intent) {
        final String action = intent != null ? intent.getAction() : "";
        if (Intent.ACTION_BOOT_COMPLETED.equals(action) ||
                Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            WebPushEngine.ensureScheduled(context);
        }
        if (WebPushEngine.ACTION_POLL.equals(action) || Intent.ACTION_BOOT_COMPLETED.equals(action)) {
            final PendingResult pending = goAsync();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        WebPushEngine.pollNowBlocking(context);
                    } finally {
                        pending.finish();
                    }
                }
            }).start();
        }
    }
}
