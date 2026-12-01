package com.dev.BionLifeScienceWeb.util;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;

import com.dev.BionLifeScienceWeb.model.Member;

/**
 * 지금 로그인한 관리자의 아이디.
 *
 * ⚠️ {@code authentication.getName()} 을 그냥 쓰면 안 된다.
 * 이 프로젝트는 로그인 토큰에 {@link Member} 엔티티를 통째로 담는데, Member 는
 * 표준 사용자 타입이 아니라서 스프링이 {@code toString()} 을 부른다.
 * 롬복 @ToString 이라 행 전체(비밀번호 해시 포함)가 문자열로 나온다.
 *
 * 2026-12-01 에 이 값이 updated_by(100자)에 들어가려다 'Data too long' 으로 튕겨서
 * 예약 설정 저장이 통째로 막혔다. 이력 테이블에는 잘려서 들어가 있었다.
 */
public final class AdminId {

	private AdminId() {
	}

	public static String current() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null) {
			return null;
		}

		Object principal = authentication.getPrincipal();
		if (principal instanceof Member member) {
			return member.getUsername();
		}
		if (principal instanceof UserDetails details) {
			return details.getUsername();
		}

		String name = authentication.getName();
		return name != null && name.length() > 100 ? name.substring(0, 100) : name;
	}
}
