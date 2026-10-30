package group3.application.port.shipping;

import group3.domain.order.Order;
import group3.domain.order.Shipment;

/**
 * Hợp đồng tạo vận đơn để dịch vụ đơn hàng không phụ thuộc trực tiếp một hãng vận chuyển.
 */
public interface ShippingProvider {

  /**
   * Tạo hoặc lấy vận đơn của đơn hàng theo chính sách nhà vận chuyển.
   */
  Shipment createShipment(Order order);
}
