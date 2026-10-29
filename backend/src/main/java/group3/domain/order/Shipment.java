package group3.domain.order;

import group3.shared.validation.Guard;
import java.time.Instant;

public class Shipment implements java.io.Serializable {

  private final String trackingNumber;
  private final String carrier;
  private final Instant createdAt = Instant.now();

  public Shipment(String trackingNumber, String carrier) {
    this.trackingNumber = Guard.notBlank(trackingNumber, "Mã vận đơn");
    this.carrier = Guard.notBlank(carrier, "Đơn vị vận chuyển");
  }

  public String getTrackingNumber() {
    return trackingNumber;
  }

  public String getCarrier() {
    return carrier;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
