package group3.configuration.integration;

import group3.application.port.shipping.ShippingProvider;
import group3.infrastructure.payment.SimulatedPaymentGateway;
import group3.infrastructure.shipping.SimulatedShippingProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/** Demo-profile payment and shipping adapters. */
@Configuration
@Profile("demo")
public class DemoIntegrationConfiguration {
  @Bean
  SimulatedPaymentGateway paymentGateway() {
    return new SimulatedPaymentGateway();
  }

  @Bean
  ShippingProvider shippingProvider() {
    return new SimulatedShippingProvider();
  }
}
