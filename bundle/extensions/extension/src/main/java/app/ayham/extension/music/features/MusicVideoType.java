package app.ayham.extension.music.features;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * What YT says the playing and next ids are: the music-video flag automix needs (a video's own intro
 * and outro rule out a loop mix), and the explicit mark the addon search prefers rows by. Songs in
 * place of videos come from Morphe's "Always play the song version".
 */
public final class MusicVideoType {
    private static final String TAG = "Ayham";
    private static final String QUEUE_URL = "https://music.youtube.com/youtubei/v1/music/get_queue?prettyPrint=false";
    private static final String VIDEO = "MUSIC_VIDEO_TYPE_OMV";
    private static final String CLIENT_VERSION = "1.20260914.01.00";

    private static final Map<String, String> types = Collections.synchronizedMap(new HashMap<>());
    /** Ids with YT's explicit mark. */
    private static final Set<String> explicit = Collections.synchronizedSet(new HashSet<>());
    /** Ids asked for (not again), and the ones still waiting for their answer. */
    private static final Set<String> asked = Collections.synchronizedSet(new HashSet<>());
    private static final Map<String, CountDownLatch> waiting = new ConcurrentHashMap<>();
    /** When a lookup failed on the network (elapsedRealtime ms): asked again RETRY_MS later. */
    private static final Map<String, Long> failedAt = Collections.synchronizedMap(new HashMap<>());
    private static final long RETRY_MS = 60_000;
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();

    private MusicVideoType() {
    }

    /** The type learned elsewhere (a download's player data). */
    static void note(String videoId, String type) {
        if (videoId != null && type != null && !type.isEmpty()) types.put(videoId, type);
    }

    static boolean musicVideo(String videoId) {
        return VIDEO.equals(types.get(videoId));
    }

