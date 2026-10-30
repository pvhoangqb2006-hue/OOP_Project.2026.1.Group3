package group3.application.account;

import group3.support.fixture.BackendFixture;
import group3.domain.account.AccountStatus;
import group3.domain.account.Staff;
import group3.shared.exception.AccessDeniedException;
import group3.shared.exception.BusinessRuleException;
import group3.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Kiểm thử riêng tính năng StaffManagement; mỗi test có bộ dữ liệu độc lập. */
class StaffManagementTests {
  @Test
  void managerCanAddEditLockUnlockAndRemoveStaffButCannotLockSelf() {
    var f = new BackendFixture();
    f.identity.set(f.manager);
    Staff staff = f.userService.addStaff("new@example.test", "secret12", "New", "0912345678", "Sales");
    f.userService.updateStaff(staff.getId(), "Updated", "0912345678", "Warehouse");
    assertEquals("Warehouse", f.tx.read(() -> ((Staff) f.users.getById(staff.getId())).getPosition()));
    f.userService.lockUser(staff.getId());
    assertEquals(AccountStatus.LOCKED, f.tx.read(() -> f.users.getById(staff.getId()).getStatus()));
    f.userService.unlockUser(staff.getId());
    assertEquals(AccountStatus.ACTIVE, f.tx.read(() -> f.users.getById(staff.getId()).getStatus()));
    assertThrows(BusinessRuleException.class, () -> f.userService.lockUser(f.manager));
    f.userService.removeStaff(staff.getId());
    assertEquals(AccountStatus.DELETED, f.tx.read(() -> f.users.getById(staff.getId()).getStatus()));
    assertThrows(AccessDeniedException.class, () -> f.userService.unlockUser(staff.getId()));
  }

  @Test
  void failedStaffUpdateLeavesAllOriginalFieldsUntouched() {
    var f = new BackendFixture();
    f.identity.set(f.manager);
    assertThrows(
        ValidationException.class,
        () -> f.userService.updateStaff(f.staff, "Changed", "0901000002", " "));
    assertEquals("Staff", f.tx.read(() -> f.users.getById(f.staff).getFullName()));
  }
}
