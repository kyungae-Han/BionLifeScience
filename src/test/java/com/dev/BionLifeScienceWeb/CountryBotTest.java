package com.dev.BionLifeScienceWeb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.dev.BionLifeScienceWeb.model.Client;
import com.dev.BionLifeScienceWeb.repository.ClientRepository;
import com.dev.BionLifeScienceWeb.service.BotGuard;
import com.dev.BionLifeScienceWeb.util.Countries;

@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ActiveProfiles("test")
class CountryBotTest {

	private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/131.0 Safari/537.36";
	private static final String REF = "http://localhost/contact-body";

	private int ipSeq = 10;

	@Autowired private MockMvc mockMvc;
	@Autowired private ClientRepository clientRepository;
	@Autowired private BotGuard botGuard;
	@Autowired private Countries countries;

	@Test
	void countryListAndDisplay() throws Exception {
		assertThat(countries.isValid("KR")).isTrue();
		assertThat(countries.isValid("kr")).isTrue();
		assertThat(countries.isValid("ZZ")).isFalse();
		assertThat(countries.isValid("대한민국")).isFalse();
		assertThat(countries.isValid(null)).isFalse();

		var opts = countries.options(java.util.Locale.KOREAN);
		assertThat(opts.get(0).code()).isEqualTo("KR");
		assertThat(opts.get(0).name()).isEqualTo("대한민국");
		assertThat(opts).hasSizeGreaterThan(200);

		// 옛 문의는 이름이 통째로 들어 있다. 그대로 보여야 한다
		assertThat(countries.display("KR", java.util.Locale.KOREAN)).isEqualTo("대한민국");
		assertThat(countries.display("대한민국", java.util.Locale.KOREAN)).isEqualTo("대한민국");

		String html = mockMvc.perform(get("/contact-body")).andReturn().getResponse().getContentAsString();
		assertThat(html).contains("name=\"country\"").contains("value=\"KR\"").contains("required");
		System.out.println("[국가] 목록 " + opts.size() + "개, 첫 항목 " + opts.get(0).name());
	}

	@Test
	void rejectsBadCountryAndCatchesCrawlers() throws Exception {
		long before = clientRepository.count();

		// 국가가 없거나 엉뚱하면 접수 자체가 안 된다
		assertThat(saved("국가없음", b -> b)).isNull();
		assertThat(saved("국가이상", b -> b.param("country", "대한민국"))).isNull();
		assertThat(saved("국가ZZ", b -> b.param("country", "ZZ"))).isNull();
		assertThat(clientRepository.count()).as("거절된 건 저장도 안 된다").isEqualTo(before);

		// 여기부터는 저장되고 스팸 여부만 갈린다
		Long ok = saved("정상", UA, REF, b -> b.param("country", "KR"));
		Long tool = saved("도구UA", "python-requests/2.31", REF, b -> b.param("country", "KR"));
		Long noUa = saved("UA없음", null, REF, b -> b.param("country", "KR"));
		Long noRef = saved("리퍼러없음", UA, null, b -> b.param("country", "KR"));
		Long farRef = saved("남의리퍼러", UA, "https://evil.example.com/x", b -> b.param("country", "KR"));
		Long rep = saved("같은값", UA, REF, b -> b.param("country", "KR")
				.param("company", "같은값").param("subject", "같은값").param("comment", "같은값"));
		Long link = saved("링크폭탄", UA, REF, b -> b.param("country", "KR")
				.param("comment", "http://a.com http://b.com https://c.com 사세요"));

		check(ok, "N", null);
		check(tool, "Y", "ua-tool");
		check(noUa, "Y", "ua-missing");
		check(noRef, "Y", "no-referer");
		check(farRef, "Y", "foreign-referer");
		check(rep, "Y", "repeated");
		check(link, "Y", "link-spam");

		clientRepository.deleteAllById(List.of(ok, tool, noUa, noRef, farRef, rep, link));
		assertThat(clientRepository.count()).isEqualTo(before);
		System.out.println("[정리] 테스트 문의 삭제 완료");
	}

	private interface Tweak {
		MockHttpServletRequestBuilder apply(MockHttpServletRequestBuilder b);
	}

	private Long saved(String name, Tweak tweak) throws Exception {
		return saved(name, UA, REF, tweak);
	}

	/**
	 * 저장됐으면 id, 거절됐으면 null.
	 * ⚠️ MockMvc 의 header() 는 덮어쓰지 않고 덧붙인다. 그래서 헤더는 여기서 한 번만 넣는다
	 */
	private Long saved(String name, String ua, String referer, Tweak tweak) throws Exception {
		MockHttpServletRequestBuilder b = multipart("/clientInsert")
				.param("name", name)
				.param("company", "테스트회사")
				.param("email", "test@gmail.com")
				.param("phone", "031-572-2272")
				.param("subject", "제목")
				.param("comment", "안녕하세요. 제품 문의드립니다.")
				.param("formToken", oldToken())
				// 한 IP 로 몰면 속도제한(10분 5회)에 걸린다. 건마다 다른 IP 로 보낸다.
				// ClientIp 가 X-Forwarded-For 의 마지막 값을 읽는 것도 여기서 같이 확인된다
				.header("X-Forwarded-For", "203.0.113." + (ipSeq++));
		if (ua != null) {
			b = b.header("User-Agent", ua);
		}
		if (referer != null) {
			b = b.header("Referer", referer);
		}

		mockMvc.perform(tweak.apply(b)).andReturn();

		return clientRepository.findAll().stream()
				.filter(c -> name.equals(c.getName()))
				.map(Client::getId)
				.max(Long::compareTo)
				.orElse(null);
	}

	private String oldToken() {
		String token = botGuard.issueToken();
		long issued = Long.parseLong(token.substring(0, token.indexOf('.')));
		while (System.currentTimeMillis() - issued < 3100) {
			try {
				Thread.sleep(100);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}
		return token;
	}

	private void check(Long id, String spamYn, String reason) {
		assertThat(id).as("저장됐어야 한다").isNotNull();
		Client c = clientRepository.findById(id).orElseThrow();
		System.out.printf("  %-10s country=%s spam=%s reason=%s%n",
				c.getName(), c.getCountry(), c.getSpamYn(), c.getSpamReason());
		assertThat(c.getSpamYn()).as(c.getName()).isEqualTo(spamYn);
		assertThat(c.getSpamReason()).as(c.getName()).isEqualTo(reason);
		assertThat(c.getCountry()).isEqualTo("KR");
	}
}
