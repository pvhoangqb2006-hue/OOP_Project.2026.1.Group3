package group3.presentation.contract.approval;

import group3.domain.approval.ChangeRequest;
import group3.domain.approval.RequestStatus;
import group3.domain.catalog.PriceChangeRequest;
import group3.domain.catalog.ProductChangeRequest;
import group3.domain.catalog.StockChangeRequest;
import java.time.Instant;

/**
 * Dữ liệu yêu cầu thay đổi sản phẩm, giá hoặc kho gửi cho quản lý duyệt.
 *
 * @param requestId ID yêu cầu.
 * @param type Loại yêu cầu: PRODUCT_ADD, PRODUCT_UPDATE, PRODUCT_REMOVE, PRICE_CHANGE, STOCK_UPDATE hoặc RESTOCK.
 * @param status Trạng thái xử lý.
 * @param description Mô tả nội dung thay đổi.
 * @param articleId ID sản phẩm chịu tác động.
 * @param requesterId ID nhân viên lập yêu cầu.
 * @param createdAt Thời điểm tạo.
 * @param note Ghi chú hoặc lý do từ chối, có thể null.
 */
public record ChangeRequestResponse(
    String requestId,
    String type,
    RequestStatus status,
    String description,
    String articleId,
    String requesterId,
    Instant createdAt,
    String note) {
  /**
   * Ánh xạ yêu cầu và suy ra loại theo lớp con cụ thể.
   */
  public static ChangeRequestResponse of(ChangeRequest r) {
    return new ChangeRequestResponse(
        r.getId(),
        typeOf(r),
        r.getStatus(),
        r.getDescription(),
        r.getProduct().getId(),
        r.getRequester().getId(),
        r.getCreatedAt(),
        r.getNote());
  }

  /**
   * Tạo mã loại yêu cầu từ lớp con và thao tác cụ thể.
   */
  private static String typeOf(ChangeRequest r) {
    if (r instanceof ProductChangeRequest product) return "PRODUCT_" + product.getAction().name();
    if (r instanceof PriceChangeRequest) return "PRICE_CHANGE";
    if (r instanceof StockChangeRequest stock)
      return stock.getType() == StockChangeRequest.Type.UPDATE_STOCK ? "STOCK_UPDATE" : "RESTOCK";
    return "OTHER";
  }
}
