package it.valori.batteria;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;

/**
 * Passa all'installatore di Android l'APK dell'aggiornamento scaricato, con un indirizzo content:// e il permesso di lettura
 * dato solo a lui (grantUriPermissions): fa quello che farebbe FileProvider, ma senza aggiungere librerie.
 * Espone un solo file (cache/updates/Battery-update.apk), solo in lettura; non è esportato, quindi nessun'altra app lo apre da sola.
 */
public final class ApkProvider extends ContentProvider {
    static final String DIR = "updates", FILE = "Battery-update.apk", MIME = "application/vnd.android.package-archive";

    static Uri uri(Context c) {
        return new Uri.Builder().scheme("content").authority(c.getPackageName() + ".apk").appendPath(FILE).build();
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    /** Il file, solo se l'indirizzo è esattamente quello atteso (niente percorsi diversi o ".."). */
    private File target(Uri u) throws FileNotFoundException {
        List<String> seg = u.getPathSegments();
        Context c = getContext();
        if (c == null || seg.size() != 1 || !FILE.equals(seg.get(0))) throw new FileNotFoundException();
        File f = new File(new File(c.getCacheDir(), DIR), FILE);
        if (!f.isFile()) throw new FileNotFoundException();
        return f;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new SecurityException("solo lettura");
        return ParcelFileDescriptor.open(target(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        File f;
        try {
            f = target(uri);
        } catch (FileNotFoundException e) {
            return null;
        }
        String[] cols = projection != null ? projection : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = FILE;
            else if (OpenableColumns.SIZE.equals(cols[i])) row[i] = f.length();
        }
        MatrixCursor c = new MatrixCursor(cols, 1);
        c.addRow(row);
        return c;
    }

    @Override
    public String getType(Uri uri) {
        return MIME;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("sola lettura");
    }

    @Override
    public int delete(Uri uri, String selection, String[] args) {
        throw new UnsupportedOperationException("sola lettura");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] args) {
        throw new UnsupportedOperationException("sola lettura");
    }
}
