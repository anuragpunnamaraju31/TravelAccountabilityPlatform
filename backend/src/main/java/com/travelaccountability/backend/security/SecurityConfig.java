package com.travelaccountability.backend.security;

import com.travelaccountability.backend.common.ApiError;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.ObjectMapper;

@Configuration
public class SecurityConfig {

	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwtService, ObjectMapper mapper,
			Clock clock, @Value("${app.rate-limit.auth-requests-per-minute}") int authLimitPerMinute,
			@Value("${app.rate-limit.client-ip-header:}") String clientIpHeader) throws Exception {
		AuthRateLimitFilter rateLimit = new AuthRateLimitFilter(
				new SlidingWindowRateLimiter(authLimitPerMinute, 60_000L, clock::millis), mapper, clientIpHeader);
		http.csrf(csrf -> csrf.disable()) // stateless bearer-token API: no cookies, hence no CSRF surface
				.cors(Customizer.withDefaults())
				.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(a -> a
						.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
						.requestMatchers("/actuator/health", "/actuator/health/**", "/api/v1/auth/**").permitAll()
						.anyRequest().authenticated())
				.exceptionHandling(e -> e
						.authenticationEntryPoint((req, res, ex) -> write(res, mapper, 401, "UNAUTHENTICATED",
								"Authentication required."))
						.accessDeniedHandler((req, res, ex) -> write(res, mapper, 403, "FORBIDDEN", "Access denied.")))
				.addFilterBefore(rateLimit, UsernamePasswordAuthenticationFilter.class)
				.addFilterBefore(new JwtAuthenticationFilter(jwtService), UsernamePasswordAuthenticationFilter.class);
		return http.build();
	}

	@Bean
	CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origins}") String origins) {
		List<String> allowed = Arrays.stream(origins.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
		if (allowed.isEmpty() || allowed.stream().anyMatch(o -> o.contains("*"))) {
			throw new IllegalStateException("CORS_ALLOWED_ORIGINS must list explicit origins; wildcards are not allowed");
		}
		CorsConfiguration config = new CorsConfiguration();
		config.setAllowedOrigins(allowed);
		config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
		config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
		config.setAllowCredentials(false);
		config.setMaxAge(3600L);
		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", config);
		return source;
	}

	private static void write(HttpServletResponse res, ObjectMapper mapper, int status, String code, String message)
			throws IOException {
		res.setStatus(status);
		res.setContentType(MediaType.APPLICATION_JSON_VALUE);
		res.getWriter().write(mapper.writeValueAsString(ApiError.of(status, code, message, Map.of())));
	}
}
