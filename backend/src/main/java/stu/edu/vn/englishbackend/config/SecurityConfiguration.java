package stu.edu.vn.englishbackend.config;

import java.io.IOException;
import java.util.List;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import stu.edu.vn.englishbackend.user.UserRepository;

@Configuration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class SecurityConfiguration {
    @Bean UserDetailsService bearerOnly() { return new InMemoryUserDetailsManager(); }

    @Bean
    SecurityFilterChain security(HttpSecurity http, Environment environment, UserRepository users) throws Exception {
        http.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
        // These API routes authenticate with explicit Bearer tokens, never cookies.
        http.csrf(csrf -> csrf.ignoringRequestMatchers("/api/v1/**"));
        http.authorizeHttpRequests(auth -> {
            auth.requestMatchers(HttpMethod.GET, "/api/v1/health").permitAll();
            auth.requestMatchers(HttpMethod.POST,"/api/v1/auth/register","/api/v1/auth/login","/api/v1/auth/refresh",
                    "/api/v1/auth/password-reset/request", "/api/v1/auth/password-reset/verify",
                    "/api/v1/auth/password-reset/complete").permitAll();
            if (environment.acceptsProfiles(Profiles.of("dev"))) {
                auth.requestMatchers(HttpMethod.GET,"/v3/api-docs","/v3/api-docs/**","/swagger-ui.html","/swagger-ui/**").permitAll();
            }
            if (environment.acceptsProfiles(Profiles.of("dev", "online-demo"))
                    && environment.getProperty("demo.admin-web.enabled", boolean.class, false)) {
                auth.requestMatchers(HttpMethod.GET, "/demo-admin/index.html", "/demo-admin/assets/**").permitAll();
            }
            auth.requestMatchers("/api/v1/admin/**").hasRole("ADMIN");
            auth.requestMatchers("/api/v1/me","/api/v1/me/password","/api/v1/auth/logout").authenticated();
            auth.requestMatchers(HttpMethod.GET, "/api/v1/me/avatar").authenticated();
            auth.requestMatchers(HttpMethod.POST, "/api/v1/quiz-attempts", "/api/v1/story-attempts").authenticated();
            auth.requestMatchers(HttpMethod.GET, "/api/v1/topics", "/api/v1/topics/{id}/vocabulary",
                    "/api/v1/me/notebook", "/api/v1/topics/{topicId}/quizzes", "/api/v1/quizzes/{quizId}",
                    "/api/v1/topics/{id}/stories", "/api/v1/stories/{id}", "/api/v1/stories/{id}/test",
                    "/api/v1/me/attempts", "/api/v1/me/attempts/{attemptId}").authenticated();
            auth.requestMatchers(HttpMethod.POST, "/api/v1/me/item-shop/snapshot", "/api/v1/me/badges/snapshot").hasRole("USER");
            auth.requestMatchers(HttpMethod.PUT, "/api/v1/me/item-shop/streak-freeze/purchases/{id}").hasRole("USER");
            auth.requestMatchers(HttpMethod.POST, "/api/v1/me/daily-plans/today", "/api/v1/me/flashcard-sessions", "/api/v1/me/study-sessions").authenticated();
            auth.requestMatchers(HttpMethod.PUT, "/api/v1/me/daily-plans/{id}/difficulty",
                    "/api/v1/me/flashcard-sessions/{id}/completion", "/api/v1/me/study-sessions/{id}/heartbeats/{sequence}").authenticated();
            auth.requestMatchers(HttpMethod.GET, "/api/v1/me/point-transactions", "/api/v1/me/earned-xp",
                    "/api/v1/me/weekly-leaderboard").authenticated();
            auth.requestMatchers(HttpMethod.PUT, "/api/v1/me/notebook/{wordId}").authenticated();
            auth.requestMatchers(HttpMethod.DELETE, "/api/v1/me/notebook/{wordId}").authenticated();
            auth.requestMatchers(HttpMethod.POST, "/api/v1/ai/word-lookup", "/api/v1/ai/sentence-feedback").hasRole("USER");
            auth.requestMatchers(HttpMethod.GET, "/api/v1/me/notebook/ai-words").hasRole("USER");
            auth.requestMatchers(HttpMethod.PUT, "/api/v1/me/notebook/ai-words/{word}").hasRole("USER");
            auth.requestMatchers(HttpMethod.DELETE, "/api/v1/me/notebook/ai-words/{word}").hasRole("USER");
            auth.anyRequest().denyAll();
        });
        http.oauth2ResourceServer(oauth -> {
            oauth.addObjectPostProcessor(new org.springframework.security.config.ObjectPostProcessor<org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter>() {
                @Override public <O extends org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter> O postProcess(O filter) {
                    // The default failure handler rethrows service failures instead of calling the entry point.
                    filter.setAuthenticationFailureHandler((request,response,ex) -> unauthorized(response,ex));
                    return filter;
                }
            });
            oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(token -> {
                    long id;
                    try { id=Long.parseLong(token.getSubject()); }
                    catch (NumberFormatException ex) { throw new OAuth2AuthenticationException("invalid_token"); }
                    Object version=token.getClaim("ver");
                    if (!(version instanceof Number)) throw new OAuth2AuthenticationException("invalid_token");
                    try {
                        var user=users.findById(id).orElseThrow(() -> new OAuth2AuthenticationException("invalid_token"));
                        if (((Number)version).longValue()!=user.getTokenVersion()) throw new OAuth2AuthenticationException("invalid_token");
                        return new JwtAuthenticationToken(token,List.of(new SimpleGrantedAuthority("ROLE_"+user.getRole())));
                    } catch (DataAccessException | org.springframework.transaction.CannotCreateTransactionException ex) { throw new AuthenticationServiceException("Database unavailable",ex); }
                }))
                .authenticationEntryPoint((request,response,ex) -> unauthorized(response,ex))
                .accessDeniedHandler((request,response,ex) -> error(response,403,"FORBIDDEN","Bạn không có quyền thực hiện thao tác này."));
        });
        http.exceptionHandling(errors -> errors
                .authenticationEntryPoint((request,response,ex) -> unauthorized(response,ex))
                .accessDeniedHandler((request,response,ex) -> error(response,403,"FORBIDDEN","Bạn không có quyền thực hiện thao tác này.")));
        return http.build();
    }
    private void unauthorized(HttpServletResponse response,Exception ex) throws IOException {
        if (ex instanceof AuthenticationServiceException) error(response,503,"SERVICE_UNAVAILABLE","Cơ sở dữ liệu tạm thời không sẵn sàng.");
        else {
            response.setHeader("WWW-Authenticate","Bearer");
            error(response,401,"AUTH_REQUIRED","Phiên không hợp lệ. Vui lòng đăng nhập lại.");
        }
    }
    private void error(HttpServletResponse response,int status,String code,String message) throws IOException {
        response.setStatus(status);response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":\""+code+"\",\"message\":\""+message+"\"}");
    }
}
