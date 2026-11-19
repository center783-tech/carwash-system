package com.carwash.repository;

import com.carwash.entity.OrderMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrderMessageRepository extends JpaRepository<OrderMessage, Long> {

    Optional<OrderMessage> findByReservationId(Long reservationId);

    Optional<OrderMessage> findByWalkInOrderId(Long walkInOrderId);

    List<OrderMessage> findByReservationIdIn(Collection<Long> reservationIds);
}
