package com.carwash.controller.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Map;

@Data
@AllArgsConstructor
public class PublicReviewSummaryResponse {

    private long totalCount;
    /** 平均分數，四捨五入到小數第一位；沒有評價時為 0 */
    private double averageRating;
    /** 星等 1~5 → 評價數，沒有評價的星等也會列出（0） */
    private Map<Integer, Long> ratingCounts;
}
