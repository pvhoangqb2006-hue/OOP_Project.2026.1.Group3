package group3.configuration.integration;

import group3.application.port.recommendation.RecommendationProvider;
import group3.application.port.shipping.ShippingProvider;
import group3.application.recommendation.RuleBasedRecommendationProvider;
import group3.infrastructure.payment.SimulatedPaymentGateway;
import group3.infrastructure.recommendation.HttpRecommendationProvider;
import group3.infrastructure.shipping.SimulatedShippingProvider;
import java.net.URI;
import java.time.Duration;
import java.util.Locale;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

/**
 * Đăng ký adapter thanh toán, giao hàng mô phỏng và thành phần gợi ý khi chạy profile demo. Thành phần gợi ý
 * mặc định là bộ luật nội bộ; đặt fashion.recommendation.provider=http để gọi dịch vụ Python.
 */
@Configuration
@Profile({"demo", "postgres"})
public class DemoIntegrationConfiguration {
  /**
   * Đăng ký cổng thanh toán mô phỏng.
   */
  @Bean
  SimulatedPaymentGateway paymentGateway() {
    return new SimulatedPaymentGateway();
  }

  /**
   * Đăng ký nhà vận chuyển mô phỏng.
   */
  @Bean
  ShippingProvider shippingProvider() {
    return new SimulatedShippingProvider();
  }

  /**
   * Chọn thành phần gợi ý theo cấu hình: rules (mặc định) hoặc http kèm địa chỉ, thời gian chờ và phiên bản.
   */
  @Bean
  RecommendationProvider recommendationProvider(Environment environment) {
    String provider = environment.getProperty("fashion.recommendation.provider", "rules");
    if (!"http".equals(provider.trim().toLowerCase(Locale.ROOT)))
      return new RuleBasedRecommendationProvider();
    return new HttpRecommendationProvider(
        URI.create(
            environment.getProperty(
                "fashion.recommendation.url", "http://localhost:8001/v1/recommendations")),
        Duration.ofMillis(
            environment.getProperty("fashion.recommendation.connect-timeout-ms", Long.class, 300L)),
        Duration.ofMillis(
            environment.getProperty("fashion.recommendation.timeout-ms", Long.class, 800L)),
        Duration.ofMillis(
            environment.getProperty("fashion.recommendation.catalog-sync-timeout-ms", Long.class, 2000L)),
        environment.getProperty("fashion.recommendation.supported-major-version", Integer.class, 1));
  }
}
