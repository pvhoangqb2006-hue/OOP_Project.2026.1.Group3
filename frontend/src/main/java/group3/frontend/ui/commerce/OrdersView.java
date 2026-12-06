package group3.frontend.ui.commerce;

import group3.frontend.api.CommerceApi;
import group3.frontend.api.dto.CommerceDtos.Address;
import group3.frontend.api.dto.CommerceDtos.Order;
import group3.frontend.api.dto.CommerceDtos.OrderItem;
import group3.frontend.api.dto.CommerceDtos.OrderPage;
import group3.frontend.api.dto.CommerceDtos.Refund;
import group3.frontend.api.dto.CommerceDtos.Shipment;
import group3.frontend.state.ApiTaskRunner;
import group3.frontend.state.AppState;
import group3.frontend.ui.components.UiHelpers;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

public final class OrdersView extends ScrollPane {
  private static final int PAGE_SIZE = 10;

  private enum SubTab {
    ORDERS,
    REFUNDS
  }

  private final CommerceApi commerceApi;
  private final AppState state;
  private final ApiTaskRunner tasks;
  private final Consumer<String> onOpenArticleId;
  private final Runnable onBrowseShop;

  private final Button ordersTabButton = new Button("My orders");
  private final Button refundsTabButton = new Button("Refund requests");

  private final VBox ordersPane = new VBox(16);
  private final VBox ordersListBox = new VBox(12);
  private final VBox emptyOrdersBox = new VBox(12);
  private final Button loadMoreButton = new Button("Load more orders");

  private final VBox orderDetailPane = new VBox(16);

  private final VBox refundsPane = new VBox(14);
  private final VBox refundsListBox = new VBox(12);
  private final VBox emptyRefundsBox = new VBox(10);

  private final List<Order> loadedOrders = new ArrayList<>();
  private String nextOrdersCursor;
  private SubTab activeSubTab = SubTab.ORDERS;

  public OrdersView(
      CommerceApi commerceApi,
      AppState state,
      ApiTaskRunner tasks,
      Consumer<String> onOpenArticleId,
      Runnable onBrowseShop) {
    this.commerceApi = Objects.requireNonNull(commerceApi, "commerceApi");
    this.state = Objects.requireNonNull(state, "state");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.onOpenArticleId = Objects.requireNonNull(onOpenArticleId, "onOpenArticleId");
    this.onBrowseShop = Objects.requireNonNull(onBrowseShop, "onBrowseShop");

    Label heading = new Label("Orders & refunds");
    heading.getStyleClass().add("hero-title");
    Label subtitle =
        new Label("Track deliveries, manage pending orders, and view refund updates.");
    subtitle.getStyleClass().add("muted");

    Button refreshButton = new Button("Refresh");
    refreshButton.getStyleClass().add("quiet-button");
    refreshButton.disableProperty().bind(state.busyProperty());
    refreshButton.setOnAction(event -> refreshCurrentTab());

    HBox headerRow =
        new HBox(12, new VBox(4, heading, subtitle), UiHelpers.spacer(), refreshButton);
    headerRow.setAlignment(Pos.CENTER_LEFT);

    ordersTabButton.getStyleClass().add("nav-button");
    ordersTabButton.setOnAction(event -> showOrdersTab());
    refundsTabButton.getStyleClass().add("nav-button");
    refundsTabButton.setOnAction(event -> showRefundsTab());
    HBox subTabs = new HBox(8, ordersTabButton, refundsTabButton);
    subTabs.setAlignment(Pos.CENTER_LEFT);

    buildOrdersPane();
    buildRefundsPane();

    orderDetailPane.setVisible(false);
    orderDetailPane.setManaged(false);
    orderDetailPane.setMaxWidth(860);

    VBox content =
        new VBox(20, headerRow, subTabs, ordersPane, orderDetailPane, refundsPane);
    content.setPadding(new Insets(28, 38, 50, 38));

    setContent(content);
    setFitToWidth(true);
    getStyleClass().add("store-scroll");

    updateSubTabStyles();
  }

