package group3;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;

/**
 * Điểm khởi chạy Spring Boot. Đặt ở package gốc để Spring quét và đăng ký các thành phần của backend.
 */
@SpringBootApplication(exclude = DataSourceAutoConfiguration.class)
public class FashionStoreApplication {
  /**
   * Khởi động ứng dụng và tạo Spring ApplicationContext từ cấu hình gốc.
   */
  public static void main(String[] args) {
    SpringApplication.run(FashionStoreApplication.class, args);
  }
}
