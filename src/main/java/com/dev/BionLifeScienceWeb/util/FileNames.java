package com.dev.BionLifeScienceWeb.util;

import java.util.Locale;

/**
 * 올린 파일의 이름을 저장용 이름으로 바꿀 때 쓴다.
 *
 * 올린 이름을 저장 이름에 그대로 붙이면 한글이 든 이름에서 운영 서버가 깨진다.
 * 리눅스 JVM 의 파일명 인코딩이 ASCII 라서,
 * java.nio 는 InvalidPathException 을 던지고(= 업로드 500),
 * java.io 는 예외 없이 '?????.jpg' 로 저장해 두었다가 나중에 404 가 난다.
 * 윈도우 로컬은 한글 이름을 받아 주므로 로컬 시험으로는 잡히지 않는다
 * (2026-11-30 운영 로그에서 확인).
 *
 * 그래서 저장 이름에는 확장자만 쓴다.
 * 사람에게 보여 줄 원래 이름은 파일이 아니라 DB 칼럼에 따로 담는다.
 */
public final class FileNames {

	private FileNames() {
	}

	/**
	 * 확장자를 ASCII 소문자로 뽑는다. 점을 포함해서 돌려준다 (".jpg").
	 * 점이 없거나, 글자·숫자가 아닌 것이 섞여 있으면 빈 문자열이다.
	 */
	public static String ext(String originalName) {
		if (originalName == null) {
			return "";
		}

		int dot = originalName.lastIndexOf('.');
		if (dot < 0 || dot == originalName.length() - 1) {
			return "";
		}

		String ext = originalName.substring(dot + 1).toLowerCase(Locale.ROOT);
		return ext.matches("[a-z0-9]{1,10}") ? "." + ext : "";
	}
}
