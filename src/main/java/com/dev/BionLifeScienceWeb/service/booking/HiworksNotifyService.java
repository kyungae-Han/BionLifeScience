package com.dev.BionLifeScienceWeb.service.booking;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import com.dev.BionLifeScienceWeb.model.booking.BookingStatus;

import lombok.extern.slf4j.Slf4j;

/**
 * 하이웍스 메신저 알림.
 *
 * 왜 캘린더 구독만으로 끝내지 않는가: 구독 피드에는 **확정된 일정만** 들어간다.
 * 아직 확정 전인 "새 신청이 들어왔다" 는 달력에 뜨지 않으므로 담당자가 모른다.
 * 그래서 알림은 두 시점만 보낸다 — 접수와 확정.
 * 오피스당 하루 1,000건 한도가 있어 모든 상태 변화에 보내지 않는다.
 *
 * 토큰은 환경변수 `HIWORKS_OFFICE_TOKEN` 에서 읽는다. 비어 있으면 호출하지 않고 조용히 넘어간다.
 * 그래서 로컬이나 토큰을 넣지 않은 서버에서도 기동이 깨지지 않는다.
 *
 * ⚠️ 2026-11-27 기준 문서에서 확인하지 못한 것 — 매뉴얼이 그림으로만 보여 준다.
 * 추측해서 코드에 박지 않고, 전부 환경변수로 뺐다. 실제로 한 번 쏴 보고 값을 맞추면 된다.
 *   HIWORKS_NOTIFY_PATH    끝 경로        (기본 /notification)
 *   HIWORKS_TOKEN_HEADER   헤더 이름      (기본 Authorization)
 *   HIWORKS_TOKEN_PREFIX   헤더 값 접두사 (기본 "Bearer ")
 *   HIWORKS_NOTIFY_JSON    true 면 JSON, 아니면 form-urlencoded (기본 form)
 *
 * 확인된 것: 인증은 헤더의 Office Token, 발급은 [오피스 관리 > 오피스 API],
 * 기본 주소는 https://api.hiworks.com/office/v2, 한도는 오피스당 하루 1,000건(성공 기준),
 * 보내는 값은 user_list / message / link / mlink / solution_name / solution_image.
 */
@Slf4j
@Service
public class HiworksNotifyService {

	private final BookingSettingService settingService;
	private final RestClient restClient;

	private final String officeToken;
	private final String notifyPath;
	private final String tokenHeader;
	private final String tokenPrefix;
	private final boolean sendAsJson;
	private final String siteUrl;
	private final String solutionName;

	public HiworksNotifyService(
			BookingSettingService settingService,
			@Value("${HIWORKS_OFFICE_TOKEN:}") String officeToken,
			@Value("${HIWORKS_API_BASE:https://api.hiworks.com/office/v2}") String apiBase,
			@Value("${HIWORKS_NOTIFY_PATH:/notification}") String notifyPath,
			@Value("${HIWORKS_TOKEN_HEADER:Authorization}") String tokenHeader,
			@Value("${HIWORKS_TOKEN_PREFIX:Bearer }") String tokenPrefix,
			@Value("${HIWORKS_NOTIFY_JSON:false}") boolean sendAsJson,
			@Value("${app.base-url:https://bionlifescience.com}") String siteUrl) {

		this.settingService = settingService;
		this.officeToken = officeToken == null ? "" : officeToken.trim();
		this.notifyPath = notifyPath;
		this.tokenHeader = tokenHeader;
		this.tokenPrefix = tokenPrefix;
		this.sendAsJson = sendAsJson;
		this.siteUrl = siteUrl == null ? "" : siteUrl.replaceAll("/+$", "");
		this.solutionName = "장비측정 예약";

		// 타임아웃을 반드시 건다. 하이웍스가 느릴 때 승인 요청이 같이 멈추면 안 된다
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(Duration.ofSeconds(5));
		factory.setReadTimeout(Duration.ofSeconds(5));

		this.restClient = RestClient.builder()
				.baseUrl(apiBase)
				.requestFactory(factory)
				.build();
	}

