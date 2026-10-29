package group3.presentation.contract.order;

import group3.domain.account.Address;
import group3.domain.order.PaymentMethod;

public record CheckoutRequest(
    String expectedCartRevision,
    String quoteToken,
    Address address,
    PaymentMethod paymentMethod,
    String voucherCode) {}
