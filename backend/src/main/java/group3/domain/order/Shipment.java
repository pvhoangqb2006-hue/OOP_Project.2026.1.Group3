package group3.domain.order;

import group3.shared.validation.Guard;
import java.time.Instant;

/**
 * Thông tin vận đơn gồm mã theo dõi, đơn vị vận chuyển và thời điểm tạo.
 */
public class Shipment implements java.io.Serializable {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Mã theo dõi vận đơn.
  private final String trackingNumber;
  // Tên đơn vị vận chuyển.
  private final String carrier;
  // Thời điểm tạo đối tượng.
  private final Instant createdAt = Instant.now();

  /**
   * Khởi tạo vận đơn với mã theo dõi và tên nhà vận chuyển không rỗng.
   */
  public Shipment(String trackingNumber, String carrier) {
    this.trackingNumber = Guard.notBlank(trackingNumber, "Mã vận đơn");
    this.carrier = Guard.notBlank(carrier, "Đơn vị vận chuyển");
  }

  /**
   * Trả mã theo dõi vận đơn.
   */
  public String getTrackingNumber() {
    return trackingNumber;
  }

  /**
   * Trả đơn vị vận chuyển.
   */
  public String getCarrier() {
    return carrier;
  }

  /**
   * Trả thời điểm tạo.
   */
  public Instant getCreatedAt() {
    return createdAt;
  }
}
