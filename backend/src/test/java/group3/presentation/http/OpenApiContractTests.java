package group3.presentation.http;

import group3.presentation.http.catalog.CatalogController;
import java.io.IOException;
import java.io.InputStream;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Đối chiếu tài liệu OpenAPI phục vụ ở /openapi.yaml với các endpoint khai báo trên controller, để hợp đồng với
 * frontend không lệch khi thêm, đổi hoặc bỏ API.
 */
class OpenApiContractTests {
  // Vị trí tài liệu trong classpath; Spring Boot phục vụ thư mục static ở gốc web.
  private static final String DOCUMENT = "static/openapi.yaml";
  // Thư mục chứa các controller HTTP trong classpath.
  private static final String CONTROLLERS = "group3/presentation/http";
  // Dòng khai báo đường dẫn trong mục paths, thụt hai khoảng trắng.
  private static final Pattern PATH = Pattern.compile("^  (/\\S*):\\s*$");
  // Dòng khai báo method HTTP của đường dẫn, thụt bốn khoảng trắng.
  private static final Pattern OPERATION = Pattern.compile("^    (get|post|put|patch|delete):\\s*$");
  // Nhóm thành phần dùng chung trong mục components, thụt hai khoảng trắng.
  private static final Pattern KIND = Pattern.compile("^  (\\w+):\\s*$");
  // Tên một thành phần dùng chung, thụt bốn khoảng trắng.
  private static final Pattern COMPONENT = Pattern.compile("^    (\\w+):");
  // Tham chiếu nội bộ tới thành phần dùng chung.
  private static final Pattern REFERENCE = Pattern.compile("#/components/(\\w+)/(\\w+)");

  @Test
  void everyControllerEndpointIsDocumentedAndNothingElse() throws Exception {
    Set<String> declared = controllerEndpoints();
    Set<String> documented = documentedEndpoints(lines());
    Set<String> missing = new TreeSet<>(declared);
    missing.removeAll(documented);
    Set<String> stale = new TreeSet<>(documented);
    stale.removeAll(declared);
    assertFalse(declared.isEmpty(), "Không tìm thấy controller nào");
    assertEquals(Set.of(), missing, "Endpoint chưa có trong openapi.yaml");
    assertEquals(Set.of(), stale, "openapi.yaml còn mô tả endpoint không tồn tại");
  }

  @Test
  void everyReferenceResolvesToDeclaredComponent() throws Exception {
    List<String> lines = lines();
    Map<String, Set<String>> components = components(lines);
    Set<String> unresolved = new TreeSet<>();
    for (String line : lines) {
      Matcher reference = REFERENCE.matcher(line);
      while (reference.find())
        if (!components.getOrDefault(reference.group(1), Set.of()).contains(reference.group(2)))
          unresolved.add(reference.group());
    }
    assertFalse(components.isEmpty(), "Thiếu mục components");
    assertEquals(Set.of(), unresolved, "Tham chiếu chưa được định nghĩa");
  }

  /**
   * Đọc tài liệu OpenAPI từ classpath thành từng dòng.
   */
  private static List<String> lines() throws IOException {
    try (InputStream in = OpenApiContractTests.class.getClassLoader().getResourceAsStream(DOCUMENT)) {
      assertNotNull(in, "Thiếu " + DOCUMENT);
      return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
    }
  }

  /**
   * Trả các dòng của một mục cấp cao nhất, dừng ở khóa cấp cao nhất kế tiếp.
   */
  private static List<String> section(List<String> lines, String key) {
    List<String> result = new ArrayList<>();
    boolean inside = false;
    for (String line : lines) {
      boolean topLevel = !line.isBlank() && !Character.isWhitespace(line.charAt(0)) && line.charAt(0) != '#';
      if (topLevel) inside = line.equals(key + ":");
      else if (inside) result.add(line);
    }
    return result;
  }

  /**
   * Lấy cặp method và đường dẫn đã chuẩn hóa từ mục paths.
   */
  private static Set<String> documentedEndpoints(List<String> lines) {
    Set<String> result = new TreeSet<>();
    String path = null;
    for (String line : section(lines, "paths")) {
      Matcher declaredPath = PATH.matcher(line);
      if (declaredPath.matches()) {
        path = declaredPath.group(1);
        continue;
      }
      Matcher operation = OPERATION.matcher(line);
      if (operation.matches() && path != null)
        result.add(operation.group(1).toUpperCase(java.util.Locale.ROOT) + " " + normalize(path));
    }
    return result;
  }

