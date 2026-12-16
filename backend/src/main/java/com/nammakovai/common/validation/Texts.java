package com.nammakovai.common.validation;

import java.util.regex.Pattern;

/** Small helpers for text typed by people. */
public final class Texts {

    /** Something like <b>, </p> or <img src=x>. A heart <3 is not a tag and stays. */
    private static final Pattern HTML_TAG = Pattern.compile("</?[a-zA-Z][^<>]*>");

    private Texts() {
    }

    /** Removes spaces around the text. An empty text becomes null, which means "not given". */
    public static String clean(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    /**
     * Removes HTML tags. This is an extra safety net: the real protection is that the
     * frontend shows this text as text and never as HTML. Call it only for text whose
     * length is already checked.
     */
    public static String withoutHtml(String text) {
        if (text == null) {
            return null;
        }
        // Repeated, because removing the inner tag of "<scr<b>ipt>" creates a new one.
        String result = text;
        String previous;
        do {
            previous = result;
            result = HTML_TAG.matcher(previous).replaceAll("");
        } while (!result.equals(previous));
        return clean(result);
    }
}
