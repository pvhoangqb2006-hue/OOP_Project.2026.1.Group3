package group3.infrastructure.persistence.snapshot;

import group3.application.port.persistence.UnitOfWork;
import group3.domain.common.BaseEntity;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serial;
import java.io.Serializable;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Giao dịch dùng bản sao đồ thị đối tượng. Chỉ công bố trạng thái mới khi thao tác ghi hoàn tất;
 * lỗi làm bản sao đang sửa bị loại bỏ.
 */
public abstract class SnapshotUnitOfWork implements UnitOfWork {
  /**
   * Toàn bộ dữ liệu có thể tuần tự hóa để chụp và commit cùng nhau.
   */
  protected static final class State implements Serializable {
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
  private record Scope(State state, boolean writable, boolean sqlWritable, Transaction transaction) {}

  private final ThreadLocal<Scope> scope = new ThreadLocal<>();

  protected abstract <T> T transact(boolean writable, Function<Transaction, T> action);

  protected interface Transaction {
    byte[] load();
    void store(byte[] payload);

    default void storeUsers(Collection<BaseEntity> users) {}

    default void syncRecommendationPurchases(Collection<BaseEntity> orders) {}
    default void captureRecommendationPurchases(Collection<BaseEntity> orders) {}
    default void prepareRecommendationSnapshot(State state) {}
  }

  /**
   * Thực hiện thao tác trên bản chụp đọc, không công bố thay đổi ra trạng thái đã commit.
   */
  @Override
  public <T> T read(Supplier<T> action) {
    return execute(false, action);
  }

  /**
   * Thực hiện thao tác trên bản chụp có quyền ghi và commit khi thành công.
   */
  @Override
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
    return transact(writable, transaction -> {
      byte[] payload = transaction.load();
      State working = payload == null ? new State() : decode(payload);
      byte[] products = writable ? bytes(working.tables.get("products")) : null;
      byte[] categories = writable ? bytes(working.tables.get("categories")) : null;
      if (writable) {
        var orders = working.tables.get("orders");
        transaction.captureRecommendationPurchases(orders == null ? List.of() : orders.values());
      }
      scope.set(new Scope(working, writable, writable, transaction));
      try {
        T result = action.get();
        if (writable) {
          if (!Arrays.equals(products, bytes(working.tables.get("products")))
              || !Arrays.equals(categories, bytes(working.tables.get("categories")))) {
            working.catalogRevision++;
          }
          byte[] updated = bytes(working);
          if (!Arrays.equals(payload, updated)) transaction.store(updated);
          var users = working.tables.get("users");
          transaction.storeUsers(users == null ? List.of() : users.values());
          var orders = working.tables.get("orders");
          transaction.syncRecommendationPurchases(orders == null ? List.of() : orders.values());
          transaction.prepareRecommendationSnapshot(working);
        }
        return result;
      } finally {
        scope.remove();
      }
    });
  }

  /** Only use the shared graph through getters. Snapshot repositories cannot mutate it. */
  protected final <T> T readSharedSnapshot(State state, Transaction transaction, boolean sqlWritable, Supplier<T> action) {
    if (scope.get() != null) throw new IllegalStateException("Shared snapshot requires an independent transaction");
    scope.set(new Scope(state, false, sqlWritable, transaction));
    try { return action.get(); }
    finally { scope.remove(); }
  }

  protected final State decodeState(byte[] payload) { return payload == null ? new State() : decode(payload); }
  protected final boolean inTransaction() { return scope.get() != null; }

  /** A detached graph for recommendation getters; reuse the catalog when its own revision is unchanged. */
  protected final State recommendationSnapshot(State working, State previous) {
    State result = new State();
    result.catalogRevision = working.catalogRevision;
    var products = working.tables.get("products");
    if (products != null) {
      if (previous != null && previous.catalogRevision == working.catalogRevision && previous.tables.containsKey("products"))
        result.tables.put("products", previous.tables.get("products"));
      else result.tables.put("products", decode(bytes(products)));
    }
    var categories = working.tables.get("categories");
    if (categories != null) {
      if (previous != null && previous.catalogRevision == working.catalogRevision && previous.tables.containsKey("categories"))
        result.tables.put("categories", previous.tables.get("categories"));
      else result.tables.put("categories", decode(bytes(categories)));
    }
    for (String name : List.of("users", "profiles", "wishlists")) {
      var table = working.tables.get(name);
      if (table != null) result.tables.put(name, decode(bytes(table)));
    }
    return result;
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
   */
  @Override
  public long catalogRevision() {
    if (scope.get() == null) throw new IllegalStateException("Snapshot required");
    return scope.get().state().catalogRevision;
  }

  /**
   * Lấy/tạo bảng trong bản chụp hiện tại và kiểm tra quyền ghi nếu cần.
   */
  protected final Map<String, BaseEntity> table(String name, boolean write) {
    var tables = requireScope(write).state().tables;
    if (write) return tables.computeIfAbsent(name, ignored -> new LinkedHashMap<>());
    var table = tables.get(name);
    return table == null ? Map.of() : table;
  }

  protected final Transaction transaction(boolean write) {
    Scope current = requireScope(false);
    if (write && !current.sqlWritable()) throw new IllegalStateException("Writable SQL transaction required");
    return current.transaction();
  }

  protected final boolean sqlWritable() { return requireScope(false).sqlWritable(); }
  protected final byte[] encodeDetached(Serializable value) { return bytes(value); }
  protected final <T> T decodeDetached(byte[] payload) { return decode(payload); }

  private Scope requireScope(boolean write) {
    Scope current = scope.get();
    if (current == null || write && !current.writable())
      throw new IllegalStateException("Repository requires a unit of work");
    return current;
  }

  /**
   * Sao chép sâu bằng tuần tự hóa rồi giải tuần tự hóa dữ liệu do chính adapter tạo; không nhận dữ liệu
   * ngoài.
   */
  @Override
  public <T extends Serializable> T snapshot(T value) {
    return decode(bytes(value));
  }

  @SuppressWarnings("unchecked")
  private <T> T decode(byte[] bytes) {
    try (var in = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
      in.setObjectInputFilter(ObjectInputFilter.Config.createFilter(
          "group3.**;java.lang.*;java.util.*;java.time.*;java.math.*;!*"));
      return (T) in.readObject();
    } catch (IOException | ClassNotFoundException e) {
      throw new IllegalStateException("Cannot decode store state", e);
    }
  }
}