  public void openOrders() {
    activeSubTab = SubTab.ORDERS;
    showListSurface();
    updateSubTabStyles();
    loadOrders(false);
  }

  private void showOrdersTab() {
    activeSubTab = SubTab.ORDERS;
    showListSurface();
    updateSubTabStyles();
    loadOrders(false);
  }

  private void showRefundsTab() {
    activeSubTab = SubTab.REFUNDS;
    showListSurface();
    updateSubTabStyles();
    loadRefunds();
  }

  private void refreshCurrentTab() {
    if (activeSubTab == SubTab.REFUNDS) {
      loadRefunds();
    } else {
      showListSurface();
      loadOrders(false);
    }
  }

  private void buildOrdersPane() {
    Label emptyTitle = new Label("No orders yet.");
    emptyTitle.getStyleClass().add("section-subtitle");
    Label emptyHint =
        new Label("Once you complete checkout, your orders and tracking numbers will appear here.");
    emptyHint.getStyleClass().add("muted");
    Button shopButton = new Button("Shop the collection");
    shopButton.getStyleClass().add("primary-button");
    shopButton.setOnAction(event -> onBrowseShop.run());
    emptyOrdersBox.getChildren().addAll(emptyTitle, emptyHint, shopButton);
    emptyOrdersBox.getStyleClass().add("card");
    emptyOrdersBox.setVisible(false);
    emptyOrdersBox.setManaged(false);

    loadMoreButton.getStyleClass().add("quiet-button");
    loadMoreButton.disableProperty().bind(state.busyProperty());
    loadMoreButton.setVisible(false);
    loadMoreButton.setManaged(false);
    loadMoreButton.setOnAction(event -> loadOrders(true));

    ordersPane.getChildren().addAll(emptyOrdersBox, ordersListBox, loadMoreButton);
    ordersPane.setMaxWidth(860);
  }

  private void buildRefundsPane() {
    Label emptyTitle = new Label("No refund requests.");
    emptyTitle.getStyleClass().add("section-subtitle");
    Label emptyHint =
        new Label("Delivered orders can be refunded from their order detail page.");
    emptyHint.getStyleClass().add("muted");
    emptyRefundsBox.getChildren().addAll(emptyTitle, emptyHint);
    emptyRefundsBox.getStyleClass().add("card");
    emptyRefundsBox.setVisible(false);
    emptyRefundsBox.setManaged(false);

    refundsPane.getChildren().addAll(emptyRefundsBox, refundsListBox);
    refundsPane.setMaxWidth(860);
    refundsPane.setVisible(false);
    refundsPane.setManaged(false);
  }

  private void showListSurface() {
    orderDetailPane.setVisible(false);
    orderDetailPane.setManaged(false);

    boolean showOrders = activeSubTab == SubTab.ORDERS;
    ordersPane.setVisible(showOrders);
    ordersPane.setManaged(showOrders);
    refundsPane.setVisible(!showOrders);
    refundsPane.setManaged(!showOrders);
  }

  private void updateSubTabStyles() {
    ordersTabButton.getStyleClass().remove("nav-button-active");
    refundsTabButton.getStyleClass().remove("nav-button-active");
    if (activeSubTab == SubTab.ORDERS) {
      ordersTabButton.getStyleClass().add("nav-button-active");
    } else {
      refundsTabButton.getStyleClass().add("nav-button-active");
    }
  }

  private void loadOrders(boolean append) {
    String cursor = append ? nextOrdersCursor : null;
    if (append && (cursor == null || cursor.isBlank())) {
      return;
    }
    tasks.run(
        append ? "Loading more orders…" : "Loading your orders…",
        () -> commerceApi.listMyOrders(cursor, PAGE_SIZE),
        page -> renderOrders(page, append));
  }

