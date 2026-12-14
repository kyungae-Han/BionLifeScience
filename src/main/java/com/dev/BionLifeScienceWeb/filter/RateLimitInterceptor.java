package com.dev.BionLifeScienceWeb.filter;

import com.dev.BionLifeScienceWeb.util.ClientIp;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 고객문의 폼 요청 속도 제한 인터셉터
 * - 동일 IP에서 일정 시간 내 반복 요청 차단
 * - 스미싱/스팸 대량 발송 방지
 */
@Component
public class RateLimitInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(RateLimitInterceptor.class);

    // IP별 요청 횟수 추적
    private final ConcurrentHashMap<String, RequestInfo> requestCounts = new ConcurrentHashMap<>();

    // 제한 설정: 10분 내 최대 5회 요청 허용
    private static final int MAX_REQUESTS = 5;
    private static final long TIME_WINDOW_MS = 10 * 60 * 1000L; // 10분

    /**
     * 기억해 둘 IP 수의 상한.
     *
     * ⚠️ 예전에는 상한이 없어서 **들어온 IP 가 전부 쌓이기만 했다.**
     * 지난 창이 끝난 항목도 지우지 않아서, IP 를 바꿔 가며 때리면
     * 이 지도가 계속 자라 메모리를 먹는다. 속도제한을 두고도 그걸로 서버를 괴롭힐 수 있었다.
     * 이제 상한을 넘으면 지난 것들을 쓸어낸다 (2026-12-14).
     */
    private static final int MAX_TRACKED_IPS = 20_000;

    /** 마지막으로 쓸어낸 시각. 너무 자주 돌지 않게 */
    private final AtomicLong lastSweep = new AtomicLong(System.currentTimeMillis());

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {

        String clientIp = ClientIp.of(request);
        long now = System.currentTimeMillis();

        sweepIfNeeded(now);

        RequestInfo info = requestCounts.compute(clientIp, (ip, existing) -> {
            if (existing == null || (now - existing.windowStart) > TIME_WINDOW_MS) {
                return new RequestInfo(now);
            }
            existing.count.incrementAndGet();
            return existing;
        });

        if (info.count.get() > MAX_REQUESTS) {
            log.warn("[속도 제한] IP {}에서 {}분 내 {}회 초과 요청 감지", clientIp, TIME_WINDOW_MS / 60000, info.count.get());
            response.setContentType("text/html; charset=UTF-8");
            response.setStatus(429);
            response.getWriter().write("""
                <script>
                    alert('잠시 후 다시 시도해 주세요. 짧은 시간 내 너무 많은 요청이 감지되었습니다.');
                    window.location.href = '/index';
                </script>
            """);
            return false;
        }

        return true;
    }


    /**
     * 지난 창이 끝난 항목을 지운다.
     * 창 길이마다 한 번, 또는 기억하는 IP 가 상한을 넘었을 때만 돈다.
     */
    private void sweepIfNeeded(long now) {
        boolean tooMany = requestCounts.size() > MAX_TRACKED_IPS;
        long last = lastSweep.get();

        if (!tooMany && (now - last) < TIME_WINDOW_MS) {
            return;
        }
        if (!lastSweep.compareAndSet(last, now)) {
            return;  // 다른 요청이 이미 쓸고 있다
        }

        int before = requestCounts.size();
        requestCounts.entrySet().removeIf(e -> (now - e.getValue().windowStart) > TIME_WINDOW_MS);
        int after = requestCounts.size();

        if (before != after) {
            log.info("[속도 제한] 지난 기록 정리 {} -> {}", before, after);
        }

        // 쓸어내고도 상한을 넘으면 공격받는 중이다. 통째로 비운다.
        // 그 순간 세던 횟수를 잃지만, 메모리가 바닥나는 것보다 낫다
        if (requestCounts.size() > MAX_TRACKED_IPS) {
            log.warn("[속도 제한] 기억하는 IP 가 {}개를 넘어 전부 비운다", MAX_TRACKED_IPS);
            requestCounts.clear();
        }
    }

    private static class RequestInfo {
        final long windowStart;
        final AtomicInteger count;

        RequestInfo(long windowStart) {
            this.windowStart = windowStart;
            this.count = new AtomicInteger(1);
        }
    }
}
