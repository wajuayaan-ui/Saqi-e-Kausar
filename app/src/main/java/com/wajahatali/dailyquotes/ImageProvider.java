package com.wajahatali.dailyquotes;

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
import java.io.FileOutputStream;
import java.io.IOException;

/** Lets the app the user picked read one shared quote picture, and nothing else. */
public final class ImageProvider extends ContentProvider {

    static Uri save(Context c, byte[] picture) throws IOException {
        File dir = dir(c);
        dir.mkdirs();
        File[] old = dir.listFiles();
        // Keep pictures for an hour, because the other app may still be reading the last one.
        if (old != null) for (File f : old) if (System.currentTimeMillis() - f.lastModified() > 3600000L) f.delete();
        File f = new File(dir, "quote-" + System.currentTimeMillis() + ".jpg");
        FileOutputStream out = new FileOutputStream(f);
        try {
            out.write(picture);
        } finally {
            out.close();
        }
        return Uri.parse("content://" + c.getPackageName() + ".images/" + f.getName());
    }

    private static File dir(Context c) {
        return new File(c.getCacheDir(), "shared");
    }

    private File file(Uri uri) throws FileNotFoundException {
        String name = uri.getLastPathSegment();
        if (name == null || !name.matches("quote-\\d+\\.jpg")) throw new FileNotFoundException();
        return new File(dir(getContext()), name);
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] columns, String where, String[] args, String sort) {
        String[] cols = columns != null ? columns : new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor c = new MatrixCursor(cols, 1);
        try {
            File f = file(uri);
            Object[] row = new Object[cols.length];
            for (int i = 0; i < cols.length; i++) {
                if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = "Saqi-e-Kausar.jpg";
                else if (OpenableColumns.SIZE.equals(cols[i])) row[i] = f.length();
            }
            c.addRow(row);
        } catch (FileNotFoundException ignored) { }
        return c;
    }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { return "image/jpeg"; }
    @Override public Uri insert(Uri uri, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String w, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues v, String w, String[] a) { throw new UnsupportedOperationException(); }
}
