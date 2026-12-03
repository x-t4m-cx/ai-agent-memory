package com.agentmemory.user_project_service.config;

import com.agentmemory.user_project_service.security.InternalApiKeyFilter;
import com.agentmemory.user_project_service.security.RestAccessDeniedHandler;
import com.agentmemory.user_project_service.security.RestAuthenticationEntryPoint;
import com.agentmemory.user_project_service.security.SessionAuthenticationFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Конфигурация безопасности: stateless-сессии на Bearer-токенах, роли ADMIN/DEVELOPER, отдельный служебный ключ для
 * internal API.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder(SecurityProperties properties) {
        SecurityProperties.Argon2 argon2 = properties.getArgon2();
        return new Argon2PasswordEncoder(argon2.getSaltLength(), argon2.getHashLength(), argon2.getParallelism(),
                argon2.getMemoryKb(), argon2.getIterations());
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
            SessionAuthenticationFilter sessionAuthenticationFilter, InternalApiKeyFilter internalApiKeyFilter,
            RestAuthenticationEntryPoint authenticationEntryPoint, RestAccessDeniedHandler accessDeniedHandler)
            throws Exception {
        http.csrf(AbstractHttpConfigurer::disable).httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable).logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login",
                                "/api/v1/auth/logout")
                        .permitAll().requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info")
                        .permitAll().requestMatchers("/api/v1/internal/**").hasRole("INTERNAL").anyRequest()
                        .authenticated())
                .exceptionHandling(handling -> handling.authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .addFilterBefore(internalApiKeyFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(sessionAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
