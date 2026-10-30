package group3.infrastructure.persistence.memory;

import group3.application.port.persistence.UnitOfWork;
import group3.domain.common.BaseEntity;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serial;
import java.io.Serializable;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Giao dịch demo dùng khóa và bản sao đồ thị đối tượng. Chỉ công bố trạng thái mới khi thao tác ghi hoàn tất;
 * lỗi làm bản sao đang sửa bị loại bỏ.
 */
public final class InMemoryUnitOfWork implements UnitOfWork {
  /**
   * Toàn bộ dữ liệu demo có thể tuần tự hóa để chụp và commit cùng nhau.
   */
  static final class State implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    // Các bảng thực thể theo tên, mỗi bảng tra cứu thực thể bằng ID.
    final HashMap<String, LinkedHashMap<String, BaseEntity>> tables = new HashMap<>();
    // Tăng khi giao dịch ghi thay đổi bảng sản phẩm hoặc danh mục.
    long catalogRevision;
  }

  /**
   * Bản chụp đang dùng và quyền ghi của giao dịch trên luồng hiện tại.
   *
   * @param state Bản chụp dữ liệu của giao dịch.
   * @param writable Có cho phép cập nhật dữ liệu hay không.
   */
  private record Scope(State state, boolean writable) {}

  // Khóa công bằng bảo đảm giao dịch ngoài cùng được thực thi lần lượt.
  private final ReentrantLock lock = new ReentrantLock(true);
  // Phạm vi giao dịch gắn riêng theo từng luồng xử lý.
  private final ThreadLocal<Scope> scope = new ThreadLocal<>();
  // Trạng thái đã commit; chỉ được thay sau khi giao dịch ghi thành công.
  private State committed = new State();

  /**
   * Thực hiện thao tác trên bản chụp đọc, không công bố thay đổi ra trạng thái đã commit.
   */  @Override

  public <T> T read(Supplier<T> action) {
    return execute(false, action);
  }

  /**
   * Thực hiện thao tác trên bản chụp có quyền ghi và commit khi thành công.
   */  @Override

  public <T> T write(Supplier<T> action) {
    return execute(true, action);
  }

  /**
   * Dùng lại phạm vi lồng nhau phù hợp; giao dịch ngoài cùng giữ khóa, sửa bản sao và chỉ commit khi hàm hoàn
   * tất.
   */
  private <T> T execute(boolean writable, Supplier<T> action) {
    // Giao dịch lồng nhau dùng chung bản chụp; không cho nâng giao dịch đọc thành ghi.
    Scope nested = scope.get();
    if (nested != null) {
      if (writable && !nested.writable())
        throw new IllegalStateException("Write inside read-only transaction");
      return action.get();
    }
    lock.lock();
    try {
      // Mọi sửa đổi diễn ra trên bản sao; nếu action ném lỗi thì committed giữ nguyên.
      State working = snapshot(committed);
      scope.set(new Scope(working, writable));
      T result = action.get();
      if (writable
          && (!sameTable(committed, working, "products")
              || !sameTable(committed, working, "categories"))) working.catalogRevision++;
      // Sao chép lần nữa để đối tượng trả ra không thể sửa trực tiếp trạng thái đã commit.
      if (writable) committed = snapshot(working);
      return result;
    } finally {
      scope.remove();
      lock.unlock();
    }
  }

  /**
   * So sánh nội dung tuần tự hóa của một bảng trước/sau để nhận diện thay đổi danh mục.
   */
  private boolean sameTable(State before, State after, String table) {
    return java.util.Arrays.equals(bytes(before.tables.get(table)), bytes(after.tables.get(table)));
  }

  /**
   * Tuần tự hóa đối tượng thành mảng byte để so sánh trạng thái.
   */
  private byte[] bytes(Object value) {
    try {
      var bytes = new ByteArrayOutputStream();
      try (var out = new ObjectOutputStream(bytes)) {
        out.writeObject(value);
      }
      return bytes.toByteArray();
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }

  /**
   * Lấy revision danh mục, yêu cầu đang ở trong một giao dịch.
   */  @Override

  public long catalogRevision() {
    if (scope.get() == null) throw new IllegalStateException("Snapshot required");
    return scope.get().state().catalogRevision;
  }

  /**
   * Lấy/tạo bảng trong bản chụp hiện tại và kiểm tra quyền ghi nếu cần.
   */
  Map<String, BaseEntity> table(String name, boolean write) {
    Scope current = scope.get();
    if (current == null || write && !current.writable())
      throw new IllegalStateException("Repository requires a unit of work");
    return current.state().tables.computeIfAbsent(name, ignored -> new LinkedHashMap<>());
  }

  /**
   * Sao chép sâu bằng tuần tự hóa rồi giải tuần tự hóa dữ liệu do chính adapter tạo; không nhận dữ liệu
   * ngoài.
   */
  @Override
  @SuppressWarnings("unchecked")
  public <T extends Serializable> T snapshot(T value) {
    try {
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
        out.writeObject(value);
      }
      // Chỉ đọc byte do chính adapter tạo, không giải tuần tự hóa dữ liệu gửi từ bên ngoài.
      try (ObjectInputStream in =
          new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
        return (T) in.readObject();
      }
    } catch (IOException | ClassNotFoundException e) {
      throw new IllegalStateException("Cannot snapshot demo state", e);
    }
  }
}
