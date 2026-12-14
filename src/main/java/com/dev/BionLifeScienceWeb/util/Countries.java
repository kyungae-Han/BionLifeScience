package com.dev.BionLifeScienceWeb.util;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.stereotype.Component;

/**
 * 국가 목록과 국가코드 검사.
 *
 * 목록을 코드에 적어 두지 않는다. <b>JDK 가 들고 있는 ISO 3166-1 목록</b>을 쓴다
 * ({@code Locale.getISOCountries()}). 나라가 생기거나 이름이 바뀌어도 JDK 를 따라간다.
 *
 * 저장은 두 글자 코드(KR, US …)로 한다. 보여 줄 때 보고 있는 언어의 나라 이름으로 바꾼다.
 * 화면에서 이렇게 쓴다.
 *   &lt;option th:each="c : ${@countries.options(#locale)}" th:value="${c.code}" th:text="${c.name}"&gt;
 */
@Component("countries")
public class Countries {

	/** 국내 문의가 대부분이라 맨 위에 둔다 */
	private static final String HOME = "KR";

	private static final Set<String> VALID = Set.of(Locale.getISOCountries());

	public record Option(String code, String name) {
	}

	public boolean isValid(String code) {
		return code != null && VALID.contains(code.trim().toUpperCase(Locale.ROOT));
	}

	/** 보고 있는 언어의 나라 이름으로 정렬한 목록. 대한민국이 맨 앞이다 */
	public List<Option> options(Locale locale) {
		Locale view = locale == null ? Locale.KOREAN : locale;

		List<Option> list = new ArrayList<>();
		for (String code : VALID) {
			if (!HOME.equals(code)) {
				list.add(new Option(code, nameOf(code, view)));
			}
		}
		list.sort(Comparator.comparing(Option::name, java.text.Collator.getInstance(view)));

		List<Option> result = new ArrayList<>();
		result.add(new Option(HOME, nameOf(HOME, view)));
		result.addAll(list);
		return result;
	}

	/**
	 * 저장된 값을 사람이 읽을 모양으로.
	 *
	 * 두 글자 코드면 나라 이름으로 바꾸고, 아니면 그대로 돌려준다.
	 * 2026-12-14 이전 문의는 `대한민국` 처럼 이름이 통째로 저장돼 있다.
	 */
	public String display(String stored, Locale locale) {
		if (stored == null || stored.isBlank()) {
			return "";
		}
		String trimmed = stored.trim();
		if (trimmed.length() == 2 && isValid(trimmed)) {
			return nameOf(trimmed.toUpperCase(Locale.ROOT), locale == null ? Locale.KOREAN : locale);
		}
		return trimmed;
	}

	private String nameOf(String code, Locale view) {
		String name = new Locale.Builder().setRegion(code).build().getDisplayCountry(view);
		return name == null || name.isBlank() || name.equals(code) ? code : name;
	}

	/** 전체 코드. 검사용으로 밖에서 볼 일이 있을 때 */
	public List<String> codes() {
		return Arrays.asList(Locale.getISOCountries());
	}
}
