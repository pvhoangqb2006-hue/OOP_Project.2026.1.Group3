package group3.presentation.http.account;

import group3.application.account.UserService;
import group3.domain.account.AccountStatus;
import group3.domain.account.Role;
import group3.presentation.contract.account.CreateStaffRequest;
import group3.presentation.contract.account.StaffResponse;
import group3.presentation.contract.account.UpdateStaffRequest;
import group3.presentation.contract.account.UserResponse;
import group3.presentation.contract.common.PageResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API quản trị tài khoản: nhân viên tìm/lọc tài khoản; quản lý khóa, mở khóa, xóa khách hàng và quản lý
 * nhân viên. Quyền được kiểm tra trong UserService.
 */
@RestController
@RequestMapping("/api/v1/admin")
public final class AdminAccountController {
  // Dịch vụ tra cứu tài khoản và quản trị nhân viên.
  private final UserService users;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public AdminAccountController(UserService users) {
    this.users = users;
  }

  /**
   * Tìm theo tên/email/điện thoại và lọc theo vai trò, trạng thái; tham số bỏ trống không được áp dụng.
   */
  @GetMapping("/users")
  public PageResponse<UserResponse> users(
      @RequestParam(name = "q", required = false) String keyword,
      @RequestParam(required = false) Role role,
      @RequestParam(required = false) AccountStatus status) {
    return new PageResponse<>(
        users.findUsers(keyword, role, status).stream().map(UserResponse::of).toList(), null);
  }

  /**
   * Khóa tài khoản khác.
   */
  @PostMapping("/users/{id}/lock")
  public ResponseEntity<Void> lock(@PathVariable String id) {
    users.lockUser(id);
    return ResponseEntity.noContent().build();
  }

  /**
   * Mở khóa tài khoản khác.
   */
  @PostMapping("/users/{id}/unlock")
  public ResponseEntity<Void> unlock(@PathVariable String id) {
    users.unlockUser(id);
    return ResponseEntity.noContent().build();
  }

  /**
   * Đánh dấu xóa tài khoản khách hàng.
   */
  @DeleteMapping("/users/{id}")
  public ResponseEntity<Void> delete(@PathVariable String id) {
    users.deleteUser(id);
    return ResponseEntity.noContent().build();
  }

  /**
   * Liệt kê nhân viên và quản lý.
   */
  @GetMapping("/staff")
  public PageResponse<StaffResponse> staff() {
    return new PageResponse<>(users.viewStaff().stream().map(StaffResponse::of).toList(), null);
  }

  /**
   * Tạo tài khoản nhân viên và trả HTTP 201.
   */
  @PostMapping("/staff")
  public ResponseEntity<StaffResponse> addStaff(@RequestBody CreateStaffRequest input) {
    return ResponseEntity.status(201)
        .body(
            StaffResponse.of(
                users.addStaff(
                    input.email(),
                    input.password(),
                    input.fullName(),
                    input.phone(),
                    input.position())));
  }

  /**
   * Sửa hồ sơ và chức vụ của nhân viên.
   */
  @PatchMapping("/staff/{id}")
  public ResponseEntity<Void> updateStaff(
      @PathVariable String id, @RequestBody UpdateStaffRequest input) {
    users.updateStaff(id, input.fullName(), input.phone(), input.position());
    return ResponseEntity.noContent().build();
  }

  /**
   * Đánh dấu xóa tài khoản nhân viên.
   */
  @DeleteMapping("/staff/{id}")
  public ResponseEntity<Void> removeStaff(@PathVariable String id) {
    users.removeStaff(id);
    return ResponseEntity.noContent().build();
  }
}
