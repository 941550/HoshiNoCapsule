package com.hoshinocapsule;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.FileNotFoundException;

/** 给系统安装器只读授权缓存目录中的 update.apk（严格限制 URI 文件名防止路径越界）。 */
public class ApkProvider extends ContentProvider {
    public static final String AUTHORITY = "com.hoshinocapsule.files";
    public static final String APK_NAME = "update.apk";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (uri == null || !APK_NAME.equals(uri.getLastPathSegment())) {
            throw new FileNotFoundException("Invalid APK URI");
        }
        if (mode != null && !"r".equals(mode)) {
            throw new SecurityException("Read-only provider");
        }
        Context ctx = getContext();
        if (ctx == null) {
            throw new FileNotFoundException("Context unavailable");
        }
        File f = new File(ctx.getCacheDir(), APK_NAME);
        if (!f.exists()) {
            throw new FileNotFoundException(f.getAbsolutePath());
        }
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs,
                        String sortOrder) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
