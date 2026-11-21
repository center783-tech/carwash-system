package com.carwash.controller.dto;

import com.carwash.entity.Reservation;
import com.carwash.entity.Review;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Data
@AllArgsConstructor
public class ReviewResponse {

    private Long id;
    private Long reservationId;
    private Long memberId;
    private String memberName;
    private Integer rating;
    private String comment;
    private String imageUrl;
    private LocalDateTime createdAt;
    /** 被評價的那筆訂單 */
    private LocalDate reservationDate;
    private LocalTime timeSlotStart;
    private String serviceName;
    private String plateNumber;

    public static ReviewResponse from(Review review) {
        Reservation r = review.getReservation();
        return new ReviewResponse(
                review.getId(),
                r.getId(),
                review.getMember().getId(),
                review.getMember().getRealName() != null ? review.getMember().getRealName() : review.getMember().getUsername(),
                review.getRating(),
                review.getComment(),
                review.getImageUrl(),
                review.getCreatedAt(),
                r.getReservationDate(),
                r.getTimeSlotStart(),
                r.serviceNames(),
                r.getVehicle() != null ? r.getVehicle().getPlateNumber() : null
        );
    }
}
