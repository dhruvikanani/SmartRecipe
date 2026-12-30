package com.example.smartrecipe.utils;

import android.content.Context;
import android.widget.ImageView;

import com.bumptech.glide.Glide;
import com.example.smartrecipe.R;

public class ImageUtils {

    public static String resolveUrl(String path) {
        if (path == null || path.trim().isEmpty()) {
            return null;
        }
        String trimmed = path.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        String baseUrl = Constants.BASE_URL.trim();
        if (trimmed.startsWith("/")) {
            return baseUrl + trimmed.substring(1);
        }
        return baseUrl + trimmed;
    }

    public static void loadRecipeImage(Context context, String path, ImageView imageView) {
        String url = resolveUrl(path);
        Glide.with(context)
                .load(url)
                .placeholder(R.drawable.ic_recipe_placeholder)
                .error(R.drawable.ic_recipe_placeholder)
                .centerCrop()
                .into(imageView);
    }

    public static void loadProfileImage(Context context, String path, ImageView imageView) {
        String url = resolveUrl(path);
        Glide.with(context)
                .load(url)
                .placeholder(R.drawable.ic_person)
                .error(R.drawable.ic_person)
                .circleCrop()
                .into(imageView);
    }
}
