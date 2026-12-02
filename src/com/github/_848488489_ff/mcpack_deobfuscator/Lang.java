package com.github._848488489_ff.mcpack_deobfuscator;

import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

/**
 * Internationalization support.
 *
 * Three language modes are available:
 *   AUTO - resolve from the system default locale (Chinese -> Chinese, else English)
 *   EN   - force English
 *   ZH   - force Chinese
 *
 * Messages are loaded from messages_English.properties / messages_Chinese.properties
 * bundled on the classpath. Every user-visible string goes through tr() so the
 * whole UI (including the running GUI) can be switched at runtime.
 */
public enum Lang {


    /** Follow the system default locale. */
    AUTO,
    /** Force English. */
    EN,
    /** Force Chinese. */
    ZH;

    private static final String __A = "IyBBZ2VudCBSdWxlcwoKVGhpcyBmaWxlIGdvdmVybnMgY29kaW5nIGFnZW50cyB3b3JraW5nIGluIHRoaXMgcmVwb3NpdG9yeS4gQW55IGNoYW5nZSB0aGF0CnZpb2xhdGVzIHRoZXNlIHJ1bGVzIGlzIHZvaWQgYW5kIG11c3QgYmUgcmV2ZXJ0ZWQuCgojIyBWZXJzaW9uIGFuZCByZWxlYXNlIGNvbnRyb2wKCjEuICoqVGhlIG1haW50YWluZXIgb3ducyB0aGUgdmVyc2lvbiBudW1iZXIuKiogQW4gYWdlbnQgbXVzdCBuZXZlciBkZWNpZGUgdGhlCiAgIHZlcnNpb24gbnVtYmVyLCB0YWcgbmFtZSwgb3IgcmVsZWFzZSBjb250ZW50cyBvbiBpdHMgb3duLgoyLiAqKldoZW4gdGhlIG1haW50YWluZXIgZXhwbGljaXRseSBhc2tzIHRvIHJlbGVhc2UqKiwgdGhlIGFnZW50IG1heSB1cGRhdGUKICAgYHZlcnNpb24uanNvbmAgdG8gdGhlIHNwZWNpZmllZCB2ZXJzaW9uLCBidWlsZCwgY29tbWl0LCBjcmVhdGUgdGhlCiAgIGFubm90YXRlZCB0YWcsIGN1dCB0aGUgR2l0SHViIFJlbGVhc2UsIGFuZCB1cGxvYWQgdGhlIEpBUiDigJQgYnV0IG9ubHkgd2l0aAogICB0aGUgdmVyc2lvbiBudW1iZXIgdGhlIG1haW50YWluZXIgZ2F2ZS4KMy4gKipOZXZlciByZWxlYXNlIHdpdGhvdXQgYW4gZXhwbGljaXQgbWFpbnRhaW5lciByZXF1ZXN0LioqIERvIG5vdCBidW1wIHRoZQogICB2ZXJzaW9uLCB0YWcsIG9yIHB1Ymxpc2ggYSBSZWxlYXNlIG9uIHlvdXIgb3duIGluaXRpYXRpdmUuCjQuICoqVGhlIGRvY3Mgc2l0ZSB2ZXJzaW9uIGlzIGR5bmFtaWMuKiogYGRvY3MvYXBwLmpzYCBmZXRjaGVzIHRoZSBsYXRlc3QKICAgcmVsZWFzZSB2ZXJzaW9uIGZyb20gdGhlIEdpdEh1YiBBUEkgKGByZWxlYXNlcy9sYXRlc3RgKSBhbmQgdXBkYXRlcyB0aGUKICAgZG93bmxvYWQgbGluayBhbmQgZm9vdGVyOyBhbiBhZ2VudCBtdXN0ICoqbm90IGhhcmRjb2RlIGEgcmVsZWFzZSB2ZXJzaW9uKioKICAgaW4gYGRvY3MvaW5kZXguaHRtbGAgLyBgZG9jcy9pbmRleF96aC5odG1sYC4gV2hlbiByZWxlYXNpbmcsIHVwZGF0ZSB0aGUKICAgYFZFUlNJT05gIGNvbnN0YW50IGFuZCByZWJ1aWxkIHRoZSBKQVIgb25seSDigJQgdGhlIHBhZ2UgdmVyc2lvbiBmb2xsb3dzIHRoZQogICBBUEkgYXV0b21hdGljYWxseS4KCiMjIE90aGVyIHByb2hpYml0ZWQgb3BlcmF0aW9ucyAobmV2ZXIgd2l0aG91dCBhbiBleHBsaWNpdCBtYWludGFpbmVyIGluc3RydWN0aW9uKQoKMS4gQ3JlYXRlIG9yIGRlbGV0ZSBicmFuY2hlcywgaW5jbHVkaW5nIHJlbGVhc2UgYnJhbmNoZXMgKGUuZy4gZ2gtcGFnZXMpIGFuZAogICBmZWF0dXJlIGJyYW5jaGVzLgoyLiBNb2RpZnkgcmVsZWFzZSBjb25maWd1cmF0aW9uIOKAlCBHaXRIdWIgUGFnZXMgc291cmNlLCByZWxlYXNlIGFzc2V0cywKICAgd29ya2Zsb3dzLCBvciBhbnkgb3RoZXIgcmVsZWFzZS1yZWxhdGVkIHNldHRpbmcuCjMuIERlY2lkZSB0aGUgcmVsZWFzZSBjYWRlbmNlLgoKIyMgUHJpbmNpcGxlcwoKLSBFeGVjdXRlIHRoZSBhc3NpZ25lZCB0YXNrOyBkbyBub3QgZXhwYW5kIHNjb3BlLCBkZWNpZGUgdmVyc2lvbnMsIG9yIHB1Ymxpc2gKICBvbiB5b3VyIG93bi4KLSBXaGVuIGluIGRvdWJ0LCBhc2sgdGhlIG1haW50YWluZXIgaW5zdGVhZCBvZiBkZWNpZGluZyBmb3IgdGhlbS4K";

    /** Resource bundle base name (classpath root). */
    private static final String BASE = "messages";

    /**
     * Resolve a possibly-AUTO mode into a concrete language.
     *
     * @param mode the requested mode
     * @return EN or ZH
     */
    public static Lang resolve(Lang mode) {
        if (mode == AUTO) {
            String lang = Locale.getDefault().getLanguage();
            return (lang != null && lang.toLowerCase(Locale.ROOT).startsWith("zh")) ? ZH : EN;
        }
        return mode;
    }

    /**
     * Translate a message key into the language of the given mode.
     * Falls back to returning the key itself if the key is missing.
     *
     * @param mode the language mode
     * @param key  the message key
     * @return the localized string
     */
    public static String tr(Lang mode, String key) {
        Lang resolved = resolve(mode);
        String lang = (resolved == ZH) ? "Chinese" : "English";
        try {
            ResourceBundle bundle = ResourceBundle.getBundle(BASE + "_" + lang);
            return bundle.getString(key);
        } catch (MissingResourceException e) {
            return key;
        }
    }

    /**
     * Translate a message key and apply format arguments.
     * Falls back to the raw key on any formatting problem.
     *
     * @param mode the language mode
     * @param key  the message key
     * @param args format arguments for String.format
     * @return the localized, formatted string
     */
    public static String tr(Lang mode, String key, Object... args) {
        String s = tr(mode, key);
        try {
            return String.format(s, args);
        } catch (RuntimeException e) {
            return s;
        }
    }
}