  private void renderOrders(OrderPage page, boolean append) {
    if (!append) {
      loadedOrders.clear();
      ordersListBox.getChildren().clear();
    }
    List<Order> items = page == null || page.items() == null ? List.of() : page.items();
    loadedOrders.addAll(items);
    for (Order order : items) {
      ordersListBox.getChildren().add(buildOrderSummaryCard(order));
    }
    nextOrdersCursor = page == null ? null : page.nextCursor();
    boolean hasMore = nextOrdersCursor != null && !nextOrdersCursor.isBlank();
    loadMoreButton.setVisible(hasMore);
    loadMoreButton.setManaged(hasMore);

    boolean empty = loadedOrders.isEmpty();
    emptyOrdersBox.setVisible(empty);
    emptyOrdersBox.setManaged(empty);
  }

  private VBox buildOrderSummaryCard(Order order) {
    Label orderIdLabel = new Label("Order #" + order.orderId());
    orderIdLabel.getStyleClass().add("section-subtitle");

    Label statusBadge = statusPill(order.status());
    Label paymentBadge = paymentPill(order.paymentStatus());
    Label modeBadge = new Label(UiHelpers.nonBlank(order.mode(), "DEMO"));
    modeBadge.getStyleClass().add("reason-badge");

    HBox badges = new HBox(8, statusBadge, paymentBadge, modeBadge);
    badges.setAlignment(Pos.CENTER_LEFT);

    int itemCount =
        order.lines() == null
            ? 0
            : order.lines().stream().mapToInt(OrderItem::quantity).sum();
    Label meta =
        new Label(
            itemCount
                + (itemCount == 1 ? " item" : " items")
                + " · "
                + UiHelpers.nonBlank(order.paymentMethod(), "—")
                + (order.createdAt() == null ? "" : " · " + order.createdAt()));
    meta.getStyleClass().add("muted");

    Label totalLabel = new Label(order.total() == null ? "—" : order.total().display());
    totalLabel.getStyleClass().add("detail-price");

    Button viewButton = new Button("View details");
    viewButton.getStyleClass().add("quiet-button");
    viewButton.setOnAction(event -> openOrderDetail(order.orderId()));

    HBox topRow =
        new HBox(
            12,
            new VBox(6, orderIdLabel, badges, meta),
            UiHelpers.spacer(),
            new VBox(8, totalLabel, viewButton));
    topRow.setAlignment(Pos.CENTER_LEFT);

    VBox card = new VBox(8, topRow);
    card.getStyleClass().add("card");
    return card;
  }

  private void openOrderDetail(String orderId) {
    tasks.run(
        "Loading order details…",
        () -> commerceApi.getMyOrder(orderId),
        order -> showOrderDetail(order, null, false));
  }

