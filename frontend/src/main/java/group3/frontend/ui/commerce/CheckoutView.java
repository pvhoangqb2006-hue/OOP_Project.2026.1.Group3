package group3.frontend.ui.commerce;

import group3.frontend.api.ApiException;
import group3.frontend.api.CommerceApi;
import group3.frontend.api.dto.AuthDtos.User;
import group3.frontend.api.dto.CommerceDtos.Address;
import group3.frontend.api.dto.CommerceDtos.Cart;
import group3.frontend.api.dto.CommerceDtos.CartItem;
import group3.frontend.api.dto.CommerceDtos.CartSnapshot;
import group3.frontend.api.dto.CommerceDtos.CheckoutRequest;
import group3.frontend.api.dto.CommerceDtos.Order;
import group3.frontend.api.dto.CommerceDtos.OrderItem;
import group3.frontend.state.ApiTaskRunner;
import group3.frontend.state.AppState;
import group3.frontend.ui.components.UiHelpers;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

public final class CheckoutView extends ScrollPane {
  private record PaymentOption(String code, String label) {
    @Override
    public String toString() {
      return label;
    }
  }

  private static final List<PaymentOption> PAYMENT_OPTIONS =
      List.of(
          new PaymentOption("COD", "Cash on delivery (COD)"),
          new PaymentOption("CARD", "Card (Demo gateway)"),
          new PaymentOption("E_WALLET", "E-Wallet (Demo gateway)"));

  private final CommerceApi commerceApi;
  private final AppState state;
  private final ApiTaskRunner tasks;
  private final Runnable onBackToCart;
  private final Runnable onViewOrders;
  private final Runnable onContinueShopping;

  private final VBox checkoutContainer = new VBox(20);
  private final VBox confirmationContainer = new VBox(18);
  private final VBox itemsSummaryBox = new VBox(8);
  private final Label quoteTotalLabel = new Label();
  private final Label quoteExpiryLabel = new Label();

  private final TextField receiverField = new TextField();
  private final TextField phoneField = new TextField();
  private final TextField streetField = new TextField();
  private final TextField cityField = new TextField();
  private final ComboBox<PaymentOption> paymentBox = new ComboBox<>();
  private final TextField voucherField = new TextField();
  private final Label formErrorLabel = new Label();
  private final Button placeOrderButton = new Button("Place order");

  private Cart quotedCart;
  private String lastPayloadFingerprint;
  private String activeIdempotencyKey;

  public CheckoutView(
      CommerceApi commerceApi,
      AppState state,
      ApiTaskRunner tasks,
      Runnable onBackToCart,
      Runnable onViewOrders,
      Runnable onContinueShopping) {
    this.commerceApi = Objects.requireNonNull(commerceApi, "commerceApi");
    this.state = Objects.requireNonNull(state, "state");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.onBackToCart = Objects.requireNonNull(onBackToCart, "onBackToCart");
    this.onViewOrders = Objects.requireNonNull(onViewOrders, "onViewOrders");
    this.onContinueShopping = Objects.requireNonNull(onContinueShopping, "onContinueShopping");

    buildCheckoutForm();

    confirmationContainer.setVisible(false);
    confirmationContainer.setManaged(false);
    confirmationContainer.setMaxWidth(720);

    VBox wrapper = new VBox(20, checkoutContainer, confirmationContainer);
    wrapper.setAlignment(Pos.TOP_CENTER);
    wrapper.setPadding(new Insets(28, 38, 50, 38));

    setContent(wrapper);
    setFitToWidth(true);
    getStyleClass().add("store-scroll");
  }

  public void openAndLoadQuote() {
    confirmationContainer.setVisible(false);
    confirmationContainer.setManaged(false);
    checkoutContainer.setVisible(true);
    checkoutContainer.setManaged(true);
    hideError();
    prefillFromUser();
    loadFreshQuote();
  }

