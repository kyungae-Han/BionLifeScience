package com.dev.BionLifeScienceWeb.controller;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import com.dev.BionLifeScienceWeb.service.BotGuard;

import lombok.RequiredArgsConstructor;

/**
 * 모든 화면에 폼 토큰을 하나씩 넣어 준다. 화면에서 ${formToken} 으로 쓴다.
 *
 * 고객문의 폼이 두 군데(모달의 contact.html, 회사소개의 about.html)에 있고
 * 서로 다른 컨트롤러가 그린다. 한쪽을 빠뜨리지 않으려고 전역으로 둔다.
 */
@ControllerAdvice
@RequiredArgsConstructor
public class FormTokenAdvice {

	private final BotGuard botGuard;

	@ModelAttribute("formToken")
	public String formToken() {
		return botGuard.issueToken();
	}
}
