package group3.presentation.contract.catalog;

/**
 * Dữ liệu JSON thêm ảnh sản phẩm.
 *
 * @param url Đường dẫn ảnh HTTP/HTTPS.
 */
public record ProductImageRequest(String url) {}
