package group3.web.mvc;

import group3.presentation.session.ShopperHttpSession;
import group3.web.tracking.StorefrontTracking;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
final class StorefrontSessionInterceptor implements HandlerInterceptor {
  private static final String STOREFRONT_PACKAGE = "group3.web";

  private final ShopperHttpSession sessions;
  private final StorefrontTracking tracking;

  StorefrontSessionInterceptor(ShopperHttpSession sessions, StorefrontTracking tracking) {
    this.sessions = sessions;
    this.tracking = tracking;
  }

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
    if (handler instanceof HandlerMethod method) {
      String handlerPackage = method.getBeanType().getPackageName();
      if (handlerPackage.equals(STOREFRONT_PACKAGE)
          || handlerPackage.startsWith(STOREFRONT_PACKAGE + ".")) {
        sessions.open(request, response);
        tracking.finishDetail(request.getSession(), request);
      }
    }
    return true;
  }
}
