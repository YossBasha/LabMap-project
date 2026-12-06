package com.example.labmap.data;

import android.content.Context;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Reads the starter data from assets/labmap_seed.json (uploaded to Firebase once by an admin). */
public final class SeedLoader {
    public static final String ASSET_NAME = "labmap_seed.json";

    private SeedLoader() {}

    public static JSONObject load(Context context) throws JSONException {
        try (InputStream in = context.getAssets().open(ASSET_NAME)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            return new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new JSONException("Could not read " + ASSET_NAME + ": " + e.getMessage());
        }
    }
}
