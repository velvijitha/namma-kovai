package com.nammakovai.common;

import static org.assertj.core.api.Assertions.assertThat;

import com.nammakovai.common.validation.Texts;
import org.junit.jupiter.api.Test;

class TextsTests {

    @Test
    void cleanTurnsEmptyIntoNull() {
        assertThat(Texts.clean("  hello ")).isEqualTo("hello");
        assertThat(Texts.clean("   ")).isNull();
        assertThat(Texts.clean(null)).isNull();
    }

    @Test
    void removesTagsButKeepsNormalText() {
        assertThat(Texts.withoutHtml("<b>Nice</b> <img src=x onerror=alert(1)>place")).isEqualTo("Nice place");
        assertThat(Texts.withoutHtml("<scr<b>ipt>alert(1)</scr<b>ipt>")).isEqualTo("alert(1)");
        assertThat(Texts.withoutHtml("I <3 it, 5 < 6 & 7 > 2")).isEqualTo("I <3 it, 5 < 6 & 7 > 2");
        assertThat(Texts.withoutHtml("<br>")).isNull();
        assertThat(Texts.withoutHtml(null)).isNull();
    }
}
