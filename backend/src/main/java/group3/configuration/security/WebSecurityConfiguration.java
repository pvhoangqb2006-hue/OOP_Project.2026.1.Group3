package group3.configuration.security;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.domain.account.User;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.csrf.InvalidCsrfTokenException;
import org.springframework.security.web.csrf.MissingCsrfTokenException;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Cấu hình xác thực bằng phiên HTTP, băm mật khẩu, CSRF và quyền truy cập URL. Các lỗi bảo mật được trả theo
 * cùng định dạng lỗi của API.
 */
@Configuration
public class WebSecurityConfiguration {
  /**
   * Tạo bộ băm hỗ trợ tiền tố thuật toán của Spring để lưu/đối chiếu mật khẩu.
   */
  @Bean
  PasswordEncoder passwordEncoder() {
    return PasswordEncoderFactories.createDelegatingPasswordEncoder();
  }

  /**
   * Lưu SecurityContext trong phiên HTTP để duy trì đăng nhập giữa các yêu cầu.
   */
  @Bean
  SecurityContextRepository securityContextRepository() {
    return new HttpSessionSecurityContextRepository();
  }

  /**
   * Lưu token CSRF trong phiên HTTP để kiểm tra yêu cầu thay đổi dữ liệu.
   */
  @Bean
  HttpSessionCsrfTokenRepository csrfRepository() {
    return new HttpSessionCsrfTokenRepository();
  }

  /**
   * Tra cứu email chuẩn hóa trong giao dịch, chuyển sang UserDetails với username là ID và vô hiệu tài khoản
   * không hoạt động.
   */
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

  /**
   * Kết nối tra cứu tài khoản với bộ đối chiếu mật khẩu qua DaoAuthenticationProvider.
   */
  @Bean
  AuthenticationManager authenticationManager(UserDetailsService details, PasswordEncoder encoder) {
    DaoAuthenticationProvider provider = new DaoAuthenticationProvider(details);
    provider.setPasswordEncoder(encoder);
    return new ProviderManager(provider);
  }

  @Bean
  UrlBasedCorsConfigurationSource apiCorsConfiguration(
      @Value("${fashion.web.allowed-origins:}") String origins) {
    List<String> allowedOrigins = Arrays.stream(origins.split(","))
        .map(String::strip)
        .filter(origin -> !origin.isEmpty())
        .toList();
    CorsConfiguration config = new CorsConfiguration();
    config.setAllowedOrigins(allowedOrigins);
    config.setAllowCredentials(true);
    config.validateAllowCredentials();
    config.setAllowedMethods(List.of("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
    config.setAllowedHeaders(
        List.of("Content-Type", "X-CSRF-TOKEN", "If-Match", "If-None-Match", "Idempotency-Key"));
    config.setExposedHeaders(List.of("ETag", "Location", "X-Request-Id"));
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/api/v1/**", config);
    return source;
  }

  /**
   * Cấu hình phiên, CSRF, URL công khai và lỗi JSON; các URL còn lại yêu cầu xác thực, dùng các endpoint đăng
   * nhập/đăng xuất riêng.
   */
  @Bean
  SecurityFilterChain security(
      HttpSecurity http,
      SecurityContextRepository contexts,
      HttpSessionCsrfTokenRepository csrf,
      UrlBasedCorsConfigurationSource apiCorsConfiguration)
      throws Exception {
    // CORS kiểm tra Origin trước khi bootstrap phiên. Các yêu cầu ghi khác cần token CSRF.
    http.securityContext(c -> c.securityContextRepository(contexts))
        .cors(c -> c.configurationSource(apiCorsConfiguration))
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
        .csrf(
            c ->
                c.csrfTokenRepository(csrf)
                    .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                    .ignoringRequestMatchers("/api/v1/session"))
        // Mở truy cập đăng ký, đăng nhập, catalog, gợi ý và tài liệu API. Giỏ, yêu thích và sự kiện cũng mở
        // cho khách ẩn danh; dịch vụ tự yêu cầu hồ sơ phiên hoặc tài khoản và kiểm tra vai trò.
        .authorizeHttpRequests(
            a ->
                a.requestMatchers(
                        "/",
                        "/index.html",
                        "/store.css",
                        "/shop", "/product", "/favorites", "/favorite", "/cart",
                        "/cart/item", "/login", "/register",
                        "/error",
                        "/openapi.yaml",
                        "/api/v1/session",
                        "/api/v1/auth/register",
                        "/api/v1/auth/login",
                        "/api/v1/catalog/**",
                        "/api/v1/recommendations/**",
                        "/api/v1/cart",
                        "/api/v1/cart/**",
                        "/api/v1/favorites",
                        "/api/v1/favorites/**",
                        "/api/v1/events",
                        "/api/v1/events/**")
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
