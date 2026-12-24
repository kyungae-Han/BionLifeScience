package com.dev.BionLifeScienceWeb.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.thymeleaf.spring6.templateresolver.SpringResourceTemplateResolver;

import jakarta.annotation.PostConstruct;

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
