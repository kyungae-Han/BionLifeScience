package com.dev.BionLifeScienceWeb.service.booking;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.dev.BionLifeScienceWeb.exception.BookingException;
import com.dev.BionLifeScienceWeb.model.booking.AnalysisSetting;
import com.dev.BionLifeScienceWeb.service.EmailSendService;
import com.dev.BionLifeScienceWeb.utils.SHA256Util;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 예약 신청자의 이메일 인증. 기획 보고서 §4 "이메일 인증".
 *
 * 왜 인증하는가: 남의 이메일로 신청해 일정을 선점하거나, 매크로가 예약을 쓸어 담는 것을 막는다.
 * 외부 결제사(PG) 없이 메일만으로 할 수 있는 가장 가벼운 본인 확인이다.
 *
 * ===== 전부 메모리에서 끝낸다 (2026-11-30) =====
 *
 * 인증번호·토큰·시도 횟수·발송 상한은 **5분 살다 죽는 임시값**이다. DB 에 남기지 않는다.
 * 테이블로 두면 신청하지 않은 사람의 이메일까지 영구히 쌓이고(보고서 §8 최소 수집에 어긋남),
 * 지우는 코드도 따로 있어야 한다.
 * 이 프로젝트의 RateLimitInterceptor 도 같은 방식으로 IP 별 횟수를 메모리에서 센다.
 *
 * 잃는 것: **톰캣을 다시 띄우면 진행 중이던 인증이 사라진다.** 번호를 받아 둔 사람은
 * 다시 받아야 한다. 유효시간이 5분이라 실제로 걸릴 사람은 거의 없다.
 * 톰캣이 한 대라 여러 서버에 흩어지는 문제도 없다.
 *
 * 흐름:
 *   sendCode  → 6자리를 만들어 해시로 들고 메일로 보낸다
 *   verify    → 번호가 맞으면 **1회용 토큰**을 내준다
 *   consume   → 제출 때 그 토큰을 잡아 둔다. 예약이 커밋되면 소모되고, 롤백되면 풀린다
 *
 * 번호와 토큰은 평문으로 들고 있지 않고, **로그에도 남기지 않는다** (보고서 §8).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailVerificationService {

	private static final SecureRandom RANDOM = new SecureRandom();
	private static final String HEX = "0123456789abcdef";

	/** 메모리가 끝없이 늘지 않게 둔 상한. 넘으면 오래된 것부터 버린다 */
	private static final int MAX_ENTRIES = 5_000;

	private final BookingSettingService settingService;
	private final EmailSendService emailSendService;
	private final Clock clock;

	/** 회사 공용 메일. 인증 메일의 Reply-To */
	@Value("${app.company-mail:info@bionlifescience.com}")
	private String companyMail;

	/**
	 * 번호를 만드는 자리.
	 *
	 * 번호는 메모리에만 있고 밖으로 꺼내는 길이 없다 — 그래야 안전하다.
	 * 다만 확인용 테스트가 번호를 알 방법이 아예 없으면 인증 흐름을 돌려 볼 수 없어서,
	 * **같은 패키지에서만** 갈아끼울 수 있게 열어 두었다. 공개 getter 는 두지 않는다.
	 */
	private Supplier<String> codeSupplier = () -> randomDigits(6);

	void setCodeSupplier(Supplier<String> supplier) {
		this.codeSupplier = supplier == null ? () -> randomDigits(6) : supplier;
	}

	/** 이메일 → 진행 중인 인증 하나 */
	private final Map<String, Entry> entries = new ConcurrentHashMap<>();

	/** 이메일 / IP → 최근 발송 시각들. 시간당 상한을 세는 데 쓴다 */
	private final Map<String, Deque<Instant>> sentByEmail = new ConcurrentHashMap<>();
	private final Map<String, Deque<Instant>> sentByIp = new ConcurrentHashMap<>();

	/** 인증 하나가 들고 있는 것. 평문 번호는 담지 않는다 */
	private static final class Entry {
		private final String salt;
		private final String codeHash;
		private final Instant expiresAt;
		private int attempts;
		private String tokenHash;
		private Instant tokenExpiresAt;
		/** 제출이 잡아 간 상태. 커밋되면 소모, 롤백되면 풀린다 */
		private boolean reserved;
		private boolean consumed;

		private Entry(String salt, String codeHash, Instant expiresAt) {
			this.salt = salt;
			this.codeHash = codeHash;
			this.expiresAt = expiresAt;
		}
	}

	/* ── 보내기 ────────────────────────────────────────────────── */

	/**
	 * 인증번호를 보낸다.
	 *
	 * 보내기 전에 세 가지를 본다 (보고서 §4):
	 *   재전송 간격, 같은 이메일로 시간당 횟수, 같은 IP 로 시간당 횟수.
	 * 이 제한이 없으면 남의 메일함으로 메일을 쏘는 도구가 된다.
	 *
	 * 보내지 못하면 **어느 환경에서나 실패로 돌려준다.** 번호를 로그로 흘리지 않는다.
	 */
	public void sendCode(String email, String clientIp) {
		String target = normalize(email);
		if (target == null) {
			throw new BookingException("이메일을 입력해 주세요.");
		}

		AnalysisSetting s = settingService.get();
		Instant now = clock.instant();
		sweep(now);

		Entry last = entries.get(target);
		if (last != null) {
			Instant canResendAt = last.expiresAt.minusSeconds(s.getVerifyTtlSeconds())
					.plusSeconds(s.getVerifyResendSeconds());
			if (now.isBefore(canResendAt)) {
				throw new BookingException("인증번호는 " + s.getVerifyResendSeconds() + "초 뒤에 다시 받을 수 있습니다.");
			}
		}

		if (countWithinHour(sentByEmail, target, now) >= s.getVerifyMaxPerEmailHour()) {
			throw new BookingException("이 이메일로는 한 시간 안에 더 보낼 수 없습니다. 잠시 후 다시 시도해 주세요.");
		}
		if (clientIp != null && countWithinHour(sentByIp, clientIp, now) >= s.getVerifyMaxPerIpHour()) {
			throw new BookingException("요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.");
		}

		String code = codeSupplier.get();
		String salt = randomHex(16);
		Entry entry = new Entry(salt, SHA256Util.getEncrypt(code, salt),
				now.plusSeconds(s.getVerifyTtlSeconds()));

		try {
			sendMail(target, code, s);
		} catch (RuntimeException e) {
			// 못 보냈으면 번호를 들고 있어 봐야 쓸 데가 없다.
			// 아무것도 남기지 않아 발송 횟수에도 세지 않는다
			log.error("인증번호 메일을 보내지 못했다", e);
			throw new BookingException("인증번호를 보내지 못했습니다. 잠시 후 다시 시도해 주세요.", e);
		}

		entries.put(target, entry);
		mark(sentByEmail, target, now);
		if (clientIp != null) {
			mark(sentByIp, clientIp, now);
		}
	}

	private void sendMail(String target, String code, AnalysisSetting s) {
		int minutes = Math.max(1, s.getVerifyTtlSeconds() / 60);
		emailSendService.send(new String[] { target },
				"[바이온라이프사이언스] 장비측정 예약 신청 이메일 인증번호",
				"""
				<div style="font-family:'Malgun Gothic',sans-serif;font-size:14px;color:#222">
				  <p>장비측정 예약 신청을 위한 인증번호입니다.</p>
				  <p style="font-size:28px;font-weight:700;letter-spacing:4px;color:#0e2a5a">%s</p>
				  <p>유효시간은 %d분입니다. 신청 화면에 번호를 입력해 주세요.</p>
				  <p style="color:#888;font-size:12px">본인이 요청하지 않았다면 이 메일을 무시하셔도 됩니다.</p>
				</div>
				""".formatted(code, minutes),
				companyMail);
	}

	/* ── 확인 ──────────────────────────────────────────────────── */

	/**
	 * 번호를 확인한다. 맞으면 1회용 토큰을 돌려준다.
	 *
	 * 틀리면 시도 횟수를 올린다. 상한을 넘으면 그 번호는 더 쓸 수 없고 다시 받아야 한다.
	 * 상한이 없으면 6자리를 백만 번 넣어 맞힐 수 있다.
	 */
	public String verify(String email, String code) {
		String target = normalize(email);
		if (target == null || code == null || code.isBlank()) {
			throw new BookingException("인증번호를 입력해 주세요.");
		}

		AnalysisSetting s = settingService.get();
		Instant now = clock.instant();

		Entry entry = entries.get(target);
		if (entry == null) {
			throw new BookingException("인증번호를 먼저 받아 주세요.");
		}

		synchronized (entry) {
			if (entry.consumed || entry.reserved) {
				// 이미 제출에 썼거나, 지금 제출이 진행 중이다.
				// 막지 않으면 번호 하나로 유효시간 동안 토큰을 몇 번이고 새로 받아
				// 예약을 계속 넣을 수 있다
				throw new BookingException("이미 신청에 사용한 인증번호입니다. 인증번호를 다시 받아 주세요.");
			}
			if (now.isAfter(entry.expiresAt)) {
				entries.remove(target);
				throw new BookingException("인증번호가 만료되었습니다. 다시 받아 주세요.");
			}
			if (entry.attempts >= s.getVerifyMaxAttempts()) {
				throw new BookingException("입력 횟수를 넘었습니다. 인증번호를 다시 받아 주세요.");
			}

			String given = SHA256Util.getEncrypt(code.trim(), entry.salt);
			if (!constantTimeEquals(given, entry.codeHash)) {
				entry.attempts++;
				throw new BookingException("인증번호가 맞지 않습니다.");
			}

			String token = randomHex(32);
			entry.tokenHash = SHA256Util.getEncrypt(token, entry.salt);
			entry.tokenExpiresAt = now.plusSeconds(s.getVerifyTokenTtlSeconds());
			entry.reserved = false;
			return token;
		}
	}

	/* ── 제출 때 소모 ──────────────────────────────────────────── */

	/**
	 * 제출 때 토큰을 잡는다. 두 번째 호출은 실패한다.
	 *
	 * **예약이 커밋될 때 비로소 소모된다.** 제출이 뒤에서 거절되면(휴무일 등)
	 * 토큰이 풀려 고객이 같은 번호로 다시 낼 수 있다.
	 * DB 에 있던 시절에는 트랜잭션이 알아서 되돌려 줬지만, 메모리는 스스로 되돌려야 한다.
	 */
	public void consume(String email, String token) {
		String target = normalize(email);
		if (target == null || token == null || token.isBlank()) {
			throw new BookingException("이메일 인증을 먼저 해 주세요.");
		}

		Entry entry = entries.get(target);
		if (entry == null || entry.tokenHash == null) {
			throw new BookingException("이메일 인증을 먼저 해 주세요.");
		}

		synchronized (entry) {
			if (entry.consumed || entry.reserved) {
				throw new BookingException("이미 제출된 신청입니다.");
			}
			if (!constantTimeEquals(SHA256Util.getEncrypt(token, entry.salt), entry.tokenHash)) {
				throw new BookingException("이메일 인증을 먼저 해 주세요.");
			}
			if (entry.tokenExpiresAt == null || clock.instant().isAfter(entry.tokenExpiresAt)) {
				entries.remove(target);
				throw new BookingException("인증 유효시간이 지났습니다. 이메일 인증을 다시 해 주세요.");
			}
			entry.reserved = true;
		}

		releaseOnRollback(target, entry);
	}

	/** 커밋되면 소모, 롤백되면 잡은 것을 푼다 */
	private void releaseOnRollback(String email, Entry entry) {
		if (!TransactionSynchronizationManager.isSynchronizationActive()) {
			synchronized (entry) {
				entry.reserved = false;
				entry.consumed = true;
			}
			return;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCompletion(int status) {
				synchronized (entry) {
					entry.reserved = false;
					if (status == STATUS_COMMITTED) {
						entry.consumed = true;
						entries.remove(email);
					}
				}
			}
		});
	}

	/** 그 이메일이 지금 인증된 상태인지 */
	public boolean isVerified(String email) {
		String target = normalize(email);
		if (target == null) {
			return false;
		}
		Entry entry = entries.get(target);
		return entry != null && entry.tokenHash != null && !entry.consumed;
	}

	/* ── 메모리 청소 ───────────────────────────────────────────── */

	/**
	 * 만료된 것과 한 시간 지난 발송 기록을 버린다.
	 * 안 버리면 DB 에서 메모리로 옮겨 놓고 똑같이 끝없이 늘어난다.
	 */
	private void sweep(Instant now) {
		entries.entrySet().removeIf(e -> {
			Entry entry = e.getValue();
			Instant until = entry.tokenExpiresAt != null ? entry.tokenExpiresAt : entry.expiresAt;
			return entry.consumed || now.isAfter(until);
		});
		sweepMarks(sentByEmail, now);
		sweepMarks(sentByIp, now);

		if (entries.size() > MAX_ENTRIES) {
			// 여기까지 올 일은 없지만, 공격을 받아도 힙이 터지지는 않게 한다
			entries.clear();
			log.warn("진행 중인 이메일 인증이 {}건을 넘어 모두 버렸다", MAX_ENTRIES);
		}
	}

	private void sweepMarks(Map<String, Deque<Instant>> map, Instant now) {
		Instant hourAgo = now.minusSeconds(3600);
		map.entrySet().removeIf(e -> {
			Deque<Instant> marks = e.getValue();
			synchronized (marks) {
				while (!marks.isEmpty() && marks.peekFirst().isBefore(hourAgo)) {
					marks.pollFirst();
				}
				return marks.isEmpty();
			}
		});
	}

	private int countWithinHour(Map<String, Deque<Instant>> map, String key, Instant now) {
		Deque<Instant> marks = map.get(key);
		if (marks == null) {
			return 0;
		}
		Instant hourAgo = now.minusSeconds(3600);
		synchronized (marks) {
			while (!marks.isEmpty() && marks.peekFirst().isBefore(hourAgo)) {
				marks.pollFirst();
			}
			return marks.size();
		}
	}

	private void mark(Map<String, Deque<Instant>> map, String key, Instant now) {
		Deque<Instant> marks = map.computeIfAbsent(key, k -> new ArrayDeque<>());
		synchronized (marks) {
			marks.addLast(now);
		}
	}

	/* ── 도움 함수 ─────────────────────────────────────────────── */

	/**
	 * 앞 글자부터 비교하지 않는다. equals 는 다른 글자가 나오면 바로 멈춰서
	 * 걸린 시간으로 몇 글자까지 맞았는지 알 수 있다.
	 */
	private boolean constantTimeEquals(String a, String b) {
		if (a == null || b == null) {
			return false;
		}
		return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
	}

	private String randomDigits(int length) {
		StringBuilder sb = new StringBuilder(length);
		for (int i = 0; i < length; i++) {
			sb.append((char) ('0' + RANDOM.nextInt(10)));
		}
		return sb.toString();
	}

	private String randomHex(int bytes) {
		byte[] buffer = new byte[bytes];
		RANDOM.nextBytes(buffer);
		StringBuilder sb = new StringBuilder(bytes * 2);
		for (byte b : buffer) {
			sb.append(HEX.charAt((b >> 4) & 0x0F)).append(HEX.charAt(b & 0x0F));
		}
		return sb.toString();
	}

	private String normalize(String email) {
		if (email == null) {
			return null;
		}
		String trimmed = email.trim().toLowerCase();
		if (trimmed.isEmpty() || !trimmed.contains("@") || trimmed.length() > 255) {
			return null;
		}
		return trimmed;
	}
}