  private void buildCheckoutForm() {
    Button backButton = new Button("← Back to cart");
    backButton.getStyleClass().add("quiet-button");
    backButton.setOnAction(event -> onBackToCart.run());

    Label heading = new Label("Checkout");
    heading.getStyleClass().add("hero-title");
    Button refreshQuoteButton = new Button("Refresh quote");
    refreshQuoteButton.getStyleClass().add("quiet-button");
    refreshQuoteButton.disableProperty().bind(state.busyProperty());
    refreshQuoteButton.setOnAction(event -> loadFreshQuote());

    HBox topBar = new HBox(12, backButton, UiHelpers.spacer(), refreshQuoteButton);
    topBar.setAlignment(Pos.CENTER_LEFT);

    Label summaryTitle = new Label("Order summary");
    summaryTitle.getStyleClass().add("section-title");
    quoteTotalLabel.getStyleClass().add("detail-price");
    quoteExpiryLabel.getStyleClass().add("muted");
    HBox totalRow = new HBox(12, new Label("Cart subtotal"), UiHelpers.spacer(), quoteTotalLabel);
    totalRow.setAlignment(Pos.CENTER_LEFT);

    VBox summaryCard =
        new VBox(10, summaryTitle, itemsSummaryBox, new Separator(), totalRow, quoteExpiryLabel);
    summaryCard.getStyleClass().add("card");

    Label shippingTitle = new Label("Shipping & payment");
    shippingTitle.getStyleClass().add("section-title");

    receiverField.setPromptText("Receiver full name");
    phoneField.setPromptText("0901000003");
    streetField.setPromptText("Street address");
    cityField.setPromptText("City (e.g. Ha Noi)");

    paymentBox.getItems().setAll(PAYMENT_OPTIONS);
    paymentBox.setValue(PAYMENT_OPTIONS.getFirst());
    paymentBox.setMaxWidth(Double.MAX_VALUE);

    voucherField.setPromptText("Optional voucher code (e.g. WELCOME10)");

    formErrorLabel.getStyleClass().add("inline-error");
    formErrorLabel.setWrapText(true);
    formErrorLabel.setVisible(false);
    formErrorLabel.setManaged(false);

    placeOrderButton.getStyleClass().add("primary-button");
    placeOrderButton.setOnAction(event -> submitOrder());

    VBox formCard =
        new VBox(
            12,
            shippingTitle,
            fieldGroup("Receiver name", receiverField),
            fieldGroup("Phone number", phoneField),
            fieldGroup("Street address", streetField),
            fieldGroup("City", cityField),
            fieldGroup("Payment method", paymentBox),
            fieldGroup("Voucher code (optional)", voucherField),
            formErrorLabel,
            new HBox(placeOrderButton));
    formCard.getStyleClass().add("card");

    checkoutContainer.getChildren().setAll(topBar, heading, summaryCard, formCard);
    checkoutContainer.setMaxWidth(720);
  }

  private void prefillFromUser() {
    User user = state.currentUser();
    if (user == null) {
      return;
    }
    if (receiverField.getText().isBlank() && user.fullName() != null) {
      receiverField.setText(user.fullName());
    }
    if (phoneField.getText().isBlank() && user.phone() != null) {
      phoneField.setText(user.phone());
    }
  }

  private void loadFreshQuote() {
    hideError();
    placeOrderButton.setDisable(true);
    tasks.run(
        "Fetching checkout quote…",
        commerceApi::getCart,
        this::applyQuotedCart,
        exception -> showError(tasks.describeError(exception)));
  }

