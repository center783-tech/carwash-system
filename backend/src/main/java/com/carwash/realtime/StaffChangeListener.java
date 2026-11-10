package com.carwash.realtime;

import com.carwash.entity.Payment;
import com.carwash.entity.Reservation;
import com.carwash.entity.WalkInOrder;
import jakarta.persistence.PostPersist;
import jakarta.persistence.PostRemove;
import jakarta.persistence.PostUpdate;
import lombok.extern.slf4j.Slf4j;

/**
 * JPA 實體監聽器：預約、付款、現場單只要新增／修改／刪除，就通知平板。
 * 掛在實體上（@EntityListeners），所以不管是哪支 API 或排程改的都會通知到。
 * 推播失敗不能影響原本的交易，所以一律吞掉例外。
 */
@Slf4j
public class StaffChangeListener {

    private static volatile StaffEventBroadcaster broadcaster;

    static void setBroadcaster(StaffEventBroadcaster b) {
        broadcaster = b;
    }

    @PostPersist
    @PostUpdate
    @PostRemove
    public void onChange(Object entity) {
        StaffEventBroadcaster b = broadcaster;
        if (b == null) {
            return;
        }
        String type;
        if (entity instanceof Reservation || entity instanceof Payment) {
            type = "reservation";
        } else if (entity instanceof WalkInOrder) {
            type = "walk-in";
        } else {
            return;
        }
        try {
            b.publishAfterCommit(type);
        } catch (RuntimeException e) {
            log.warn("推播通知失敗：{}", e.getMessage());
        }
    }
}
