package com.example.smartrecipe.utils;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.AssetManager;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;

import androidx.core.content.ContextCompat;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class GallerySeeder {

    private static final String TAG = "GallerySeeder";
    private static final String PREF_NAME = "SmartRecipeGalleryPrefs";
    private static final String KEY_SEEDED = "seeded_recipes_v1";
    private static final String ASSET_DIR = "recipes";
    private static final String ALBUM_NAME = "SmartRecipe";

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    public static void seedRecipeImagesIfNeeded(Context context) {
        final Context appContext = context.getApplicationContext();
        SharedPreferences prefs = appContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        if (prefs.getBoolean(KEY_SEEDED, false)) {
            return;
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            int perm = ContextCompat.checkSelfPermission(appContext, Manifest.permission.WRITE_EXTERNAL_STORAGE);
            if (perm != PackageManager.PERMISSION_GRANTED) {
                return;
            }
        }

        EXECUTOR.execute(() -> {
            try {
                AssetManager assets = appContext.getAssets();
                String[] files = assets.list(ASSET_DIR);
                if (files == null || files.length == 0) {
                    return;
                }

                int savedCount = 0;
                for (String fileName : files) {
                    if (saveAssetToGallery(appContext, assets, fileName)) {
                        savedCount++;
                    }
                }

                if (savedCount > 0) {
                    prefs.edit().putBoolean(KEY_SEEDED, true).apply();
                    Log.d(TAG, "Added " + savedCount + " recipe images to Gallery.");
                }
            } catch (Exception e) {
                Log.e(TAG, "Error seeding recipe images to Gallery", e);
            }
        });
    }

    private static boolean saveAssetToGallery(Context context, AssetManager assets, String fileName) {
        String assetPath = ASSET_DIR + "/" + fileName;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentResolver resolver = context.getContentResolver();
            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME, fileName);
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + File.separator + ALBUM_NAME);
            values.put(MediaStore.Images.Media.IS_PENDING, 1);

            Uri uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (uri == null) {
                return false;
            }

            try (InputStream in = assets.open(assetPath);
                 OutputStream out = resolver.openOutputStream(uri)) {
                if (out == null) {
                    resolver.delete(uri, null, null);
                    return false;
                }
                copyStream(in, out);
                values.clear();
                values.put(MediaStore.Images.Media.IS_PENDING, 0);
                resolver.update(uri, values, null, null);
                return true;
            } catch (Exception e) {
                resolver.delete(uri, null, null);
                Log.e(TAG, "Failed to save " + fileName, e);
                return false;
            }
        } else {
            File picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES);
            File albumDir = new File(picturesDir, ALBUM_NAME);
            if (!albumDir.exists() && !albumDir.mkdirs()) {
                return false;
            }
            File outFile = new File(albumDir, fileName);
            if (outFile.exists()) {
                return true;
            }
            try (InputStream in = assets.open(assetPath);
                 OutputStream out = new FileOutputStream(outFile)) {
                copyStream(in, out);
                MediaScannerConnection.scanFile(context, new String[]{outFile.getAbsolutePath()}, new String[]{"image/jpeg"}, null);
                return true;
            } catch (Exception e) {
                Log.e(TAG, "Failed to save legacy " + fileName, e);
                return false;
            }
        }
    }

    private static void copyStream(InputStream in, OutputStream out) throws Exception {
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
        out.flush();
    }
}
