package com.dev.BionLifeScienceWeb.service.booking;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.dev.BionLifeScienceWeb.model.booking.AnalysisSetting;
import com.dev.BionLifeScienceWeb.repository.booking.AnalysisSettingRepository;

import lombok.RequiredArgsConstructor;

/**
 * iCal 구독 주소의 열쇠.
 *
 * 토큰은 **관리자 화면에서 만든다** (사용자 결정 2026-11-30).
 * 하이웍스의 "외부 캘린더 구독하기" 는 주소 한 줄만 받으므로,
 * 그 주소를 담당자가 바로 만들어 복사할 수 있어야 한다.
 * 서버에 들어가 setenv.sh 를 고치고 톰캣을 다시 띄우게 하면 쓰지 못한다.
 *
 * 환경변수 `HIWORKS_ICAL_TOKEN` 은 **예전 방식의 대비책으로만** 남겨 둔다.
 * 설정에 토큰이 있으면 그것이 이기고, 없을 때만 환경변수를 본다.
 * 둘 다 비어 있으면 피드는 404 로 닫힌다 — 설정하지 않은 서버에서 일정이 새지 않게.
 */
@Component
@RequiredArgsConstructor
public class BookingIcalAccess {

	private static final SecureRandom RANDOM = new SecureRandom();
	private static final String ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789";
	private static final int TOKEN_LENGTH = 40;

	private final BookingSettingService settingService;
	private final AnalysisSettingRepository settingRepository;

	@Value("${HIWORKS_ICAL_TOKEN:}")
	private String envToken;

	@Value("${app.base-url:https://bionlifescience.com}")
	private String siteUrl;

	/** 지금 쓰고 있는 토큰. 설정이 먼저고, 없으면 환경변수 */
	public String token() {
		String fromSetting = settingService.get().getIcalToken();
		if (fromSetting != null && !fromSetting.isBlank()) {
			return fromSetting.trim();
		}
		return envToken == null ? "" : envToken.trim();
	}

	public boolean isConfigured() {
		return !token().isEmpty();
	}

	/** 환경변수로 들어온 토큰인지. 관리자 화면에서 안내 문구를 가른다 */
	public boolean isFromEnvironment() {
		String fromSetting = settingService.get().getIcalToken();
		return (fromSetting == null || fromSetting.isBlank()) && !token().isEmpty();
	}

	/**
	 * 주어진 값이 지금 토큰과 같은지.
	 *
	 * 토큰이 없으면 어떤 값으로도 열리지 않는다. 빈 토큰을 허용하면
	 * 설정하지 않은 서버에서 피드가 그대로 새어 나간다.
	 *
	 * 비교는 MessageDigest.isEqual 로 한다. equals 는 다른 글자가 나오면 바로 멈춰서
	 * 걸린 시간으로 몇 글자까지 맞았는지 알 수 있고, 한 글자씩 맞춰 보는 공격이 가능하다.
	 */
	public boolean matches(String given) {
		String current = token();
		if (current.isEmpty() || given == null) {
			return false;
		}
		return MessageDigest.isEqual(
				current.getBytes(StandardCharsets.UTF_8),
				given.getBytes(StandardCharsets.UTF_8));
	}

	/** 관리자 화면에서 복사해 갈 구독 주소. 토큰이 없으면 null */
	public String subscriptionUrl() {
		String current = token();
		if (current.isEmpty()) {
			return null;
		}
		return base() + "/calendar/booking/" + current + ".ics";
	}

	/**
	 * 토큰을 새로 만들어 저장한다. 돌려주는 것은 새 구독 주소다.
	 *
	 * ⚠️ 다시 만들면 **옛 주소는 그 자리에서 죽는다.** 구독 중인 사람은
	 * 모두 새 주소로 다시 등록해야 한다. 화면에서 반드시 물어본 뒤 부른다.
	 */
	@Transactional
	public String regenerate() {
		AnalysisSetting row = settingRepository.findById(AnalysisSetting.ONLY_ID)
				.orElseGet(AnalysisSetting::new);
		row.setSettingId(AnalysisSetting.ONLY_ID);
		row.setIcalToken(randomToken());
		settingRepository.save(row);

		settingService.clearCache();
		return base() + "/calendar/booking/" + row.getIcalToken() + ".ics";
	}

	/** 구독을 닫는다. 주소를 아는 사람이 더는 열 수 없다 */
	@Transactional
	public void revoke() {
		settingRepository.findById(AnalysisSetting.ONLY_ID).ifPresent(row -> {
			row.setIcalToken(null);
			settingRepository.save(row);
		});
		settingService.clearCache();
	}

	/** 주소를 아는 사람은 누구나 확정 일정을 본다. 추측할 수 없게 길게 만든다 */
	private String randomToken() {
		StringBuilder sb = new StringBuilder(TOKEN_LENGTH);
		for (int i = 0; i < TOKEN_LENGTH; i++) {
			sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
		}
		return sb.toString();
	}

	private String base() {
		return siteUrl == null ? "" : siteUrl.replaceAll("/+$", "");
	}
}