    /**
     * TRUE when YT marks the song explicit, else null: no mark says nothing (protocol.md §7). Asks when
     * nobody has yet and waits up to waitMs for the answer; not on the main thread.
     */
    public static Boolean explicit(String videoId, long waitMs) {
        if (videoId == null) return null;
        request(videoId);
        CountDownLatch l = waiting.get(videoId);
        if (l != null) {
            try {
                //noinspection ResultOfMethodCallIgnored
                l.await(waitMs, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        return explicit.contains(videoId) ? Boolean.TRUE : null;
    }

    /** A lookup that failed at [failedAt] (null: none did) isn't tried again yet. */
    static boolean held(Long failedAt, long now) {
        return failedAt != null && now - failedAt < RETRY_MS;
    }

    /** Looks the id up once, in the background; again after a network failure. */
    public static synchronized void request(String videoId) {
        if (videoId == null || videoId.isEmpty() || asked.contains(videoId)
                || held(failedAt.get(videoId), SystemClock.elapsedRealtime())) return;
        CountDownLatch answered = new CountDownLatch(1);
        waiting.put(videoId, answered);
        asked.add(videoId);
        worker.execute(() -> {
            try {
                Said s = said(lookup(videoId));
                note(videoId, s.type);
                if (s.explicit) explicit.add(videoId);
                failedAt.remove(videoId);
                Log.i(TAG, "video type " + videoId + ": " + (s.type.isEmpty() ? "unknown" : s.type) + (s.explicit ? ", explicit" : ""));
            } catch (IOException e) {
                failedAt.put(videoId, SystemClock.elapsedRealtime());
                asked.remove(videoId);
                Log.i(TAG, "video type " + videoId + " failed: " + e);
            } catch (Throwable t) {
                Log.i(TAG, "video type " + videoId + " failed: " + t);
            } finally {
                waiting.remove(videoId);
                answered.countDown();
            }
        });
    }

    private static JSONObject lookup(String videoId) throws Exception {
        JSONObject body = new JSONObject().put("videoIds", new JSONArray().put(videoId)).put("context", new JSONObject()
                .put("client", new JSONObject().put("clientName", "WEB_REMIX")
                        .put("clientVersion", CLIENT_VERSION).put("hl", "en").put("gl", "US")));
        HttpURLConnection c = (HttpURLConnection) new URL(QUEUE_URL).openConnection();
        c.setConnectTimeout(10_000);
        c.setReadTimeout(15_000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("User-Agent", "Mozilla/5.0");
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        // the connection goes in every case, a failed send too
        try {
            try (OutputStream out = c.getOutputStream()) {
                out.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            int code = c.getResponseCode();
            // an error has nothing to read (and its body may be null)
            if (code >= 400) throw new java.io.IOException("HTTP " + code);
            return read(c);
        } finally {
            c.disconnect();
        }
    }

    private static JSONObject read(HttpURLConnection c) throws Exception {
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            // an answer is a few KB
            HlsClip.capped(in, buf, 4L * 1024 * 1024);
            return new JSONObject(buf.toString("UTF-8"));
        }
    }

    /** One song's row in YT's queue answer. */
    static final class Said {
        String type = "";
        boolean explicit;
    }

    static Said said(JSONObject answer) {
        Said out = new Said();
        JSONObject row = at(answer.optJSONArray("queueDatas"), "content");
        if (row != null && row.has("playlistPanelVideoWrapperRenderer"))
            row = in(row, "playlistPanelVideoWrapperRenderer", "primaryRenderer");
        row = in(row, "playlistPanelVideoRenderer");
        if (row == null) return out;
        JSONObject config = in(row, "navigationEndpoint", "watchEndpoint", "watchEndpointMusicSupportedConfigs", "watchEndpointMusicConfig");
        if (config != null) out.type = config.optString("musicVideoType", "");
        JSONArray badges = row.optJSONArray("badges");
        for (int i = 0; badges != null && i < badges.length(); i++) {
            JSONObject icon = in(badges.optJSONObject(i), "musicInlineBadgeRenderer", "icon");
            if (icon != null && "MUSIC_EXPLICIT_BADGE".equals(icon.optString("iconType"))) out.explicit = true;
        }
        return out;
    }

    private static JSONObject at(JSONArray a, String key) {
        return a == null ? null : in(a.optJSONObject(0), key);
    }

    private static JSONObject in(JSONObject o, String... path) {
        for (String p : path) o = o == null ? null : o.optJSONObject(p);
        return o;
    }

    /**
     * Once: our "Always play the song version" switch (on unless turned off) becomes Morphe's
     * AUTO_SONG_VERSION, which replaced ours.
     */
    static void migrateAutoSong(Context context) {
        if (context == null) return;
        try {
            SharedPreferences prefs = context.getSharedPreferences("morphe_prefs", Context.MODE_PRIVATE);
            if (prefs.getBoolean("ayham_autoSongMigrated", false)) return;
            boolean ours = prefs.getBoolean("ayham_autoSong", true);
            if (ours) {
                Object setting = Class.forName("app.morphe.extension.music.settings.Settings")
                        .getField("AUTO_SONG_VERSION").get(null);
                for (java.lang.reflect.Method m : setting.getClass().getMethods()) {
                    if (m.getName().equals("save") && m.getParameterTypes().length == 1) {
                        m.invoke(setting, Boolean.TRUE);
                        break;
                    }
                }
            }
            prefs.edit().remove("ayham_autoSong").putBoolean("ayham_autoSongMigrated", true).apply();
            Log.i(TAG, "song version: ours was " + (ours ? "on" : "off")
                    + (ours ? ", Morphe's Always play the song version is on now" : ", Morphe's left as it is"));
        } catch (Throwable t) {
            Log.i(TAG, "song version migration failed: " + t);
        }
    }

    private static final String DONT_PLAY_VIDEO = "pref_key_dont_play_video";

    /**
     * Morphe's "Always play the song version" only acts while YT's own "Don't play music videos"
     * (Settings, Data saving) is on, so that turns on once per account: only when the account never
     * set it, and never again after, so turning it off in YT sticks. YT keeps it in its account
     * preferences (Morphe holds the wrapper), every key prefixed "<account id>_", just "_" signed out.
     * Runs on each activity create and resume, which also catches an account switch.
     */
    static void noVideoDefault(Context context) {
        if (context == null) return;
        try {
            Field f = Class.forName("app.morphe.extension.music.patches.AutoSongVersionPatch")
                    .getDeclaredField("accountPreferences");
            f.setAccessible(true);
            SharedPreferences account = (SharedPreferences) f.get(null);
            if (account == null) return; // not built yet: the next resume tries again
            String identity = accountId(account);
            if (identity == null) return;
            SharedPreferences ours = context.getSharedPreferences("morphe_prefs", Context.MODE_PRIVATE);
            if (applyNoVideoDefault(ours, account, identity)) {
                Log.i(TAG, "Don't play music videos: on by default for "
                        + (identity.isEmpty() ? "signed out" : "this account"));
            }
        } catch (Throwable t) {
            Log.i(TAG, "Don't play music videos default failed: " + t);
        }
    }

    /** The current account id, from the wrapper's key prefix ("<id>_"): its one String-to-String method. */
    static String accountId(SharedPreferences account) throws Exception {
        for (Method m : account.getClass().getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (m.getReturnType() == String.class && p.length == 1 && p[0] == String.class
                    && !Modifier.isStatic(m.getModifiers())) {
                m.setAccessible(true);
                String prefix = (String) m.invoke(account, "");
                return prefix != null && prefix.endsWith("_") ? prefix.substring(0, prefix.length() - 1) : null;
            }
        }
        return null;
    }

    /** Writes true only when the account never had the key and this identity was never done. */
    static boolean applyNoVideoDefault(SharedPreferences ours, SharedPreferences account, String identity) {
        String marker = "ayham_noVideoDefault_" + (identity.isEmpty() ? "signedOut" : identity);
        if (ours.getBoolean(marker, false)) return false;
        boolean write = !account.contains(DONT_PLAY_VIDEO);
        if (write) account.edit().putBoolean(DONT_PLAY_VIDEO, true).apply();
        ours.edit().putBoolean(marker, true).apply();
        return write;
    }
}
