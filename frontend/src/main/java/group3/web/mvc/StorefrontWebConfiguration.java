package group3.web.mvc;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
class StorefrontWebConfiguration implements WebMvcConfigurer {
  private final StorefrontSessionInterceptor sessions;

  StorefrontWebConfiguration(StorefrontSessionInterceptor sessions) {
    this.sessions = sessions;
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(sessions);
  }
}
