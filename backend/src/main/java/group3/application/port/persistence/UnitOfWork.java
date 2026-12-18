package group3.application.port.persistence;

import java.util.function.Supplier;

/**
 * Hợp đồng thực thi thao tác trong giao dịch đọc/ghi và tạo bản sao độc lập. Cung cấp phiên bản danh mục để
 * kiểm tra con trỏ phân trang.
 */
public interface UnitOfWork {
  <T extends java.io.Serializable> T snapshot(T value);

  /**
   * Lấy phiên bản danh mục trong bản chụp giao dịch hiện tại.
   */
  long catalogRevision();

  /**
   * Thực hiện hàm trong phạm vi đọc và trả kết quả.
   */
  <T> T read(Supplier<T> action);

  /**
   * Thực hiện hàm trong phạm vi ghi; bản triển khai quyết định cách commit và rollback.
   */
  <T> T write(Supplier<T> action);

  /** Read the current recommendation inputs; durable adapters may use a revision-validated snapshot. */
  default <T> T recommendationRead(Supplier<T> action) { return read(action); }

  /** Bounded public catalog reads can share the same revision-validated read snapshot. */
  default <T> T catalogRead(Supplier<T> action) { return read(action); }

  /** Revalidate inventory and append the recommendation record in a separate transaction. */
  default <T> T recommendationWrite(Supplier<T> action) { return write(action); }

  default boolean durableRecommendationRecords() { return false; }

  /**
   * Chạy thao tác ghi không có giá trị trả về bằng cách bọc vào write().
   */
  default void run(Runnable action) {
    write(
        () -> {
          action.run();
          return null;
        });
  }
}
