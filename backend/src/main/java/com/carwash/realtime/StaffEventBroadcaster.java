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

    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    public StaffEventBroadcaster() {
        StaffChangeListener.setBroadcaster(this);
    }

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> {
            emitters.remove(emitter);
            emitter.complete();
        });
        emitter.onError(e -> emitters.remove(emitter));
        emitters.add(emitter);
        // 連上就先送一筆，平板以此確認推播可用，並立刻同步一次資料
        send(emitter, SseEmitter.event().name("ready").data("ok", MediaType.TEXT_PLAIN));
        return emitter;
    }

    public int connectionCount() {
        return emitters.size();
    }

    /**
     * 交易提交後才推播（避免平板拿到還沒寫進資料庫的舊資料）；同一筆交易內同類變動只推一次。
     * 沒有交易時直接推播。
     */
    @SuppressWarnings("unchecked")
    public void publishAfterCommit(String type) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            broadcast(type);
            return;
        }
        Set<String> pending = (Set<String>) TransactionSynchronizationManager.getResource(TX_RESOURCE_KEY);
        if (pending == null) {
            Set<String> types = new LinkedHashSet<>();
            TransactionSynchronizationManager.bindResource(TX_RESOURCE_KEY, types);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    TransactionSynchronizationManager.unbindResourceIfPossible(TX_RESOURCE_KEY);
                    if (status == STATUS_COMMITTED) {
                        types.forEach(StaffEventBroadcaster.this::broadcast);
                    }
                }
            });
            pending = types;
        }
        pending.add(type);
    }

    public void broadcast(String type) {
        for (SseEmitter emitter : emitters) {
            send(emitter, SseEmitter.event().name("change").data(type, MediaType.TEXT_PLAIN));
        }
    }

    /** 每 25 秒送一筆註解當心跳，避免 Nginx（預設 60 秒）或行動網路把閒置連線切斷 */
    @Scheduled(fixedRate = 25_000)
    public void heartbeat() {
        for (SseEmitter emitter : emitters) {
            send(emitter, SseEmitter.event().comment("ping"));
        }
    }

    private void send(SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            synchronized (emitter) {
                emitter.send(event);
            }
        } catch (IOException | IllegalStateException e) {
            // 平板斷線或連線已結束：移除即可，平板會自己重連
            emitters.remove(emitter);
            log.debug("移除已斷線的推播連線：{}", e.getMessage());
        }
    }
}
