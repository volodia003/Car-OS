package app.ray.player;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Starts RayCoreService and brings Ray Car OS to foreground on boot / ignition wake (ACC ON),
 * so BT music source activates immediately without manual switching.
 */
public final class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Intent svc = new Intent(context, RayCoreService.class);
        svc.putExtra("from_boot", true);
        try {
            context.startService(svc);
        } catch (Throwable ignored) {}

        // Bring Ray Car OS straight to foreground on ignition wake
        try {
            Intent ui = new Intent(context, MainLayout.class);
            ui.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_SINGLE_TOP
                | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            ui.putExtra("from_wake", true);
            ui.putExtra("cold_boot",Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()));
            context.startActivity(ui);
        } catch (Throwable ignored) {}
    }
}
