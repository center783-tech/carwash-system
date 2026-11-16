package com.carwash.repository;

import com.carwash.constant.PhotoCategory;
import com.carwash.entity.OrderPhoto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface OrderPhotoRepository extends JpaRepository<OrderPhoto, Long> {

    @Query("select p from OrderPhoto p left join fetch p.employee where p.reservationId = :id order by p.id")
    List<OrderPhoto> findByReservation(@Param("id") Long reservationId);

    @Query("select p from OrderPhoto p left join fetch p.employee where p.walkInOrderId = :id order by p.id")
    List<OrderPhoto> findByWalkInOrder(@Param("id") Long walkInOrderId);

    long countByReservationIdAndCategory(Long reservationId, PhotoCategory category);

    long countByWalkInOrderIdAndCategory(Long walkInOrderId, PhotoCategory category);
}