  private void showOrderDetail(Order order, String feedbackText, boolean isError) {
    ordersPane.setVisible(false);
    ordersPane.setManaged(false);
    refundsPane.setVisible(false);
    refundsPane.setManaged(false);
    orderDetailPane.getChildren().clear();

    Button backButton = new Button("← Back to orders");
    backButton.getStyleClass().add("quiet-button");
    backButton.setOnAction(
        event -> {
          activeSubTab = SubTab.ORDERS;
          showListSurface();
          updateSubTabStyles();
          loadOrders(false);
        });

    Button refreshDetailButton = new Button("Refresh order");
    refreshDetailButton.getStyleClass().add("quiet-button");
    refreshDetailButton.disableProperty().bind(state.busyProperty());
    refreshDetailButton.setOnAction(event -> openOrderDetail(order.orderId()));

    HBox topBar = new HBox(10, backButton, UiHelpers.spacer(), refreshDetailButton);
    topBar.setAlignment(Pos.CENTER_LEFT);

    Label title = new Label("Order #" + order.orderId());
    title.getStyleClass().add("section-title");
    HBox badges =
        new HBox(
            8,
            statusPill(order.status()),
            paymentPill(order.paymentStatus()),
            new Label(UiHelpers.nonBlank(order.paymentMethod(), "")));
    badges.setAlignment(Pos.CENTER_LEFT);

    Label createdLabel =
        new Label(
            "Placed: "
                + UiHelpers.nonBlank(order.createdAt(), "—")
                + " · Mode: "
                + UiHelpers.nonBlank(order.mode(), "DEMO"));
    createdLabel.getStyleClass().add("muted");

    VBox linesBox = new VBox(8);
    Label itemsHeading = new Label("Items");
    itemsHeading.getStyleClass().add("section-subtitle");
    linesBox.getChildren().add(itemsHeading);
    if (order.lines() != null) {
      for (OrderItem item : order.lines()) {
        Button itemLink = new Button(item.title() + " × " + item.quantity());
        itemLink.getStyleClass().add("link-button");
        itemLink.setOnAction(event -> onOpenArticleId.accept(item.articleId()));
        Label linePrice =
            new Label(item.lineTotal() == null ? "—" : item.lineTotal().display());
        HBox row = new HBox(10, itemLink, UiHelpers.spacer(), linePrice);
        row.setAlignment(Pos.CENTER_LEFT);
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
    HBox totalRow = summaryRow("Total", order.total() == null ? "—" : order.total().display());
    totalRow.getChildren().forEach(node -> node.getStyleClass().add("product-price"));
    totalsBox.getChildren().add(totalRow);

    VBox detailCard =
        new VBox(12, title, badges, createdLabel, new Separator(), linesBox, new Separator(), totalsBox);

    if (order.shippingAddress() != null) {
      Address addr = order.shippingAddress();
      Label addrHeading = new Label("Shipping address");
      addrHeading.getStyleClass().add("section-subtitle");
      Label addrText =
          new Label(
              addr.receiverName()
                  + " ("
                  + addr.phone()
                  + ") — "
                  + addr.street()
                  + ", "
                  + addr.city());
      addrText.getStyleClass().add("muted");
      addrText.setWrapText(true);
      detailCard.getChildren().addAll(new Separator(), addrHeading, addrText);
    }

    if (order.shipment() != null) {
      Shipment shipment = order.shipment();
      Label shipHeading = new Label("Shipment tracking");
      shipHeading.getStyleClass().add("section-subtitle");
      Label shipText =
          new Label(
              UiHelpers.nonBlank(shipment.carrier(), "Carrier")
                  + " · Tracking #"
                  + UiHelpers.nonBlank(shipment.trackingNumber(), "—")
                  + (shipment.createdAt() == null ? "" : " · Shipped " + shipment.createdAt()));
      shipText.getStyleClass().add("availability");
      shipText.setWrapText(true);
      detailCard.getChildren().addAll(new Separator(), shipHeading, shipText);
    }

    if (feedbackText != null && !feedbackText.isBlank()) {
      Label feedback = new Label(feedbackText);
      feedback.getStyleClass().add(isError ? "inline-error" : "inline-success");
      feedback.setWrapText(true);
      detailCard.getChildren().add(feedback);
    }

    VBox actionsBox = buildOrderActions(order);
    if (!actionsBox.getChildren().isEmpty()) {
      detailCard.getChildren().addAll(new Separator(), actionsBox);
    }

    detailCard.getStyleClass().add("card");
    orderDetailPane.getChildren().setAll(topBar, detailCard);
    orderDetailPane.setVisible(true);
    orderDetailPane.setManaged(true);
  }

  private VBox buildOrderActions(Order order) {
    VBox actions = new VBox(12);
    HBox primaryRow = new HBox(10);
    primaryRow.setAlignment(Pos.CENTER_LEFT);

    if (canRetryPayment(order)) {
      Button retryPaymentButton = new Button("Retry payment");
      retryPaymentButton.getStyleClass().add("primary-button");
      retryPaymentButton.disableProperty().bind(state.busyProperty());
      retryPaymentButton.setOnAction(
          event ->
              tasks.run(
                  "Processing payment…",
                  () -> commerceApi.retryOrderPayment(order.orderId()),
                  updated ->
                      showOrderDetail(
                          updated,
                          "Payment update: " + updated.paymentStatus() + ".",
                          "FAILED".equalsIgnoreCase(updated.paymentStatus())),
                  exception -> showOrderDetail(order, tasks.describeError(exception), true)));
      primaryRow.getChildren().add(retryPaymentButton);
    }

    if (canCancel(order)) {
      Button cancelButton = new Button("Cancel order");
      cancelButton.getStyleClass().add("danger-button");
      cancelButton.disableProperty().bind(state.busyProperty());

      HBox confirmBox = new HBox(8);
      confirmBox.setAlignment(Pos.CENTER_LEFT);
      confirmBox.setVisible(false);
      confirmBox.setManaged(false);
      Label confirmPrompt = new Label("Cancel this order?");
      Button confirmYes = new Button("Confirm cancel");
      confirmYes.getStyleClass().add("danger-button");
      confirmYes.disableProperty().bind(state.busyProperty());
      confirmYes.setOnAction(
          event ->
              tasks.run(
                  "Cancelling order…",
                  () -> commerceApi.cancelMyOrder(order.orderId()),
                  updated -> showOrderDetail(updated, "Order has been cancelled.", false),
                  exception -> showOrderDetail(order, tasks.describeError(exception), true)));
      Button confirmNo = new Button("Keep order");
      confirmNo.getStyleClass().add("quiet-button");
      confirmNo.setOnAction(
          event -> {
            confirmBox.setVisible(false);
            confirmBox.setManaged(false);
            cancelButton.setVisible(true);
            cancelButton.setManaged(true);
          });
      confirmBox.getChildren().addAll(confirmPrompt, confirmYes, confirmNo);

      cancelButton.setOnAction(
          event -> {
            cancelButton.setVisible(false);
            cancelButton.setManaged(false);
            confirmBox.setVisible(true);
            confirmBox.setManaged(true);
          });

      primaryRow.getChildren().addAll(cancelButton, confirmBox);
    }

    if (!primaryRow.getChildren().isEmpty()) {
      actions.getChildren().add(primaryRow);
    }

    if ("DELIVERED".equalsIgnoreCase(order.status())) {
      Label refundHeading = new Label("Request a refund");
      refundHeading.getStyleClass().add("section-subtitle");
      TextField reasonField = new TextField();
      reasonField.setPromptText("Tell us why you want to return or refund this order…");
      Label refundError = new Label();
      refundError.getStyleClass().add("inline-error");
      refundError.setVisible(false);
      refundError.setManaged(false);

      Button submitRefund = new Button("Submit refund request");
      submitRefund.getStyleClass().add("quiet-button");
      submitRefund.disableProperty().bind(state.busyProperty());
      submitRefund.setOnAction(
          event -> {
            String reason = reasonField.getText() == null ? "" : reasonField.getText().trim();
            if (reason.isBlank()) {
              refundError.setText("Please provide a reason for the refund request.");
              refundError.setVisible(true);
              refundError.setManaged(true);
              return;
            }
            refundError.setVisible(false);
            refundError.setManaged(false);
            tasks.run(
                "Submitting refund request…",
                () -> commerceApi.requestRefund(order.orderId(), reason),
                refund ->
                    showOrderDetail(
                        order,
                        "Refund request #" + refund.refundId() + " submitted (status: " + refund.status() + ").",
                        false),
                exception -> {
                  refundError.setText(tasks.describeError(exception));
                  refundError.setVisible(true);
                  refundError.setManaged(true);
                });
          });
      actions.getChildren().addAll(refundHeading, reasonField, refundError, new HBox(submitRefund));
    }

    return actions;
  }

  private void loadRefunds() {
    tasks.run(
        "Loading refund requests…",
        commerceApi::listMyRefundRequests,
        page -> renderRefunds(page == null || page.items() == null ? List.of() : page.items()));
  }

  private void renderRefunds(List<Refund> refunds) {
    refundsListBox.getChildren().clear();
    boolean empty = refunds.isEmpty();
    emptyRefundsBox.setVisible(empty);
    emptyRefundsBox.setManaged(empty);

    for (Refund refund : refunds) {
      Label title = new Label("Refund #" + refund.refundId());
      title.getStyleClass().add("section-subtitle");
      Button orderLink = new Button("Order #" + refund.orderId());
      orderLink.getStyleClass().add("link-button");
      orderLink.setOnAction(event -> openOrderDetail(refund.orderId()));

      Label badge = refundStatusPill(refund.status());
      Label amount = new Label(refund.amount() == null ? "—" : refund.amount().display());
      amount.getStyleClass().add("product-price");

      HBox topRow = new HBox(10, title, badge, UiHelpers.spacer(), amount);
      topRow.setAlignment(Pos.CENTER_LEFT);

      Label reason = new Label("Reason: " + UiHelpers.nonBlank(refund.reason(), "—"));
      reason.setWrapText(true);
      Label created = new Label("Submitted: " + UiHelpers.nonBlank(refund.createdAt(), "—"));
      created.getStyleClass().add("muted");

      VBox card = new VBox(8, topRow, orderLink, reason, created);
      if (refund.note() != null && !refund.note().isBlank()) {
        Label note = new Label("Manager note: " + refund.note());
        note.getStyleClass().add("muted");
        note.setWrapText(true);
        card.getChildren().add(note);
      }
      card.getStyleClass().add("card");
      refundsListBox.getChildren().add(card);
    }
  }

  private static boolean canRetryPayment(Order order) {
    if (order == null || !"PENDING".equalsIgnoreCase(order.status())) {
      return false;
    }
    boolean prepaid =
        "CARD".equalsIgnoreCase(order.paymentMethod())
            || "E_WALLET".equalsIgnoreCase(order.paymentMethod());
    boolean retryablePayment =
        "UNPAID".equalsIgnoreCase(order.paymentStatus())
            || "FAILED".equalsIgnoreCase(order.paymentStatus());
    return prepaid && retryablePayment;
  }

  private static boolean canCancel(Order order) {
    if (order == null) {
      return false;
    }
    boolean cancellableStatus =
        "PENDING".equalsIgnoreCase(order.status())
            || "CONFIRMED".equalsIgnoreCase(order.status());
    boolean inFlightPayment =
        "PROCESSING".equalsIgnoreCase(order.paymentStatus())
            || "REFUNDING".equalsIgnoreCase(order.paymentStatus());
    return cancellableStatus && !inFlightPayment;
  }

  private static Label statusPill(String status) {
    String label = UiHelpers.nonBlank(status, "UNKNOWN");
    Label pill = new Label(label);
    String upper = label.toUpperCase(Locale.ROOT);
    if ("DELIVERED".equals(upper) || "CONFIRMED".equals(upper)) {
      pill.getStyleClass().add("status-badge");
    } else if ("CANCELLED".equals(upper) || "REFUNDED".equals(upper)) {
      pill.getStyleClass().add("badge-danger");
    } else {
      pill.getStyleClass().add("badge-warn");
    }
    return pill;
  }

  private static Label paymentPill(String paymentStatus) {
    String label = "Payment: " + UiHelpers.nonBlank(paymentStatus, "UNKNOWN");
    Label pill = new Label(label);
    String upper = UiHelpers.nonBlank(paymentStatus, "").toUpperCase(Locale.ROOT);
    if ("PAID".equals(upper)) {
      pill.getStyleClass().add("status-badge");
    } else if ("FAILED".equals(upper)) {
      pill.getStyleClass().add("badge-danger");
    } else {
      pill.getStyleClass().add("reason-badge");
    }
    return pill;
  }

  private static Label refundStatusPill(String status) {
    String label = UiHelpers.nonBlank(status, "PENDING");
    Label pill = new Label(label);
    String upper = label.toUpperCase(Locale.ROOT);
    if ("APPROVED".equals(upper)) {
      pill.getStyleClass().add("status-badge");
    } else if ("REJECTED".equals(upper)) {
      pill.getStyleClass().add("badge-danger");
    } else {
      pill.getStyleClass().add("badge-warn");
    }
    return pill;
  }

  private static HBox summaryRow(String label, String value) {
    HBox row = new HBox(10, new Label(label), UiHelpers.spacer(), new Label(value));
    row.setAlignment(Pos.CENTER_LEFT);
    return row;
  }
}
