package group3.configuration.integration;

import group3.application.port.shipping.ShippingProvider;
import group3.infrastructure.payment.SimulatedPaymentGateway;
import group3.infrastructure.shipping.SimulatedShippingProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Đăng ký adapter thanh toán và giao hàng mô phỏng khi chạy profile demo.
 */
@Configuration
@Profile("demo")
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
}
