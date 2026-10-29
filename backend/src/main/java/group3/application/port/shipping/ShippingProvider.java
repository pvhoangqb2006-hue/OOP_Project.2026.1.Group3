package group3.application.port.shipping;

import group3.domain.order.Order;
import group3.domain.order.Shipment;

public interface ShippingProvider {

  Shipment createShipment(Order order);
}