  /**
   * Lấy tên thành phần theo từng nhóm trong mục components.
   */
  private static Map<String, Set<String>> components(List<String> lines) {
    Map<String, Set<String>> result = new HashMap<>();
    String kind = null;
    for (String line : section(lines, "components")) {
      Matcher group = KIND.matcher(line);
      if (group.matches()) {
        kind = group.group(1);
        continue;
      }
      Matcher name = COMPONENT.matcher(line);
      if (name.find() && kind != null) result.computeIfAbsent(kind, k -> new HashSet<>()).add(name.group(1));
    }
    return result;
  }

  /**
   * Quét các lớp @RestController trong package HTTP, kể cả khi classpath là thư mục hoặc file JAR.
   */
  private static Set<String> controllerEndpoints() throws Exception {
    Path location =
        Path.of(CatalogController.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    Set<String> result = new TreeSet<>();
    if (Files.isDirectory(location)) {
      collect(location, result);
    } else {
      try (FileSystem jar = FileSystems.newFileSystem(location)) {
        collect(jar.getPath("/"), result);
      }
    }
    return result;
  }

  /**
   * Nạp từng lớp controller và ghép đường dẫn của lớp với đường dẫn của từng phương thức.
   */
  private static void collect(Path root, Set<String> result) throws Exception {
    List<String> classes;
    try (Stream<Path> files = Files.walk(root.resolve(CONTROLLERS))) {
      classes =
          files
              .map(file -> root.relativize(file).toString().replace('\\', '/'))
              .filter(name -> name.endsWith(".class") && !name.contains("$"))
              .toList();
    }
    ClassLoader loader = OpenApiContractTests.class.getClassLoader();
    for (String file : classes) {
      String name = file.substring(0, file.length() - ".class".length()).replace('/', '.');
      Class<?> type = Class.forName(name, false, loader);
      if (!type.isAnnotationPresent(RestController.class)) continue;
      RequestMapping base = type.getAnnotation(RequestMapping.class);
      List<String> prefixes = base == null ? List.of("") : paths(base.value(), base.path());
      for (Method method : type.getDeclaredMethods())
        for (Annotation annotation : method.getAnnotations())
          for (String endpoint : endpoints(annotation))
            for (String prefix : prefixes) {
              int space = endpoint.indexOf(' ');
              result.add(endpoint.substring(0, space) + " " + normalize(prefix + endpoint.substring(space + 1)));
            }
    }
  }

  /**
   * Chuyển annotation ánh xạ thành các cặp method và đường dẫn tương đối; annotation khác trả rỗng.
   */
  private static List<String> endpoints(Annotation annotation) {
    String verb;
    List<String> paths;
    switch (annotation) {
      case GetMapping m -> {
        verb = "GET";
        paths = paths(m.value(), m.path());
      }
      case PostMapping m -> {
        verb = "POST";
        paths = paths(m.value(), m.path());
      }
      case PutMapping m -> {
        verb = "PUT";
        paths = paths(m.value(), m.path());
      }
      case PatchMapping m -> {
        verb = "PATCH";
        paths = paths(m.value(), m.path());
      }
      case DeleteMapping m -> {
        verb = "DELETE";
        paths = paths(m.value(), m.path());
      }
      case RequestMapping m -> {
        // RequestMapping không khai báo method nhận mọi method; ghi ANY để kiểm thử báo cần khai báo rõ.
        List<String> result = new ArrayList<>();
        List<String> methods =
            m.method().length == 0
                ? List.of("ANY")
                : Arrays.stream(m.method()).map(RequestMethod::name).toList();
        for (String method : methods)
          for (String path : paths(m.value(), m.path())) result.add(method + " " + path);
        return result;
      }
      default -> {
        return List.of();
      }
    }
    return paths.stream().map(path -> verb + " " + path).toList();
  }

  /**
   * Gộp hai thuộc tính đường dẫn đồng nghĩa; không khai báo nghĩa là đường dẫn rỗng.
   */
  private static List<String> paths(String[] value, String[] path) {
    List<String> result = new ArrayList<>(Arrays.asList(value));
    result.addAll(Arrays.asList(path));
    return result.isEmpty() ? List.of("") : result;
  }

  /**
   * Thay tên biến đường dẫn bằng {} và bỏ dấu / cuối để so sánh không phụ thuộc cách đặt tên.
   */
  private static String normalize(String path) {
    String result = path.replaceAll("\\{[^}]+}", "{}");
    return result.length() > 1 && result.endsWith("/") ? result.substring(0, result.length() - 1) : result;
  }
}
