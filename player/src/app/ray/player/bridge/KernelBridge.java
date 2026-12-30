package app.ray.player.bridge;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Direct Binder bridge to com.nwd.kernel.service.KernelService (IKernelFeature).
 * All packet formats verified byte-for-byte against live K2001 logcat:
 *   - Frame format: [0xF0, len, type, dataType, d0, d1, ..., checksum]
 *   - Checksum: sum(bytes[1 .. len-2]) & 0xFF
 *   - Direct 10-band DSP EQ (type 11..20 = 32Hz..16kHz, value 0..6):
 *       F0 05 0D 04 00 <0x0B + band> <val> <sum>
 *   - Direct System Volume (type 14 = 0x0E, value 0..40):
 *       F0 05 0D 01 00 0E <vol> <sum>
 *   - Key step Volume_Up / Volume_Down:
 *       F0 05 01 01 00 00 0E 15  /  F0 05 01 01 00 00 0F 16
 */
public final class KernelBridge {
    private static final String SVC_DESC = "com.nwd.kernel.aidl.IKernelFeature";
    private static final String KERNEL_PKG = "com.nwd.kernel";
    private static final String KERNEL_CLS = "com.nwd.kernel.service.KernelService";
    private static final int TX_REQUEST = 1;

    private final Context context;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private IBinder remote;
    private boolean bound;

    private final ServiceConnection conn = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            remote = service;
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            remote = null;
        }
    };

    public KernelBridge(Context context) {
        this.context = context.getApplicationContext();
    }

    public void bind() {
        if (bound) return;
        Intent intent = new Intent();
        intent.setClassName(KERNEL_PKG, KERNEL_CLS);
        try {
            bound = context.bindService(intent, conn, Context.BIND_AUTO_CREATE);
        } catch (Throwable ignored) {}
    }

    public void unbind() {
        remote = null;
        if (bound) {
            try { context.unbindService(conn); } catch (IllegalArgumentException ignored) {}
            bound = false;
        }
    }

    /**
     * Switches NWD SourceMgr audio mux directly to BT_MUSIC (Appid=15, SourceId=-125, event=1).
     * Verified from SourceMgr$3 bytecode: ACTION_REQUEST_CHANGE_SOURCE only reads extra_source_id
     * (byte), which collides with com.nwd.android.phone (Appid=10, isSpeciallySource=true) and
     * falls back to Radio (source id = 0). ACTION_START_ACTIVITY + extra_package_name resolves
     * directly via DBUtils.getInitSourceByPackageName("com.nwd.bt.music") -> Appid=15 BT Music.
     */
    public void requestBtMusicSource() {
        io.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    Intent i = new Intent("com.nwd.action.ACTION_START_ACTIVITY");
                    i.putExtra("extra_package_name", "com.nwd.bt.music");
                    context.sendBroadcast(i);
                } catch (Throwable ignored) {}
            }
        });
    }

    private final java.util.concurrent.atomic.AtomicInteger pendingVolume =
        new java.util.concurrent.atomic.AtomicInteger(-1);

    public void cancelPendingVolume() { pendingVolume.set(-1); }

    /** Replace queued slider positions until the worker takes the latest value. */
    public void setSystemVolumeDirect(int volume) {
        if (pendingVolume.getAndSet(Math.max(0, Math.min(40, volume))) >= 0) return;
        io.execute(() -> {
            int v = pendingVolume.getAndSet(-1);
            if (v >= 0) sendPacket(buildPacket(new byte[]{0x05, 0x0D, 0x01, 0x00, 0x0E, (byte) v}));
        });
    }

    /** Sets one band (0..9 -> 32Hz..16kHz) of the REAL 10-band hardware MCU DSP (0..6). */
    public void setDspEqBand(final int band, final int value) {
        if (band < 0 || band > 9) return;
        final int v = Math.max(0, Math.min(6, value));
        io.execute(new Runnable() {
            @Override
            public void run() {
                // F0 05 0D 04 00 <0x0B + band> <val> <sum>
                byte type = (byte) (0x0B + band);
                sendPacket(buildPacket(new byte[]{0x05, 0x0D, 0x04, 0x00, type, (byte) v}));
            }
        });
    }

    /** Resets/sets standard 3-band MCU tone (0=Treble, 1=Tenor, 2=Bass, value 0..14). */
    public void setAudioParam(final int type, final int value) {
        io.execute(new Runnable() {
            @Override
            public void run() {
                sendPacket(buildPacket(new byte[]{0x05, 0x0D, 0x01, 0x00, (byte) type, (byte) value}));
            }
        });
    }

    /** Sends the exact native MCU Mute toggle key (McuKeyValue.MUTE = 2): F0 05 01 01 00 00 02 09. */
    public void sendMuteToggle() {
        io.execute(new Runnable() {
            @Override
            public void run() {
                sendPacket(buildPacket(new byte[]{0x05, 0x01, 0x01, 0x00, 0x00, 0x02}));
            }
        });
    }

    public void sendVolumeStep(final boolean up) {
        io.execute(new Runnable() {
            @Override
            public void run() {
                byte key = up ? (byte) 0x0E : (byte) 0x0F;
                sendPacket(buildPacket(new byte[]{0x05, 0x01, 0x01, 0x00, 0x00, key}));
            }
        });
    }

    private static byte[] buildPacket(byte[] body) {
        byte[] out = new byte[body.length + 2];
        out[0] = (byte) 0xF0;
        int sum = 0;
        for (int i = 0; i < body.length; i++) {
            out[i + 1] = body[i];
            sum += (body[i] & 0xFF);
        }
        out[out.length - 1] = (byte) (sum & 0xFF);
        return out;
    }

    private void sendPacket(byte[] packet) {
        IBinder r = remote;
        if (r == null) return;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(SVC_DESC);
            data.writeByteArray(packet);
            r.transact(TX_REQUEST, data, reply, 0);
            reply.readException();
        } catch (RemoteException ignored) {
        } finally {
            reply.recycle();
            data.recycle();
        }
    }
}
