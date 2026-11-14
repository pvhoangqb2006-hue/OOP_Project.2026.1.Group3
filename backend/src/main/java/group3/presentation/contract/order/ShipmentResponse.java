package group3.presentation.contract.order;

import group3.domain.order.Shipment;
import java.time.Instant;

/**
 * Dữ liệu vận đơn trả qua API.
 *
 * @param trackingNumber Mã theo dõi vận đơn.
 * @param carrier Đơn vị vận chuyển.
 * @param createdAt Thời điểm tạo vận đơn.
 */
public record ShipmentResponse(String trackingNumber, String carrier, Instant createdAt) {
  /**
   * Ánh xạ vận đơn; trả null khi đơn chưa có vận đơn.
   */
  public static ShipmentResponse of(Shipment s) {
    return s == null ? null : new ShipmentResponse(s.getTrackingNumber(), s.getCarrier(), s.getCreatedAt());
  }
}
