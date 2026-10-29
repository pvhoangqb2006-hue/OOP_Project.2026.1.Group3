package group3;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Application entry point; the root package lets Spring discover every backend layer. */
@SpringBootApplication
public class FashionStoreApplication {
  public static void main(String[] args) {
    SpringApplication.run(FashionStoreApplication.class, args);
  }
}
