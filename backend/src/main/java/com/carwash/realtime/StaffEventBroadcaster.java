package com.carwash.realtime;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 推播給現場平板（Server-Sent Events）：線上預約、付款或現場單一有變動就通知平板重新載入，
 * 不用等下一次輪詢。只送「哪一類資料變了」，平板收到後自己呼叫 API 取最新資料。
 *
 * 連線放在記憶體裡，只適用單台後端；之後若開多台，要改用 Redis Pub/Sub 轉發事件。
 */
@Slf4j
@Component
public class StaffEventBroadcaster {

    /** 一條連線最長保留 30 分鐘，之後平板會自動重連（順便重新驗證 JWT） */
    static final long EMITTER_TIMEOUT_MS = 30 * 60 * 1000L;

    private static final String TX_RESOURCE_KEY = StaffEventBroadcaster.class.getName() + ".pending";

    /** 一條連線屬於哪間分店；branchId 為 null 的連線收到全部分店的事件 */
    private record Subscriber(SseEmitter emitter, Long branchId) {
    }

    private record Change(Long branchId, String type) {
    }

    private final List<Subscriber> subscribers = new CopyOnWriteArrayList<>();

    public StaffEventBroadcaster() {
        StaffChangeListener.setBroadcaster(this);
    }

    public SseEmitter subscribe(Long branchId) {
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        Subscriber subscriber = new Subscriber(emitter, branchId);
        emitter.onCompletion(() -> subscribers.remove(subscriber));
        emitter.onTimeout(() -> {
            subscribers.remove(subscriber);
            emitter.complete();
        });
        emitter.onError(e -> subscribers.remove(subscriber));
        subscribers.add(subscriber);
        // 連上就先送一筆，平板以此確認推播可用，並立刻同步一次資料
        send(subscriber, SseEmitter.event().name("ready").data("ok", MediaType.TEXT_PLAIN));
        return emitter;
    }

    public int connectionCount() {
        return subscribers.size();
    }

    /**
     * 交易提交後才推播（避免平板拿到還沒寫進資料庫的舊資料）；同一筆交易內同類變動只推一次。
     * 沒有交易時直接推播。
     */
    @SuppressWarnings("unchecked")
    public void publishAfterCommit(Long branchId, String type) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            broadcast(branchId, type);
            return;
        }
        Set<Change> pending = (Set<Change>) TransactionSynchronizationManager.getResource(TX_RESOURCE_KEY);
        if (pending == null) {
            Set<Change> types = new LinkedHashSet<>();
            TransactionSynchronizationManager.bindResource(TX_RESOURCE_KEY, types);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    TransactionSynchronizationManager.unbindResourceIfPossible(TX_RESOURCE_KEY);
                    if (status == STATUS_COMMITTED) {
                        types.forEach(c -> StaffEventBroadcaster.this.broadcast(c.branchId(), c.type()));
                    }
                }
            });
            pending = types;
        }
        pending.add(new Change(branchId, type));
    }

    /** 只通知這間分店的平板，以及不限分店的連線（總部） */
    public void broadcast(Long branchId, String type) {
        for (Subscriber s : subscribers) {
            if (s.branchId() == null || s.branchId().equals(branchId)) {
                send(s, SseEmitter.event().name("change").data(type, MediaType.TEXT_PLAIN));
            }
        }
    }

    /** 每 25 秒送一筆註解當心跳，避免 Nginx（預設 60 秒）或行動網路把閒置連線切斷 */
    @Scheduled(fixedRate = 25_000)
    public void heartbeat() {
        for (Subscriber s : subscribers) {
            send(s, SseEmitter.event().comment("ping"));
        }
    }

    private void send(Subscriber subscriber, SseEmitter.SseEventBuilder event) {
        SseEmitter emitter = subscriber.emitter();
        try {
            synchronized (emitter) {
                emitter.send(event);
            }
        } catch (IOException | IllegalStateException e) {
            // 平板斷線或連線已結束：移除即可，平板會自己重連
            subscribers.remove(subscriber);
            log.debug("移除已斷線的推播連線：{}", e.getMessage());
        }
    }
}