	/**
	 * 상태 변화에 맞는 알림을 보낸다. 커밋 뒤에 불린다.
	 *
	 * 본문에는 **날짜·칸·유형만** 넣는다. 업체명·이름·연락처·이메일을 넣지 않는다.
	 * 메신저 알림은 캡처되어 돌아다니기 쉽고, 자세한 내용은 링크를 눌러 관리자에서 보면 된다.
	 */
	public void onStatusChanged(BookingStatusChangedEvent event) {
		if (event.rescheduled()) {
			// 일정 변경은 구독 중인 달력이 알려 준다. 알림까지 보내면 한도만 쓴다
			return;
		}

		BookingStatus to = event.to();
		if (to != BookingStatus.RECEIVED && to != BookingStatus.CONFIRMED) {
			return;
		}

		String title = to == BookingStatus.RECEIVED ? "새 측정 신청" : "예약 확정";
		StringBuilder message = new StringBuilder();
		message.append(to == BookingStatus.RECEIVED ? "새 신청이 들어왔습니다." : "예약이 확정되었습니다.");
		if (event.bookingType() != null) {
			message.append(" [").append(event.bookingType().getKoLabel()).append("]");
		}
		if (event.hasSchedule()) {
			message.append(" ").append(event.confirmedDate());
			if (event.confirmedSlot() != null) {
				message.append(" ").append(event.confirmedSlot().getKoLabel());
			}
		} else if (event.shipDate() != null) {
			message.append(" 발송 예정 ").append(event.shipDate());
		}
		if (event.urgent()) {
			message.append(" (긴급 희망)");
		}
		message.append(" / ").append(event.bookingNo());

		notify(title, message.toString(), siteUrl + "/admin/booking/detail/" + event.bookingId());
	}

	/**
	 * 알림 한 건을 보낸다. 토큰이나 받는 사람이 없으면 아무것도 하지 않는다.
	 *
	 * 실패는 던지지 않고 기록만 한다. 알림이 안 가도 예약은 확정으로 남아야 한다.
	 */
	public void notify(String title, String message, String link) {
		if (officeToken.isEmpty()) {
			log.debug("HIWORKS_OFFICE_TOKEN 이 없어 메신저 알림을 보내지 않는다");
			return;
		}

		String[] userIds = settingService.hiworksNotifyIdList();
		if (userIds.length == 0) {
			log.debug("알림 받을 하이웍스 아이디가 설정되어 있지 않아 보내지 않는다");
			return;
		}
		String userList = String.join(",", userIds);

		try {
			if (sendAsJson) {
				restClient.post()
						.uri(notifyPath)
						.header(tokenHeader, tokenPrefix + officeToken)
						.contentType(MediaType.APPLICATION_JSON)
						.body(java.util.Map.of(
								"user_list", userList,
								"solution_name", solutionName,
								"message", title + " — " + message,
								"link", link,
								"mlink", link))
						.retrieve()
						.toBodilessEntity();
			} else {
				MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
				form.add("user_list", userList);
				form.add("solution_name", solutionName);
				form.add("message", title + " — " + message);
				form.add("link", link);
				form.add("mlink", link);

				restClient.post()
						.uri(notifyPath)
						.header(tokenHeader, tokenPrefix + officeToken)
						.contentType(MediaType.APPLICATION_FORM_URLENCODED)
						.body(form)
						.retrieve()
						.toBodilessEntity();
			}
		} catch (RuntimeException e) {
			// 토큰을 로그에 남기지 않는다. 메시지만 남는다
			log.error("하이웍스 알림 발송 실패. title={}", title, e);
		}
	}

	/** 토큰이 설정되어 있는지. 관리자 설정 화면에서 안내할 때 쓴다 */
	public boolean isConfigured() {
		return !officeToken.isEmpty();
	}
}
