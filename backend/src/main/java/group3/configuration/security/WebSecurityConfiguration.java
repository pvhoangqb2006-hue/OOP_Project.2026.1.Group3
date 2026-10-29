package group3.configuration.security;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.domain.account.User;
import java.util.Locale;
import org.springframework.context.annotation.*;
import org.springframework.security.authentication.*;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.*;
import org.springframework.security.web.csrf.*;

@Configuration
public class WebSecurityConfiguration {
  @Bean
  PasswordEncoder passwordEncoder() {
    return PasswordEncoderFactories.createDelegatingPasswordEncoder();
  }

  @Bean
  SecurityContextRepository securityContextRepository() {
    return new HttpSessionSecurityContextRepository();
  }

  @Bean
  HttpSessionCsrfTokenRepository csrfRepository() {
    return new HttpSessionCsrfTokenRepository();
  }

  @Bean
  UserDetailsService userDetailsService(Repository<User> users, UnitOfWork tx) {
    return email ->
        tx.read(
            () -> {
              User user =
                  users.findAll().stream()
                      .filter(u -> u.getEmail().equals(email.trim().toLowerCase(Locale.ROOT)))
                      .findFirst()
                      .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
              return org.springframework.security.core.userdetails.User.withUsername(user.getId())
                  .password(user.getPasswordHash())
                  .roles(user.getRole().name())
                  .disabled(!user.isActive())
                  .build();
            });
  }

  @Bean
  AuthenticationManager authenticationManager(UserDetailsService details, PasswordEncoder encoder) {
    DaoAuthenticationProvider provider = new DaoAuthenticationProvider(details);
    provider.setPasswordEncoder(encoder);
    return new ProviderManager(provider);
  }

  @Bean
  SecurityFilterChain security(
      HttpSecurity http, SecurityContextRepository contexts, HttpSessionCsrfTokenRepository csrf)
      throws Exception {
    http.securityContext(c -> c.securityContextRepository(contexts))
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
        .csrf(
            c ->
                c.csrfTokenRepository(csrf)
                    .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                    .ignoringRequestMatchers("/api/v1/session"))
        .authorizeHttpRequests(
            a ->
                a.requestMatchers(
                        "/",
                        "/error",
                        "/api/v1/session",
                        "/api/v1/auth/register",
                        "/api/v1/auth/login",
                        "/api/v1/catalog/**")
                    .permitAll()
                    .anyRequest()
                    .authenticated())
        .exceptionHandling(
            e ->
                e.authenticationEntryPoint(
                        (req, res, error) ->
                            group3.presentation.http.error.ApiExceptionHandler.write(
                                res, 401, "AUTHENTICATION_REQUIRED", req))
                    .accessDeniedHandler(
                        (req, res, error) ->
                            group3.presentation.http.error.ApiExceptionHandler.write(
                                res,
                                403,
                                error instanceof MissingCsrfTokenException
                                        || error instanceof InvalidCsrfTokenException
                                    ? "CSRF_INVALID"
                                    : "FORBIDDEN",
                                req)))
        .formLogin(f -> f.disable())
        .httpBasic(b -> b.disable())
        .logout(l -> l.disable());
    return http.build();
  }
}
