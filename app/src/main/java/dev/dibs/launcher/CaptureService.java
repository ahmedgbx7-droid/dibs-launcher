package dev.dibs.launcher;

import android.app.*;
import android.content.Intent;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.concurrent.*;

/** Holds the screen capture permission. Captures only when asked, so it is idle otherwise. */
public class CaptureService extends Service {
    static volatile CaptureService instance;
    private MediaProjection projection;
    private HandlerThread thread;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("c", "Screen capture", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, "c").setContentTitle("Dibs can take screenshots")
                .setSmallIcon(android.R.drawable.ic_menu_camera).build());
        if (i == null) { stopSelf(); return START_NOT_STICKY; }
        if (projection != null) projection.stop();
        projection = getSystemService(MediaProjectionManager.class)
                .getMediaProjection(i.getIntExtra("result", 0), i.getParcelableExtra("data"));
        if (thread == null) { thread = new HandlerThread("capture"); thread.start(); }
        instance = this;
        return START_NOT_STICKY;
    }

    synchronized byte[] shot(int maxWidth, int[] size) throws Exception {
        DisplayMetrics m = new DisplayMetrics();
        getSystemService(WindowManager.class).getDefaultDisplay().getRealMetrics(m);
        final int w = m.widthPixels, h = m.heightPixels;
        ImageReader reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2);
        final CountDownLatch latch = new CountDownLatch(1);
        final Bitmap[] out = new Bitmap[1];
        reader.setOnImageAvailableListener(r -> {
            try (Image img = r.acquireLatestImage()) {
                if (img == null || out[0] != null) return;
                Image.Plane p = img.getPlanes()[0];
                ByteBuffer buf = p.getBuffer();
                Bitmap full = Bitmap.createBitmap(p.getRowStride() / p.getPixelStride(), h, Bitmap.Config.ARGB_8888);
                full.copyPixelsFromBuffer(buf);
                out[0] = Bitmap.createBitmap(full, 0, 0, w, h);
                latch.countDown();
            }
        }, new Handler(thread.getLooper()));
        VirtualDisplay display = projection.createVirtualDisplay("dibs", w, h, m.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, null);
        boolean ok;
        try { ok = latch.await(3, TimeUnit.SECONDS); }
        finally { display.release(); reader.close(); }
        if (!ok) throw new Exception("No frame. Allow screenshots again in the app.");
        Bitmap b = out[0];
        if (maxWidth > 0 && maxWidth < w) b = Bitmap.createScaledBitmap(b, maxWidth, h * maxWidth / w, true);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 75, bytes);
        size[0] = w; size[1] = h; size[2] = b.getWidth(); size[3] = b.getHeight();
        return bytes.toByteArray();
    }

    @Override public void onDestroy() {
        instance = null;
        if (projection != null) projection.stop();
        if (thread != null) thread.quit();
    }
}
