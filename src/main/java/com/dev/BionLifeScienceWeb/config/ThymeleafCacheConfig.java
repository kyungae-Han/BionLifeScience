package com.dev.BionLifeScienceWeb.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.thymeleaf.spring6.templateresolver.SpringResourceTemplateResolver;

import jakarta.annotation.PostConstruct;

/**
 * 템플릿 캐시에 만료 시간을 준다.
 *
 * 운영(prod)은 spring.thymeleaf.cache 가 true 다. 톰캣이 기동할 때 읽은 템플릿을
 * 메모리에 들고 계속 쓰므로, FTP 로 html 하나를 고쳐 올려도 재시작 전에는
 * 반영되지 않는다. 운영 중인 사이트를 문구 하나 때문에 재시작하는 것은 부담이 크다.
 *
 * 스프링 부트의 ThymeleafProperties 에는 cache 라는 boolean 하나뿐이라
 * application.yml 만으로는 만료 시간을 줄 수 없다. 그래서 자동 설정이 만들어 둔
 * 리졸버를 받아 setCacheTTLMs 를 직접 걸어 준다.
 *
 * 값은 bion.thymeleaf.cache-ttl-ms 로 바꾼다. 0 이하면 아무것도 하지 않아
 * 예전처럼 영구 캐시로 돌고, 로컬(cache: false)에서도 건드리지 않는다.
 *
 * 로그를 영문으로 쓴 이유는 서버 JVM 이 ASCII 로케일이라
 * 한글이 catalina.out 에 ? 로 찍힐 것이기 때문이다.
 */
@Configuration
public class ThymeleafCacheConfig {

	private static final Logger log = LoggerFactory.getLogger(ThymeleafCacheConfig.class);

	private final SpringResourceTemplateResolver templateResolver;
	private final long cacheTtlMs;

	public ThymeleafCacheConfig(SpringResourceTemplateResolver templateResolver,
			@Value("${bion.thymeleaf.cache-ttl-ms:0}") long cacheTtlMs) {
		this.templateResolver = templateResolver;
		this.cacheTtlMs = cacheTtlMs;
	}

	@PostConstruct
	void applyTtl() {
		if (cacheTtlMs <= 0 || !templateResolver.isCacheable()) {
			log.info("Thymeleaf template cache TTL not applied (ttlMs={}, cacheable={})",
					cacheTtlMs, templateResolver.isCacheable());
			return;
		}
		templateResolver.setCacheTTLMs(cacheTtlMs);
		log.info("Thymeleaf template cache TTL = {} ms", cacheTtlMs);
	}
}
