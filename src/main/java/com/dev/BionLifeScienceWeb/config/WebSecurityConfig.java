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
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.header.writers.frameoptions.XFrameOptionsHeaderWriter;
import org.springframework.security.web.header.writers.frameoptions.XFrameOptionsHeaderWriter.XFrameOptionsMode;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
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
    /**
     * 같은 사이트 안에서 iframe 으로 띄우라고 만들어 둔 주소들.
     *
     * 고객문의 모달의 개인정보처리방침·이용약관, 회사소개, 예약 신청이 이 주소를 띄운다.
     * 컨트롤러에서 X-Frame-Options 를 SAMEORIGIN 으로 넣어 두었지만,
     * 시큐리티의 XFrameOptionsHeaderWriter 가 **응답을 내보내는 시점에 조건 없이 덮어써서**
     * 실제로는 DENY 가 나갔다. 그래서 이 iframe 들이 전부 열리지 않고 있었다 (2026-11-30 확인).
     *
     * 아래에서 기본 writer 를 끄고, 이 주소에만 SAMEORIGIN 을, 나머지 전부에는 DENY 를 쓴다.
     * 전역을 SAMEORIGIN 으로 내리지 않는다.
     */
    private static final RequestMatcher SAME_ORIGIN_FRAMES = new OrRequestMatcher(
            new AntPathRequestMatcher("/front/company/privacy-policy/iframe"),
            new AntPathRequestMatcher("/front/company/privacy/iframe"));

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
        //    그래서 2026-11-16 에 86400(1일) 로 먼저 올려 보고, 이틀간 지켜본 뒤
        //    2026-11-18 에 31536000(1년) 으로 올렸다. 그 사이 카페24의 OpenJDK 긴급 패치로
        //    톰캣이 재시작됐는데도 헤더가 그대로 나오는 것을 확인했다.
        //    1일일 때는 Observatory 가 "6개월 미만" 으로 보고 부분 점수(-10)만 줬다.
        //    includeSubDomains 는 끈다. https 가 아닌 서브도메인까지 같이 막히기 때문이다.
        //    preload 는 쓰지 않는다. 서버 301 이 없으면 등록이 안 되고, 해제가 훨씬 어렵다.
        .headers(headers -> headers
            .httpStrictTransportSecurity(hsts -> hsts
                .requestMatcher(AnyRequestMatcher.INSTANCE)
                .includeSubDomains(false)
                .preload(false)
                .maxAgeInSeconds(31536000)   // 1년
            )
            .referrerPolicy(referrer -> referrer
                .policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)
            )
            .frameOptions(frame -> frame.disable())
            .addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(
                SAME_ORIGIN_FRAMES,
                new XFrameOptionsHeaderWriter(XFrameOptionsMode.SAMEORIGIN)))
            .addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(
                new NegatedRequestMatcher(SAME_ORIGIN_FRAMES),
                new XFrameOptionsHeaderWriter(XFrameOptionsMode.DENY)))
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
            // 관리자 업무 스크립트. 안에 저장 주소가 그대로 적혀 있어서 로그인 없이 못 받게 한다.
            // 테마에서 가져온 공용 라이브러리는 /administration/lib 에 그대로 두어야 한다.
            // 로그인 화면이 그것들을 읽기 때문에 lib 를 잠그면 로그인 화면이 깨진다.
            .requestMatchers("/administration/app/**").hasAnyAuthority("ROLE_ADMIN", "ROLE_USER")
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