  private void applyQuotedCart(CartSnapshot snapshot) {
    state.applyCart(snapshot);
    quotedCart = snapshot == null ? null : snapshot.cart();
    itemsSummaryBox.getChildren().clear();

    if (quotedCart == null || quotedCart.lines() == null || quotedCart.lines().isEmpty()) {
      quoteTotalLabel.setText("—");
      quoteExpiryLabel.setText("Your cart is empty.");
      placeOrderButton.setDisable(true);
      return;
    }

    for (CartItem line : quotedCart.lines()) {
      Label name = new Label(line.title() + " × " + line.quantity());
      Label price = new Label(line.lineTotal() == null ? "—" : line.lineTotal().display());
      HBox row = new HBox(10, name, UiHelpers.spacer(), price);
      row.setAlignment(Pos.CENTER_LEFT);
      itemsSummaryBox.getChildren().add(row);
    }

    quoteTotalLabel.setText(quotedCart.total() == null ? "—" : quotedCart.total().display());
    if (quotedCart.quoteToken() == null || quotedCart.quoteToken().isBlank()) {
      quoteExpiryLabel.setText("Sign in is required to receive a checkout quote.");
      placeOrderButton.setDisable(true);
    } else {
      String expiry =
          quotedCart.quoteExpiresAt() == null
              ? "Quote ready"
              : "Quote valid until " + quotedCart.quoteExpiresAt();
      quoteExpiryLabel.setText(expiry + " · Demo checkout mode");
      placeOrderButton.setDisable(quotedCart.hasUnpurchasableLines());
      if (quotedCart.hasUnpurchasableLines()) {
        showError("Some items in your cart are unavailable. Return to cart to remove them.");
      }
    }
  }

  private void submitOrder() {
    if (quotedCart == null || quotedCart.quoteToken() == null) {
      showError("Please refresh your checkout quote first.");
      return;
    }
    String receiver = trim(receiverField.getText());
    String phone = trim(phoneField.getText());
    String street = trim(streetField.getText());
    String city = trim(cityField.getText());
    PaymentOption payment = paymentBox.getValue();
    String voucher = trim(voucherField.getText());

    String validationError = validate(receiver, phone, street, city, payment);
    if (validationError != null) {
      showError(validationError);
      return;
    }

    hideError();
    CheckoutRequest request =
        new CheckoutRequest(
            quotedCart.revision(),
            quotedCart.quoteToken(),
            new Address(receiver, phone, street, city),
            payment.code(),
            voucher.isEmpty() ? null : voucher);

    String fingerprint =
        String.join(
            "|",
            quotedCart.revision(),
            quotedCart.quoteToken(),
            receiver,
            phone,
            street,
            city,
            payment.code(),
            voucher);
    if (!fingerprint.equals(lastPayloadFingerprint) || activeIdempotencyKey == null) {
      lastPayloadFingerprint = fingerprint;
      activeIdempotencyKey = UUID.randomUUID().toString();
    }
    String idempotencyKey = activeIdempotencyKey;

    placeOrderButton.setDisable(true);
    placeOrderButton.setText("Placing order…");

    tasks.run(
        "Placing order…",
        () -> commerceApi.placeOrder(request, idempotencyKey),
        order -> {
          placeOrderButton.setText("Place order");
          lastPayloadFingerprint = null;
          activeIdempotencyKey = null;
          showOrderConfirmation(order);
          refreshCartSilently();
        },
        exception -> {
          placeOrderButton.setText("Place order");
          placeOrderButton.setDisable(false);
          if (exception instanceof ApiException apiEx && "QUOTE_EXPIRED".equals(apiEx.code())) {
            showError("Your checkout quote expired. Refreshed quote — please review and place your order again.");
            loadFreshQuote();
          } else {
            showError(tasks.describeError(exception));
          }
        });
  }

  private void refreshCartSilently() {
    tasks.runSilent(commerceApi::getCart, state::applyCart, ignored -> state.clearCart());
  }

