package com.dev.BionLifeScienceWeb.service;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Service;

import jakarta.servlet.http.HttpServletRequest;

import lombok.extern.slf4j.Slf4j;

/**
 * 고객문의 폼이 사람 손에서 왔는지 본다.
 *
 * 두 가지를 본다.
 *   1. 미끼 칸(honeypot) — 사람 눈에 안 보이는 칸이다. 값이 차 있으면 봇이다.
 *   2. 폼 토큰 — 폼이 그려진 시각을 서명해 숨겨 둔다. 너무 빨리 왔거나 없거나 위조면 봇이다.
 *
 * 걸려도 **거절하지 않는다.** 저장은 하고 담당자 알림 메일만 안 보낸다.
 * 정상 고객을 잘못 걸렀을 때 문의가 사라지지 않게 하려는 것이다.
 */
@Slf4j
@Service
public class BotGuard {

	/** 이 시간 안에 제출되면 사람이 쓴 게 아니다 */
	private static final long MIN_FILL_MILLIS = 3_000L;

	/** 폼을 띄워 놓고 하루 종일 두는 사람도 있다. 그래도 이만큼이 한계다 */
	private static final long MAX_AGE_MILLIS = 12L * 60 * 60 * 1000;

	private static final String ALGORITHM = "HmacSHA256";

	/**
	 * 서명 열쇠. 뜰 때마다 새로 만든다.
	 *
	 * 설정 파일에 두지 않는 이유는 이 값이 유출돼 봐야 할 수 있는 일이
	 * "문의 폼을 사람인 척 통과하기" 뿐이고, 파일에 비밀을 하나 더 두는 쪽이 더 위험해서다.
	 * 톰캣을 다시 띄우면 그 전에 열어 둔 폼의 토큰은 못 알아본다.
	 * 그때는 봇으로 보되 **거절하지 않고 스팸함에 넣으므로** 문의가 사라지지는 않는다.
	 */
	private final byte[] key = newKey();

	/** 폼에 숨겨 넣을 토큰. `<밀리초>.<서명>` */
	public String issueToken() {
		long now = System.currentTimeMillis();
		return now + "." + sign(Long.toString(now));
	}

	/** 사람이 쓰는 브라우저가 아닌 것들 */
	private static final String[] TOOL_AGENTS = {
		"curl", "wget", "python", "go-http-client", "okhttp", "scrapy", "httpclient",
		"libwww", "perl", "ruby", "postman", "insomnia", "axios", "node-fetch",
		"java/", "apache-httpclient", "zgrab", "masscan", "nikto", "sqlmap"
	};

	/** 본문에 링크가 이만큼 들어 있으면 광고다 */
	private static final int MAX_LINKS = 3;

	/**
	 * 봇이면 그 근거를, 사람이면 null 을 돌려준다.
	 * 근거 글자는 client_spam_reason 에 그대로 들어간다.
	 *
	 * 하나라도 걸리면 봇으로 본다. 걸려도 거절하지 않고 스팸함에 넣으므로,
	 * 잘못 걸러도 문의가 사라지지는 않는다.
	 */
	public String check(HttpServletRequest request, String honeypot, String token,
			String... texts) {
		String crawler = checkRequest(request);
		if (crawler != null) {
			return crawler;
		}

		String content = checkTexts(texts);
		if (content != null) {
			return content;
		}

		return checkForm(honeypot, token);
	}

	/** 폼만 보는 검사. 요청을 못 넘기는 자리에서 쓴다 */
	public String checkForm(String honeypot, String token) {
		if (honeypot != null && !honeypot.isBlank()) {
			return "honeypot";
		}

		if (token == null || token.isBlank()) {
			return "no-token";
		}

		int dot = token.indexOf('.');
		if (dot <= 0 || dot == token.length() - 1) {
			return "bad-token";
		}

		String issuedAt = token.substring(0, dot);
		String signature = token.substring(dot + 1);

		if (!constantEquals(sign(issuedAt), signature)) {
			return "bad-token";
		}

		long issued;
		try {
			issued = Long.parseLong(issuedAt);
		} catch (NumberFormatException e) {
			return "bad-token";
		}

		long elapsed = System.currentTimeMillis() - issued;
		if (elapsed < MIN_FILL_MILLIS) {
			return "too-fast";
		}
		if (elapsed > MAX_AGE_MILLIS) {
			return "expired";
		}

		return null;
	}

