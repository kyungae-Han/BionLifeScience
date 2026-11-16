package com.dev.BionLifeScienceWeb.config;

import org.springframework.boot.autoconfigure.security.servlet.PathRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;
import org.thymeleaf.extras.springsecurity6.dialect.SpringSecurityDialect;

import com.dev.BionLifeScienceWeb.handler.AjaxAuthenticationEntryPoint;
import com.dev.BionLifeScienceWeb.handler.CustomAuthFailureHandler;

import lombok.RequiredArgsConstructor;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
@EnableMethodSecurity(prePostEnabled = true, securedEnabled = true)
public class WebSecurityConfig {

    private final CustomAuthFailureHandler customFailureHandler;

    @Bean
    SpringSecurityDialect springSecurityDialect() {
        return new SpringSecurityDialect();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
    
    /**
     * SecurityFilterChain: Spring Security 6 버전 적용
     */
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    	http
        // 보안 헤더. nosniff, X-Frame-Options 등 나머지는 스프링 기본값을 그대로 쓴다.
        //
        // HSTS 는 원래 request.isSecure() 일 때만 나간다. 그런데 카페24는 앞단 nginx 가
        // TLS 를 끊고 톰캣에는 http 로만 넘기므로 이 값이 영원히 false 다. 그래서 2026-11-16
        // 보안 점검(Mozilla HTTP Observatory) 에서 HSTS 미적용으로 20점이 깎였다.
        // 스킴을 따지지 않고 항상 내보내도록 requestMatcher 를 열어 둔다.
        // 브라우저는 http 응답에 붙은 HSTS 를 규격상 무시하므로 부작용이 없다.
        //
        // ⚠️ max-age 동안은 되돌릴 수 없다. 인증서가 끊기면 그 기간 내내 접속이 막힌다.
        //    그래서 1일로 시작한다. 재스캔으로 확인한 뒤 31536000(1년) 으로 올린다.
        //    includeSubDomains 는 끈다. https 가 아닌 서브도메인까지 같이 막히기 때문이다.
        //    preload 는 쓰지 않는다. 서버 301 이 없으면 등록이 안 되고, 해제가 훨씬 어렵다.
        .headers(headers -> headers
            .httpStrictTransportSecurity(hsts -> hsts
                .requestMatcher(AnyRequestMatcher.INSTANCE)
                .includeSubDomains(false)
                .preload(false)
                .maxAgeInSeconds(86400)
            )
            .referrerPolicy(referrer -> referrer
                .policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)
            )
        )
        .csrf(csrf -> csrf.disable())
        .authorizeHttpRequests(auth -> auth
            .requestMatchers(PathRequest.toStaticResources().atCommonLocations()).permitAll()
            .requestMatchers("/api/v1/join").denyAll()
            // 관리자와 일반회원이 들어온다. 일반회원이 어느 대카테고리를 쓸지는
            // AdminMenuInterceptor 가 주소마다 확인한다. 계정 관리는 관리자만이다
            .requestMatchers("/admin/memberInsert", "/admin/memberList", "/admin/memberDelete/**",
                             "/admin/memberEdit/**", "/admin/memberUpdate").hasAuthority("ROLE_ADMIN")
            .requestMatchers("/clientDelete").hasAnyAuthority("ROLE_ADMIN", "ROLE_USER")
            .requestMatchers("/admin", "/admin/**").hasAnyAuthority("ROLE_ADMIN", "ROLE_USER")
            .requestMatchers("/**", "/api/v1/**").permitAll()
            .anyRequest().authenticated()
        )
        .formLogin(form -> form
            .loginPage("/memberLoginForm")
            .loginProcessingUrl("/memberLogin")
            .failureHandler(customFailureHandler)
            .defaultSuccessUrl("/admin/index", true)
            .permitAll()
        )
        .logout(logout -> logout
            .logoutUrl("/logout")
            .logoutSuccessUrl("/memberLoginForm")
            .deleteCookies("JSESSIONID")
            .invalidateHttpSession(true)
            .permitAll()
        )
        .exceptionHandling(ex -> ex
            .authenticationEntryPoint(new AjaxAuthenticationEntryPoint("/memberLoginForm"))
        );
    return http.build();
    }

    /**
     * AuthenticationManager Bean 등록
     */
    @Bean
    AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }
}
