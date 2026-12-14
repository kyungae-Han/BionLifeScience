package com.dev.BionLifeScienceWeb.controller;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

import com.dev.BionLifeScienceWeb.util.Countries;
import com.dev.BionLifeScienceWeb.util.ClientIp;
import com.dev.BionLifeScienceWeb.service.BotGuard;
import com.dev.BionLifeScienceWeb.model.AllowedEmailTld;
import com.dev.BionLifeScienceWeb.model.Client;
import com.dev.BionLifeScienceWeb.model.CompanyEmail;
import com.dev.BionLifeScienceWeb.repository.AllowedEmailAddressRepository;
import com.dev.BionLifeScienceWeb.repository.AllowedEmailTldRepository;
import com.dev.BionLifeScienceWeb.repository.CompanyEmailRepository;
import com.dev.BionLifeScienceWeb.service.ClientService;
import com.dev.BionLifeScienceWeb.service.EmailService;

import lombok.RequiredArgsConstructor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Controller
@RequiredArgsConstructor
public class ClientController {

	private static final Logger log = LoggerFactory.getLogger(ClientController.class);

	private final CompanyEmailRepository companyEmailRepository;
	private final AllowedEmailTldRepository allowedEmailTldRepository;
	private final AllowedEmailAddressRepository allowedEmailAddressRepository;
	private final ClientService clientService;
	private final BotGuard botGuard;
	private final Countries countries;
	private final EmailService emailService;

	// 이메일 형식 검증 패턴
	private static final Pattern EMAIL_PATTERN = Pattern.compile(
		"^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$"
	);

	// 전화번호 형식 검증 패턴 (숫자, 하이픈, 공백, 괄호, +만 허용)
	private static final Pattern PHONE_PATTERN = Pattern.compile(
		"^[0-9+\\-()\\s]{7,20}$"
	);

	// 실행 가능 파일 확장자 (보안 위협)
	private static final List<String> BLOCK_EXT = List.of(
		"php", "exe", "scr", "bat", "cmd", "js", "jse", "vbs", "vbe", "jar",
		"com", "msi", "dll", "cpl", "hta", "inf", "lnk", "pif", "ps1",
		"psm1", "reg", "rgs", "sct", "shb", "shs", "wsc", "wsf", "wsh"
	);

	// 매크로 포함 가능 문서 확장자 (스미싱 위험)
	private static final List<String> MACRO_EXT = List.of(
		"docm", "xlsm", "pptm", "dotm", "xltm", "potm", "xlam", "ppam",
		"sldm", "accde", "accdr", "mdb", "mde"
	);

	// 허용 확장자 (안전한 문서 형식만)
	private static final List<String> ALLOW_EXT = List.of(
		"doc", "docx", "xls", "xlsx", "ppt", "pptx",
		"pdf", "jpg", "jpeg", "png", "gif",
		"txt", "zip", "rar", "7z"
	);

