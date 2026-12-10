package ba.spd.nedim;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Ažuriranje iz aplikacije: preuzme novi APK i preda ga sistemskom PackageInstaller-u.
 * Android prihvata ažuriranje samo ako je potpisano istim ključem kao instalirana aplikacija.
 */
final class Updater {
    static final String ACTION = "ba.spd.nedim.INSTALL_RESULT";
    private static volatile boolean busy;

    private Updater() { }

    @SuppressWarnings("deprecation")
    static int versionCode(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode; } catch (Exception e) { return 0; }
    }

    static void toast(final Activity a, final String t) {
        a.runOnUiThread(new Runnable() { public void run() { Toast.makeText(a, t, Toast.LENGTH_LONG).show(); } });
    }

    /** Samo https adrese; preuzimanje i instalacija idu u pozadinskoj niti. */
    static void install(final Activity a, final String url) {
        if (!url.startsWith("https://")) { toast(a, "Neispravna adresa ažuriranja."); return; }
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            toast(a, "Dozvoli instalaciju iz ove aplikacije, pa ponovo klikni Ažuriraj.");
            a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
            return;
        }
        if (busy) return;
        busy = true;
        toast(a, "Preuzimam ažuriranje…");
        new Thread(new Runnable() {
            public void run() {
                try {
                    File f = download(a, url);
                    commit(a, f);
                } catch (Exception e) {
                    toast(a, "Ažuriranje nije uspjelo: " + e.getMessage());
                } finally {
                    busy = false;
                }
            }
        }).start();
    }

    private static File download(Context c, String url) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setConnectTimeout(15000);
        con.setReadTimeout(30000);
        if (con.getResponseCode() != 200) throw new Exception("server je vratio " + con.getResponseCode());
        File f = new File(c.getCacheDir(), "update.apk");
        InputStream in = con.getInputStream();
        OutputStream out = new FileOutputStream(f);
        try {
            byte[] buf = new byte[65536];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        } finally {
            out.close();
            in.close();
            con.disconnect();
        }
        // APK je zip arhiva (počinje s "PK"); veličina nije pouzdana provjera jer je ova aplikacija mala (~80 KB).
        boolean zip = false;
        InputStream chk = new FileInputStream(f);
        try { zip = chk.read() == 'P' && chk.read() == 'K'; } finally { chk.close(); }
        if (!zip || f.length() < 10000) throw new Exception("preuzeti fajl nije ispravan APK (" + f.length() + " B)");
        return f;
    }

    private static void commit(Context c, File f) throws Exception {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        int id = pi.createSession(new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL));
        PackageInstaller.Session s = pi.openSession(id);
        try {
            OutputStream out = s.openWrite("update", 0, f.length());
            InputStream in = new FileInputStream(f);
            try {
                byte[] buf = new byte[65536];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
                s.fsync(out);
            } finally {
                in.close();
                out.close();
            }
            Intent i = new Intent(c, InstallReceiver.class).setAction(ACTION);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            s.commit(PendingIntent.getBroadcast(c, id, i, flags).getIntentSender());
        } finally {
            s.close();
        }
    }
}
