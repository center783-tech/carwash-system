package com.carwash.service;

import com.github.houbb.sensitive.word.bs.SensitiveWordBs;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 髒話／不當字詞偵測，使用 sensitive-word 套件的內建詞庫。
 * 繁體、全形、大小寫、重複字、中間夾符號（例如「幹.你」）都會一併比對。
 */
@Component
public class ProfanityFilter {

    private final SensitiveWordBs wordBs = SensitiveWordBs.newInstance()
            .ignoreCase(true)
            .ignoreWidth(true)
            .ignoreChineseStyle(true)
            .ignoreRepeat(true)
            .ignoreNumStyle(true)
            .ignoreEnglishStyle(true)
            // 只偵測詞庫字詞，不把數字、Email、網址當成敏感詞
            .enableNumCheck(false)
            .enableEmailCheck(false)
            .enableUrlCheck(false)
            .init();

    public boolean contains(String text) {
        return text != null && !text.isBlank() && wordBs.contains(text);
    }

    /** 找出文字中所有不當字詞（原文寫法，不重複） */
    public List<String> findAll(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        return wordBs.findAll(text).stream().distinct().toList();
    }
}
