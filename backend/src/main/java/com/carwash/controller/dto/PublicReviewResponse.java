package com.carwash.controller.dto;

import com.carwash.entity.Review;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 公開評價：不含真實姓名、車牌、會員 id，帳號只顯示部分字元 */
@Data
@AllArgsConstructor
public class PublicReviewResponse {

    private Long id;
    /** 半隱藏的會員帳號，例如 member01 → me***1 */
    private String maskedUsername;
    private Integer rating;
    private String comment;
    private String imageUrl;
    private String serviceName;
    private LocalDate reservationDate;
    private LocalDateTime createdAt;

    public static PublicReviewResponse from(Review review) {
        return new PublicReviewResponse(
                review.getId(),
                maskUsername(review.getMember().getUsername()),
                review.getRating(),
                review.getComment(),
                review.getImageUrl(),
                review.getReservation().serviceNames(),
                review.getReservation().getReservationDate(),
                review.getCreatedAt()
        );
    }

    /**
     * 帳號半隱藏：中間固定換成 3 個 *（不透露長度）。
     * 5 字以上留前 2 後 1；3~4 字留前 1 後 1；2 字以下只留第 1 個字。
     */
    public static String maskUsername(String username) {
        if (username == null || username.isBlank()) {
            return "***";
        }
        int n = username.length();
        if (n >= 5) {
            return username.substring(0, 2) + "***" + username.substring(n - 1);
        }
        if (n >= 3) {
            return username.charAt(0) + "***" + username.charAt(n - 1);
        }
        return username.charAt(0) + "***";
    }
}
