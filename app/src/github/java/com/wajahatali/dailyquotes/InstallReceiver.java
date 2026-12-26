package com.wajahatali.dailyquotes;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

/** Hears from Android how an update went. */
public final class InstallReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_SUCCESS || status == PackageInstaller.STATUS_FAILURE_ABORTED) return;
        if (!MainActivity.visible) {
            AppUpdate.tell(c);
            return;
        }
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                try {
                    c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (RuntimeException e) {
                    Toast.makeText(c, "Could not open the installer. Please try again.", Toast.LENGTH_LONG).show();
                }
            }
            return;
        }
        Toast.makeText(c, status == PackageInstaller.STATUS_FAILURE_BLOCKED
                ? "Your phone blocked the update. On Samsung, turn off Auto Blocker and try again."
                : "The update did not install. Please try again.", Toast.LENGTH_LONG).show();
    }
}
