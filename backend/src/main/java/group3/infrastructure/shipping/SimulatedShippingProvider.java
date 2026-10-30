package group3.infrastructure.shipping;

import group3.application.port.shipping.ShippingProvider;
import group3.domain.order.Order;
import group3.domain.order.Shipment;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Nhà vận chuyển mô phỏng lưu vận đơn theo ID đơn hàng; cùng một đơn luôn nhận lại vận đơn đã tạo.
 */
public final class SimulatedShippingProvider implements ShippingProvider {
  // Vận đơn đã tạo, tra theo ID đơn hàng.
  private final ConcurrentHashMap<String, Shipment> shipments = new ConcurrentHashMap<>();

  /**
   * Tạo một vận đơn DEMO cho mỗi ID đơn; ConcurrentHashMap trả lại vận đơn cũ khi gọi lặp.
   */  @Override

  public Shipment createShipment(Order order) {
    return shipments.computeIfAbsent(
        order.getId(), id -> new Shipment("DEMO-" + id, "Simulated carrier"));
  }
}
