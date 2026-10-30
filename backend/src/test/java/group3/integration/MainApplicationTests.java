package group3.integration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {"debug=false", "logging.level.root=WARN"})
class MainApplicationTests {

  @Test
  void contextLoads() {}
}