	/**
	 * 브라우저에서 온 요청인지 본다.
	 *
	 * - 사람이 쓰는 브라우저는 User-Agent 를 반드시 보낸다. 비었으면 스크립트다.
	 * - 폼을 눌러 보낸 POST 는 Referer 에 우리 주소가 들어온다.
	 *   시큐리티 설정이 STRICT_ORIGIN_WHEN_CROSS_ORIGIN 이라 같은 사이트는 꼭 보낸다.
	 *   아예 없거나 다른 사이트면 폼을 거치지 않고 바로 쏜 것이다.
	 */
	private String checkRequest(HttpServletRequest request) {
		if (request == null) {
			return null;
		}

		String agent = request.getHeader("User-Agent");
		if (agent == null || agent.isBlank()) {
			return "ua-missing";
		}
		String lower = agent.toLowerCase();
		for (String tool : TOOL_AGENTS) {
			if (lower.contains(tool)) {
				return "ua-tool";
			}
		}

		String referer = request.getHeader("Referer");
		if (referer == null || referer.isBlank()) {
			return "no-referer";
		}
		String host = request.getServerName();
		if (host != null && !host.isBlank() && !refererMatches(referer, host)) {
			return "foreign-referer";
		}

		return null;
	}

	private boolean refererMatches(String referer, String host) {
		try {
			String refHost = java.net.URI.create(referer.trim()).getHost();
			if (refHost == null) {
				return false;
			}
			// www 가 붙고 안 붙고는 같은 곳으로 본다
			return strip(refHost).equalsIgnoreCase(strip(host));
		} catch (RuntimeException e) {
			return false;
		}
	}

	private String strip(String host) {
		return host.toLowerCase().startsWith("www.") ? host.substring(4) : host;
	}

	/**
	 * 쓴 내용이 사람이 쓴 모양인지 본다.
	 *
	 * - 이름·회사·제목·내용이 서로 같은 값이면 자동으로 채운 것이다
	 *   (2026-12-14 의 `Test` 문의가 이 경우다).
	 * - 본문에 링크가 여러 개면 광고다.
	 */
	private String checkTexts(String... texts) {
		if (texts == null || texts.length == 0) {
			return null;
		}

		java.util.Set<String> distinct = new java.util.HashSet<>();
		int counted = 0;
		for (String text : texts) {
			if (text != null && !text.isBlank()) {
				distinct.add(text.trim().toLowerCase());
				counted++;
			}
		}
		if (counted >= 3 && distinct.size() == 1) {
			return "repeated";
		}

		for (String text : texts) {
			if (text != null && countLinks(text) >= MAX_LINKS) {
				return "link-spam";
			}
		}

		return null;
	}

	private int countLinks(String text) {
		int count = 0;
		String lower = text.toLowerCase();
		for (String mark : new String[] { "http://", "https://", "www." }) {
			int from = 0;
			while (true) {
				int at = lower.indexOf(mark, from);
				if (at < 0) {
					break;
				}
				count++;
				from = at + mark.length();
			}
		}
		return count;
	}

	private String sign(String value) {
		try {
			Mac mac = Mac.getInstance(ALGORITHM);
			mac.init(new SecretKeySpec(key, ALGORITHM));
			return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
		} catch (Exception e) {
			// 여기까지 오면 JVM 설정 문제다. 폼을 막지 않고 모두 통과시킨다
			log.error("[봇검증] 서명을 만들지 못했다. 토큰 검사를 건너뛴다", e);
			return "";
		}
	}

	/** 글자 수가 같은 동안은 같은 시간이 걸리게 비교한다 */
	private boolean constantEquals(String a, String b) {
		if (a == null || b == null || a.isEmpty() || a.length() != b.length()) {
			return false;
		}
		int diff = 0;
		for (int i = 0; i < a.length(); i++) {
			diff |= a.charAt(i) ^ b.charAt(i);
		}
		return diff == 0;
	}

	private static byte[] newKey() {
		byte[] bytes = new byte[32];
		new SecureRandom().nextBytes(bytes);
		return bytes;
	}
}
