package group3.infrastructure.shipping;

import group3.application.port.shipping.ShippingProvider;
import group3.domain.order.Order;
import group3.domain.order.Shipment;
import java.util.concurrent.ConcurrentHashMap;

public final class SimulatedShippingProvider implements ShippingProvider {
  private final ConcurrentHashMap<String, Shipment> shipments = new ConcurrentHashMap<>();

  public Shipment createShipment(Order order) {
    return shipments.computeIfAbsent(
        order.getId(), id -> new Shipment("DEMO-" + id, "Simulated carrier"));
  }
}