	@PostMapping("/clientInsert")
	public void clientInsert(
	        Client client,
	        MultipartFile file,
	        @RequestParam(name = "homepage", required = false) String homepage,
	        @RequestParam(name = "formToken", required = false) String formToken,
	        HttpServletRequest request,
	        HttpServletResponse response
	) throws IOException {

		String clientIp = ClientIp.of(request);

		// 봇이어도 여기서 막지 않는다. 형식 검증까지 똑같이 거치고 저장도 한다.
		// 다른 점은 담당자 알림 메일을 보내지 않는 것뿐이다.
		// 막아 버리면 어느 검증에 걸렸는지 봇에게 알려 주는 셈이고,
		// 잘못 걸린 정상 고객의 문의가 사라진다.
		String botReason = botGuard.check(request, homepage, formToken,
				client.getName(), client.getCompany(), client.getSubject(), client.getComment());

		// === 입력값 검증 ===

		// 필수 항목 검증
		// 회사명도 필수다 (2026-10-19). 화면에서도 required 지만,
		// 폼을 거치지 않고 직접 넣는 요청이 있어 서버에서도 한 번 더 본다.
		if (isBlank(client.getName()) || isBlank(client.getCompany())
				|| isBlank(client.getEmail())
				|| isBlank(client.getPhone()) || isBlank(client.getSubject())
				|| isBlank(client.getComment()) || isBlank(client.getCountry())) {
			writeAlert(response, "필수 항목을 모두 입력해 주세요.");
			return;
		}

		// 국가는 화면에서 고르게 되어 있다. 두 글자 ISO 3166-1 코드만 받는다.
		// 폼을 거치지 않고 아무 글자나 넣는 요청을 여기서 막는다
		String countryCode = client.getCountry().trim().toUpperCase(java.util.Locale.ROOT);
		if (!countries.isValid(countryCode)) {
			log.warn("[보안] 국가코드가 올바르지 않다 - IP: {}, 값: {}", clientIp, client.getCountry());
			writeAlert(response, "국가를 선택해 주세요.");
			return;
		}
		client.setCountry(countryCode);

		// 이메일 형식 검증
		String emailTrimmed = client.getEmail().trim().toLowerCase();
		if (!EMAIL_PATTERN.matcher(emailTrimmed).matches()) {
			writeAlert(response, "올바른 이메일 형식을 입력해 주세요.");
			return;
		}

		// 도메인 확장자 검증 (허용된 TLD만 가능)
		if (!isAllowedEmailDomain(emailTrimmed)) {
			log.warn("[보안] 허용되지 않은 이메일 도메인 - IP: {}, 이메일: {}", clientIp, emailTrimmed);
			writeAlert(response, "허용되지 않은 이메일 도메인입니다. 일반적인 이메일 주소를 사용해 주세요.");
			return;
		}

		// 전화번호 형식 검증
		if (!PHONE_PATTERN.matcher(client.getPhone().trim()).matches()) {
			writeAlert(response, "올바른 전화번호를 입력해 주세요.");
			return;
		}

		// HTML/스크립트 태그 포함 여부 검증 (XSS 방지)
		if (containsHtmlTags(client.getName()) || containsHtmlTags(client.getCompany())
				|| containsHtmlTags(client.getSubject())) {
			log.warn("[보안] HTML 태그 포함 요청 차단 - IP: {}", clientIp);
			writeAlert(response, "입력값에 허용되지 않는 문자가 포함되어 있습니다.");
			return;
		}

		// === 첨부파일 검증 ===
		String filename = null;
		String ext = null;

		if(file != null && !file.isEmpty()) {

			filename = file.getOriginalFilename().toLowerCase();

			if(filename.contains(".")) {
				ext = filename.substring(filename.lastIndexOf(".")+1).toLowerCase();
			}

			// 이중 확장자 검사 (예: document.pdf.exe)
			long dotCount = filename.chars().filter(ch -> ch == '.').count();
			if (dotCount > 1) {
				log.warn("[보안] 이중 확장자 파일 업로드 시도 차단 - IP: {}, 파일명: {}", clientIp, filename);
				writeAlert(response, "보안상 이중 확장자 파일은 업로드할 수 없습니다.");
				return;
			}

			if (BLOCK_EXT.contains(ext) || MACRO_EXT.contains(ext)) {
				log.warn("[보안] 차단 확장자 파일 업로드 시도 - IP: {}, 확장자: {}", clientIp, ext);
				writeAlert(response, "보안상 해당 확장자 파일은 업로드할 수 없습니다.");
				return;
			}

			if(!ALLOW_EXT.contains(ext)) {
				writeAlert(response, "지원되지 않는 파일 형식입니다. PDF, DOCX, XLSX, ZIP 등 정상 문서만 업로드 가능합니다.");
				return;
			}

		}

		// === 정상 처리 ===
		if (botReason == null) {
			client.setSpamYn("N");
			client.setSpamReason(null);
			log.info("[고객문의] 접수 - IP: {}, 이름: {}, 이메일: {}", clientIp, client.getName(), client.getEmail());
		} else {
			client.setSpamYn("Y");
			client.setSpamReason(botReason);
			log.warn("[고객문의] 봇으로 판정 - 근거: {}, IP: {}, 이름: {}, 이메일: {}",
					botReason, clientIp, client.getName(), client.getEmail());
		}

	    // 받는 사람은 저장보다 먼저 읽어 둔다. 저장이 깨졌을 때도 알려야 하기 때문이다.
	    List<CompanyEmail> list = companyEmailRepository.findAll();
	    String[] to = list.stream().map(CompanyEmail::getEmail).toArray(String[]::new);

	    try {
	        clientService.clientInsert(client, file);
	    } catch (Exception e) {
	        // 저장이 깨져도 문의 내용은 남겨야 한다. 로그와 메일 두 군데에 남긴다.
	        //
	        // 예전에는 예외가 그대로 위로 올라가 ControllerExceptionHandler 가
	        // {"message":"SQL Exception"} 만 돌려줬다. 메일 발송은 이 줄 아래에 있어서
	        // 아예 실행되지 않았고, 그래서 DB 에도 메일에도 아무것도 남지 않았다.
	        // 2026-11-05 에 이모지가 든 문의 한 건이 이렇게 통째로 사라졌다.
	        log.error("[고객문의] 저장 실패 - IP: {}, 이름: {}, 회사: {}, 이메일: {}, 전화: {}, 제목: {}, 본문: {}",
	                clientIp, client.getName(), client.getCompany(), client.getEmail(),
	                client.getPhone(), client.getSubject(), client.getComment(), e);

	        if (botReason == null) {
	            sendInBackground(() -> emailService.sendClientFailureMail(to, client, e.getMessage()));
	        }

	        writeAlert(response, "일시적인 오류로 문의가 접수되지 않았습니다. 잠시 후 다시 시도해 주세요.");
	        return;
	    }

	    // 봇이면 메일을 보내지 않는다. 화면 응답은 사람과 똑같이 돌려줘서
	    // 걸렀다는 사실을 알려 주지 않는다 (알려 주면 통과 조합을 찾아낸다)
	    if (botReason == null) {
	        sendInBackground(() -> emailService.sendClientMail(to, client));
	    }

	    response.setContentType("text/html; charset=UTF-8");
	    response.getWriter().write("""
	        <script>
	            alert('문의가 정상적으로 접수되었습니다.');
	            window.location.href = '/index';
	        </script>
	    """);
	}

