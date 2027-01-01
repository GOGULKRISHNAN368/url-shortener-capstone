package com.gogul.urlshortener.controller;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

class ImportControllerTest {
    @Test void oneColumnAndQuotedComma() {
        assertThat(ImportController.parse("url\r\n\"https://example.org/a,b\"\r\n"))
                .containsExactly("https://example.org/a,b");
    }
    @Test void rejectsUnexpectedColumnsAndFormulas() {
        for (String input:new String[]{"url\n=2+2","url\nhttp://example.org/,foo","url\nfile:///tmp",
                "url\n"+"https://example.org\n".repeat(501)}) {
            assertThatThrownBy(()->ImportController.parse(input)).isInstanceOf(ResponseStatusException.class);
        }
    }
}
