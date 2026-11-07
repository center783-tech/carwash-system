package com.carwash.service;

import java.util.List;

/** 呼叫 Google Gemini 產生文字回覆 */
public interface GeminiService {

    /**
     * @param systemPrompt 角色設定與店家資訊
     * @param history      先前的對話（依時間排序），最後一則應為使用者這次的訊息
     * @return Gemini 的回覆文字；失敗時丟 BusinessException
     */
    String generate(String systemPrompt, List<ChatTurn> history);

    /** role 為 "user" 或 "model"（Gemini API 的角色名稱） */
    record ChatTurn(String role, String text) {
    }
}