  private void showOrderConfirmation(Order order) {
    checkoutContainer.setVisible(false);
    checkoutContainer.setManaged(false);
    confirmationContainer.getChildren().clear();

    Label badge = new Label("Order confirmed · " + UiHelpers.nonBlank(order.mode(), "DEMO"));
    badge.getStyleClass().add("status-badge");

    Label heading = new Label("Thank you for your order!");
    heading.getStyleClass().add("hero-title");

    Label meta =
        new Label(
            "Order #"
                + order.orderId()
                + " · Status: "
                + order.status()
                + " · Payment: "
                + order.paymentStatus()
                + " ("
                + order.paymentMethod()
                + ")");
    meta.getStyleClass().add("muted");
    meta.setWrapText(true);

    VBox linesBox = new VBox(8);
    if (order.lines() != null) {
      for (OrderItem line : order.lines()) {
        HBox row =
            new HBox(
                10,
                new Label(line.title() + " × " + line.quantity()),
                UiHelpers.spacer(),
                new Label(line.lineTotal() == null ? "—" : line.lineTotal().display()));
        linesBox.getChildren().add(row);
      }
    }

    VBox totalsBox = new VBox(6);
    if (order.subtotal() != null) {
      totalsBox.getChildren().add(summaryRow("Subtotal", order.subtotal().display()));
    }
    if (order.discount() != null) {
      String label =
          order.voucherCode() == null ? "Discount" : "Discount (" + order.voucherCode() + ")";
      totalsBox.getChildren().add(summaryRow(label, "−" + order.discount().display()));
    }
    if (order.shippingFee() != null) {
      totalsBox.getChildren().add(summaryRow("Shipping", order.shippingFee().display()));
    }
    HBox grandTotal =
        summaryRow("Total", order.total() == null ? "—" : order.total().display());
    grandTotal.getChildren().forEach(node -> node.getStyleClass().add("product-price"));
    totalsBox.getChildren().add(grandTotal);

    VBox card =
        new VBox(14, badge, heading, meta, new Separator(), linesBox, new Separator(), totalsBox);
    if (order.shippingAddress() != null) {
      Address addr = order.shippingAddress();
      Label shippingInfo =
          new Label(
              "Delivering to: "
                  + addr.receiverName()
                  + " ("
                  + addr.phone()
                  + ") — "
                  + addr.street()
                  + ", "
                  + addr.city());
      shippingInfo.getStyleClass().add("muted");
      shippingInfo.setWrapText(true);
      card.getChildren().add(shippingInfo);
    }

    Button viewOrdersButton = new Button("View my orders");
    viewOrdersButton.getStyleClass().add("primary-button");
    viewOrdersButton.setOnAction(event -> onViewOrders.run());
    Button continueButton = new Button("Continue shopping");
    continueButton.getStyleClass().add("quiet-button");
    continueButton.setOnAction(event -> onContinueShopping.run());
    card.getChildren().add(new HBox(10, viewOrdersButton, continueButton));

    card.getStyleClass().add("card");
    confirmationContainer.getChildren().add(card);
    confirmationContainer.setVisible(true);
    confirmationContainer.setManaged(true);
  }

  private static HBox summaryRow(String label, String value) {
    HBox row = new HBox(10, new Label(label), UiHelpers.spacer(), new Label(value));
    row.setAlignment(Pos.CENTER_LEFT);
    return row;
  }

  private static String validate(
      String receiver, String phone, String street, String city, PaymentOption payment) {
    if (receiver.isBlank()) {
      return "Receiver name is required.";
    }
    String phoneError = UiHelpers.validatePhone(phone);
    if (phoneError != null) {
      return phoneError;
    }
    if (street.isBlank()) {
      return "Street address is required.";
    }
    if (city.isBlank()) {
      return "City is required.";
    }
    if (payment == null) {
      return "Please select a payment method.";
    }
    return null;
  }

  private static VBox fieldGroup(String labelText, Node input) {
    Label label = new Label(labelText);
    label.getStyleClass().add("field-label");
    return new VBox(5, label, input);
  }

  private static String trim(String value) {
    return value == null ? "" : value.trim();
  }

  private void showError(String message) {
    formErrorLabel.setText(message);
    formErrorLabel.setVisible(true);
    formErrorLabel.setManaged(true);
  }

  private void hideError() {
    formErrorLabel.setText("");
    formErrorLabel.setVisible(false);
    formErrorLabel.setManaged(false);
  }
}
