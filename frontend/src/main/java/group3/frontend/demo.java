package group3.frontend;

import java.awt.Desktop;
import java.io.IOException;
import java.net.BindException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Starts the browser storefront with the local PostgreSQL demo database. */
public class demo {
    private static final int DEFAULT_PORT = 8080;
    private static final boolean WINDOWS = System.getProperty("os.name").startsWith("Windows");
    private final Path root;
    private final Map<String, String> env = new HashMap<>(System.getenv());

    private demo(Path root) {
        this.root = root;
    }

    public static void main(String[] args) throws Exception {
        Integer port = null;
        boolean openBrowser = true;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--port" -> port = Integer.parseInt(args[++i]);
                case "--no-browser" -> openBrowser = false;
                case "--help", "-h" -> {
                    System.out.println("Fashion Store Demo [--port NUMBER] [--no-browser]");
                    System.out.println("Defaults to port 8080, or a free local port if 8080 is in use.");
                    return;
                }
                default -> throw new IllegalArgumentException("Unknown argument: " + args[i]);
            }
        }
        String source = System.getProperty("jdk.launcher.sourcefile");
        Path root = source == null ? Path.of("").toAbsolutePath() : Path.of(source).toAbsolutePath().getParent();
        while (root != null && !Files.isRegularFile(root.resolve("compose.yaml"))) root = root.getParent();
        if (root == null) throw new IOException("Cannot find the project containing compose.yaml.");
        try {
            new demo(root).start(port, openBrowser);
        } catch (BindException occupied) {
            System.err.println(occupied.getMessage());
            System.exit(1);
        }
    }

    private ProcessBuilder process(String... command) {
        ProcessBuilder builder = new ProcessBuilder(command).directory(root.toFile()).inheritIO();
        builder.environment().putAll(env);
        return builder;
    }

    private void run(ProcessBuilder builder) throws Exception {
        int result = builder.start().waitFor();
        if (result != 0) throw new IOException(builder.command().getFirst() + " exited with status " + result);
    }

    private String localPassword() throws IOException {
        Path file = root.resolve(".env.fashion-local");
        FileAttribute<?>[] permissions = Files.getFileStore(root).supportsFileAttributeView("posix")
                ? new FileAttribute<?>[]{PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"))}
                : new FileAttribute<?>[0];
        try (var channel = FileChannel.open(file, Set.of(StandardOpenOption.CREATE, StandardOpenOption.READ,
                StandardOpenOption.WRITE), permissions); var lock = channel.lock()) {
            if (channel.size() > 0)
                return StandardCharsets.US_ASCII.decode(channel.map(FileChannel.MapMode.READ_ONLY, 0, channel.size())).toString().strip();
            byte[] bytes = new byte[32];
            new SecureRandom().nextBytes(bytes);
            String password = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            ByteBuffer encoded = StandardCharsets.US_ASCII.encode(password);
            while (encoded.hasRemaining()) channel.write(encoded);
            channel.force(true);
            return password;
        }
    }

    private static int availablePort(int port) throws IOException {
        try (ServerSocket probe = new ServerSocket()) {
            probe.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port));
            return probe.getLocalPort();
        }
    }

    private static int defaultPort() throws IOException {
        try {
            return availablePort(DEFAULT_PORT);
        } catch (BindException occupied) {
            int fallback = availablePort(0);
            System.out.printf("Port %d is in use. Starting the demo on port %d.%n", DEFAULT_PORT, fallback);
            return fallback;
        }
    }

    private static int explicitPort(int port) throws IOException {
        try {
            return availablePort(port);
        } catch (BindException occupied) {
            throw new BindException("Port " + port
                    + " is in use. Choose another port (for example --port 8082) or omit --port.");
        }
    }

    private void start(Integer requestedPort, boolean openBrowser) throws Exception {
        if (requestedPort != null && requestedPort != 0) explicitPort(requestedPort);
        String password = localPassword();
        int dbPort = Integer.parseInt(env.getOrDefault("FASHION_DB_PORT", "55432"));
        env.put("FASHION_LOCAL_DB_PASSWORD", password);
        run(process("docker", "compose", "up", "-d", "--wait", "database"));
        run(process("docker", "compose", "exec", "-T", "database", "psql", "-X", "-v", "ON_ERROR_STOP=1",
                "-U", "fashion_local", "-d", "fashion_store")
                .redirectInput(root.resolve("database/seed/local-storefront.sql").toFile()));

        env.put("DB_URL", "jdbc:postgresql://127.0.0.1:" + dbPort + "/fashion_store");
        env.put("DB_USER", "fashion_local");
        env.put("DB_PASSWORD", password);
        env.putIfAbsent("FASHION_CATALOG_IMPORT_LIMIT", "100");
        env.put("JAVA_HOME", System.getProperty("java.home"));
        String wrapper = root.resolve(WINDOWS ? "backend/mvnw.cmd" : "backend/mvnw").toString();
        run(process(wrapper, "-ntp", "-f", "backend/pom.xml", "-DskipTests", "clean", "package"));
        Path jar;
        try (var files = Files.list(root.resolve("backend/target"))) {
            var jars = files.filter(p -> p.getFileName().toString().matches("backend-.*[.]jar")).toList();
            if (jars.size() != 1) throw new IOException("Expected one backend application jar.");
            jar = jars.getFirst();
        }
        String java = Path.of(System.getProperty("java.home"), "bin", WINDOWS ? "java.exe" : "java").toString();
        int port = requestedPort == null ? defaultPort() : explicitPort(requestedPort);
        Process server = process(java, "-Duser.timezone=UTC", "-jar", jar.toString(),
                "--spring.profiles.active=postgres", "--server.address=127.0.0.1", "--server.port=" + port).start();
        Thread stop = new Thread(() -> {
            server.destroy();
            try {
                if (!server.waitFor(8, TimeUnit.SECONDS)) server.destroyForcibly();
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        });
        Runtime.getRuntime().addShutdownHook(stop);
        try {
            URI url = URI.create("http://127.0.0.1:" + port + "/");
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
            var request = HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(5)).GET().build();
            long deadline = System.nanoTime() + Duration.ofSeconds(90).toNanos();
            while (true) {
                if (!server.isAlive()) throw new IOException("The store exited during startup.");
                try {
                    if (client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode() == 200) break;
                } catch (IOException starting) { /* Spring is still starting. */ }
                if (System.nanoTime() > deadline) throw new IOException("The storefront did not become ready.");
                Thread.sleep(400);
            }
            System.out.println("Fashion Store: " + url + " (Ctrl+C to stop)");
            if (openBrowser && Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE))
                Desktop.getDesktop().browse(url);
            int status = server.waitFor();
            if (status != 0) throw new IOException("The store exited with status " + status);
        } finally {
            stop.run();
            Runtime.getRuntime().removeShutdownHook(stop);
        }
    }
}
