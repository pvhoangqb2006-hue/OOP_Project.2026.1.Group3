package group3.configuration.security;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.domain.account.User;
import java.util.Locale;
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

  /**
   * Cấu hình phiên, CSRF, URL công khai và lỗi JSON; các URL còn lại yêu cầu xác thực, dùng các endpoint đăng
   * nhập/đăng xuất riêng.
   */
  @Bean
  SecurityFilterChain security(
      HttpSecurity http, SecurityContextRepository contexts, HttpSessionCsrfTokenRepository csrf)
      throws Exception {
    // Endpoint tạo phiên tự kiểm tra Origin; các yêu cầu ghi khác phải có token CSRF.
    http.securityContext(c -> c.securityContextRepository(contexts))
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
        .csrf(
            c ->
                c.csrfTokenRepository(csrf)
                    .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                    .ignoringRequestMatchers("/api/v1/session"))
        // Mở truy cập đăng ký, đăng nhập và catalog; nghiệp vụ tiếp tục kiểm tra vai trò tại dịch vụ.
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
