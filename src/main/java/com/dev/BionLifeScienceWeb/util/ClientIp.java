package com.dev.BionLifeScienceWeb.util;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 요청을 보낸 진짜 IP.
 *
 * <b>X-Forwarded-For 는 요청하는 쪽이 마음대로 적어 보내는 값이다.</b>
 * 그대로 믿으면 봇이 매 요청마다 다른 값을 넣어 속도제한과 IP 차단을 그냥 지나간다.
 * 이 프로젝트의 속도제한(10분 5회)과 BlockedIpFilter 가 전부 여기에 매달려 있다.
 *
 * 그래서 두 단계로 본다.
 *
 * <ol>
 *   <li><b>누가 연결했는지 먼저 본다.</b> 소켓 상대방이 우리 프록시(nginx, 같은 서버)가 아니면
 *       헤더를 통째로 무시하고 그 주소를 쓴다. 톰캣에 직접 꽂은 요청이 헤더로
 *       신분을 속일 수 없게 하는 것이다.</li>
 *   <li>프록시를 거쳐 온 요청이면 nginx 가 덧붙인 <b>맨 마지막 값</b>을 쓴다.
 *       앞쪽 값들은 요청한 쪽이 적은 것이라 믿지 않는다.
 *       nginx 가 헤더를 통째로 덮어쓰는 설정이면 값이 하나뿐이라 역시 마지막이 맞다.</li>
 * </ol>
 *
 * 2026-12-14 에 ClientController / RateLimitInterceptor / BlockedIpFilter /
 * BookingController 네 군데에 복사돼 있던 것을 여기로 모았다.
 */
public final class ClientIp {

	private ClientIp() {
	}

	public static String of(HttpServletRequest request) {
		if (request == null) {
			return "unknown";
		}

		String remote = request.getRemoteAddr();
		if (remote == null || remote.isBlank()) {
			return "unknown";
		}

		// 프록시를 거치지 않고 바로 온 요청은 헤더를 보지 않는다
		if (!isTrustedProxy(remote)) {
			return remote;
		}

		String forwarded = request.getHeader("X-Forwarded-For");
		if (hasValue(forwarded)) {
			String[] parts = forwarded.split(",");
			String last = parts[parts.length - 1].trim();
			if (!last.isEmpty()) {
				return last;
			}
		}

		String real = request.getHeader("X-Real-IP");
		if (hasValue(real)) {
			return real.trim();
		}

		return remote;
	}

	/**
	 * 우리 앞단(nginx)이 쓸 수 있는 주소인지.
	 * 같은 서버(루프백)와 사설망만 믿는다. 바깥 IP 가 보낸 헤더는 믿지 않는다.
	 */
	private static boolean isTrustedProxy(String ip) {
		String value = ip.trim();

		// IPv6 로 감싼 IPv4 (::ffff:127.0.0.1)
		int mapped = value.lastIndexOf(':');
		if (value.startsWith("::ffff:") && mapped >= 0) {
			value = value.substring(mapped + 1);
		}

		if (value.equals("::1") || value.equals("0:0:0:0:0:0:0:1") || value.startsWith("127.")) {
			return true;
		}
		if (value.startsWith("10.") || value.startsWith("192.168.")) {
			return true;
		}
		if (value.startsWith("172.")) {
			// 172.16.0.0 ~ 172.31.255.255 만 사설망이다
			int dot = value.indexOf('.', 4);
			if (dot > 4) {
				try {
					int second = Integer.parseInt(value.substring(4, dot));
					return second >= 16 && second <= 31;
				} catch (NumberFormatException e) {
					return false;
				}
			}
		}
		return false;
	}

	private static boolean hasValue(String header) {
		return header != null && !header.isBlank() && !"unknown".equalsIgnoreCase(header.trim());
	}
}