	/** 메일이 화면 응답을 막지 않도록 뒤에서 보낸다. 메일이 실패해도 접수 자체에는 영향이 없다. */
	@FunctionalInterface
	private interface MailTask {
		void run() throws Exception;
	}

	private void sendInBackground(MailTask task) {
		ExecutorService executorService = Executors.newCachedThreadPool();
		executorService.submit(() -> {
			try {
				task.run();
			} catch (Exception e) {
				// 예전에는 printStackTrace 라 어느 문의인지 모른 채 스택만 찍혔다
				log.error("[고객문의] 메일 발송 실패", e);
			}
		});
		executorService.shutdown();
	}


	private boolean isBlank(String value) {
		return value == null || value.trim().isEmpty();
	}

	private boolean isAllowedEmailDomain(String email) {
		// 1. 허용 이메일 주소에 등록되어 있으면 무조건 통과
		if (allowedEmailAddressRepository.existsByEmailIgnoreCase(email)) {
			return true;
		}
		// 2. TLD 화이트리스트 체크
		int atIndex = email.lastIndexOf('@');
		if (atIndex < 0) return false;
		String domain = email.substring(atIndex + 1);
		List<AllowedEmailTld> tldList = allowedEmailTldRepository.findAll();
		if (tldList.isEmpty()) {
			return true; // TLD가 하나도 등록 안 되어있으면 제한 없음
		}
		for (AllowedEmailTld tld : tldList) {
			if (domain.endsWith("." + tld.getTld()) || domain.equals(tld.getTld())) {
				return true;
			}
		}
		return false;
	}

	private boolean containsHtmlTags(String value) {
		if (value == null) return false;
		return value.matches(".*<[^>]+>.*");
	}

	private void writeAlert(HttpServletResponse response, String message) throws IOException {
		response.setContentType("text/html; charset=UTF-8");
		response.getWriter().write(
			"<script>alert('" + message.replace("'", "\\'") + "'); history.back();</script>"
		);
	}
	
    @PostMapping("/clientDelete")
    public ResponseEntity<String> clientDelete(@RequestParam("id") Long id) {
        try {
            clientService.deleteClient(id);
            return ResponseEntity.ok("success");
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("fail");
        }
    }
}
