package group3.web;

import java.awt.Desktop;
import java.io.IOException;
import java.net.BindException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Inet4Address;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.SocketException;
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

/** Starts the browser storefront with demo data. */
public final class demo {
    private static final int DEFAULT_PORT = 8080;
    private static final boolean WINDOWS = System.getProperty("os.name").startsWith("Windows");
    private final Path root;
    private final Map<String, String> env = new HashMap<>(System.getenv());

    private demo(Path root) {
        this.root = root;
    }

    public static void main(String[] args) throws Exception {
        launch(args, null);
    }

    static void launch(String[] args, PreviewScreen screen) throws Exception {
        Integer port = null;
        boolean openBrowser = true;
        boolean postgres = false;
        boolean lan = false;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--port" -> {
                    if (++i == args.length) throw new IllegalArgumentException("Supply a value for --port.");
                    port = Integer.parseInt(args[i]);
                }
                case "--no-browser" -> openBrowser = false;
                case "--postgres" -> postgres = true;
                case "--lan" -> lan = true;
                case "--help", "-h" -> {
                    System.out.println("Fashion Store Demo [--port NUMBER] [--no-browser] [--postgres] [--lan]");
                    System.out.println("Uses data_demo/dataset_kcore_web in memory when present. --postgres starts the local Docker database.");
                    System.out.println("--lan allows connections from other devices (LAN or Tailscale).");
                    return;
                }
                default -> throw new IllegalArgumentException("Unknown argument: " + args[i]);
            }
        }
        if (screen != null && postgres) {
            throw new IllegalArgumentException("WebPreview uses the in-memory demo database.");
        }
        if (screen != null && lan) {
            throw new IllegalArgumentException("WebPreview is local-only. Use demo --lan to share the storefront.");
        }
        String source = System.getProperty("jdk.launcher.sourcefile");
        Path root = source == null ? Path.of("").toAbsolutePath() : Path.of(source).toAbsolutePath().getParent();
        while (root != null && !Files.isRegularFile(root.resolve("frontend/pom.xml"))) root = root.getParent();
        if (root == null) throw new IOException("Cannot find the Fashion Store Maven project.");
        try {
            new demo(root).start(port, openBrowser, postgres, lan, screen);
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
                StandardOpenOption.WRITE), permissions); var _ = channel.lock()) {
            if (channel.size() > 0)
                return StandardCharsets.US_ASCII.decode(channel.map(FileChannel.MapMode.READ_ONLY, 0, channel.size())).toString().strip();
            String password = randomSecret();
            ByteBuffer encoded = StandardCharsets.US_ASCII.encode(password);
            while (encoded.hasRemaining()) channel.write(encoded);
            channel.force(true);
            return password;
        }
    }

    private static String randomSecret() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static int availablePort(String bindHost, int port) throws IOException {
        try (ServerSocket probe = new ServerSocket()) {
            probe.bind(new InetSocketAddress(InetAddress.getByName(bindHost), port));
            return probe.getLocalPort();
        }
    }

    private static int defaultPort(String bindHost) throws IOException {
        try {
            return availablePort(bindHost, DEFAULT_PORT);
        } catch (BindException occupied) {
            int fallback = availablePort(bindHost, 0);
            System.out.printf("Port %d is in use. Starting the demo on port %d.%n", DEFAULT_PORT, fallback);
            return fallback;
        }
    }

    private static int explicitPort(String bindHost, int port) throws IOException {
        try {
            return availablePort(bindHost, port);
        } catch (BindException occupied) {
            throw new BindException("Port " + port
                    + " is in use. Choose another port (for example --port 8082) or omit --port.");
        }
    }

    private void preparePostgres() throws Exception {
        String password = localPassword();
        int dbPort = Integer.parseInt(env.getOrDefault("FASHION_DB_PORT", "55432"));
        env.put("FASHION_LOCAL_DB_PASSWORD", password);
        run(process("docker", "compose", "up", "-d", "--wait", "database"));
        for (String migration : List.of("V005__persist_backend_users.sql",
                "V006__persist_backend_sessions_and_events.sql",
                "V007__realtime_recommendations.sql",
                "V008__confirmed_purchase_recommendations.sql")) {
            run(process("docker", "compose", "exec", "-T", "database", "psql", "-Xq",
                    "-v", "ON_ERROR_STOP=1", "-U", "fashion_local", "-d", "fashion_store")
                    .redirectInput(root.resolve("database/migrations").resolve(migration).toFile()));
        }
        run(process("docker", "compose", "exec", "-T", "database", "psql", "-X", "-v", "ON_ERROR_STOP=1",
                "-U", "fashion_local", "-d", "fashion_store")
                .redirectInput(root.resolve("database/seed/local-storefront.sql").toFile()));

        env.put("DB_URL", "jdbc:postgresql://127.0.0.1:" + dbPort + "/fashion_store");
        env.put("DB_USER", "fashion_local");
        env.put("DB_PASSWORD", password);
        env.putIfAbsent("FASHION_CATALOG_IMPORT_LIMIT", "100");
    }

    private static void printNetworkUrls(int port) {
        Set<String> hosts = new TreeSet<>();
        try {
            for (NetworkInterface network : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!network.isUp() || network.isLoopback()) continue;
                for (InetAddress address : Collections.list(network.getInetAddresses())) {
                    if (address instanceof Inet4Address && !address.isLoopbackAddress()) {
                        hosts.add(address.getHostAddress());
                    }
                }
            }
        } catch (SocketException e) {
            System.err.println("Cannot list network addresses: " + e.getMessage());
        }
        if (hosts.isEmpty()) hosts.add("<host-ip>");
        for (String host : hosts) System.out.printf("LAN/Tailscale: http://%s:%d/%n", host, port);
    }

    private void start(Integer requestedPort, boolean openBrowser, boolean postgres, boolean lan, PreviewScreen screen)
            throws Exception {
        String bindHost = lan ? "0.0.0.0" : "127.0.0.1";
        int port = requestedPort == null ? defaultPort(bindHost) : explicitPort(bindHost, requestedPort);
        Path jar = buildWebSnapshot();

        String profile = postgres ? "postgres" : "demo";
        if (postgres) {
            preparePostgres();
        } else {
            env.put("FASHION_DEMO_SEED", "true");
            env.put("FASHION_DEMO_ADMIN_EMAIL", "local-demo-admin@example.test");
            env.put("FASHION_DEMO_ADMIN_PASSWORD", randomSecret());
            Path dataset = root.resolve("data_demo/dataset_kcore_web");
            if (Files.isDirectory(dataset)) {
                env.put("FASHION_DEMO_DATASET", dataset.toString());
                System.out.println("Loading demo catalog from " + dataset);
            }
        }

        String java = Path.of(System.getProperty("java.home"), "bin", WINDOWS ? "java.exe" : "java").toString();
        URI origin = URI.create("http://127.0.0.1:" + port + "/");
        URI landing = origin;
        var command = new ArrayList<>(List.of(java, "-Duser.timezone=UTC", "-jar", jar.toString(),
                "--server.address=" + bindHost, "--server.port=" + port));
        if (!postgres) {
            // Cookies are scoped by hostname, so each local demo needs its own cookie names.
            command.add("--server.servlet.session.cookie.name=FASHION_DEMO_SESSION_" + port);
            command.add("--fashion.session.profile-cookie-name=fashion_demo_profile_" + port);
        }
        if (screen != null) {
            profile += ",web-preview";
            String ticket = randomSecret();
            env.put("FASHION_WEB_PREVIEW_TICKET", ticket);
            Path resources = root.resolve("frontend/src/main/resources");
            command.add("--spring.thymeleaf.cache=false");
            command.add("--spring.thymeleaf.prefix=" + resources.resolve("templates").toUri());
            command.add("--spring.web.resources.static-locations="
                    + resources.resolve("static").toUri() + ",classpath:/static/");
            landing = URI.create(origin + "?preview=" + screen.argument() + "&ticket=" + ticket);
        }
        command.add("--spring.profiles.active=" + profile);

        Process server = process(command.toArray(String[]::new)).start();
        Thread stop = new Thread(() -> {
            server.destroy();
            try {
                if (!server.waitFor(8, TimeUnit.SECONDS)) server.destroyForcibly();
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        });
        Runtime.getRuntime().addShutdownHook(stop);
        int status;
        boolean shuttingDown = false;
        try {
            waitForCatalog(server, origin);
            System.out.println("Fashion Store: " + landing + " (Ctrl+C to stop)");
            if (lan) printNetworkUrls(port);
            if (openBrowser && Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE))
                Desktop.getDesktop().browse(landing);
            status = server.waitFor();
        } finally {
            stop.run();
            try {
                Runtime.getRuntime().removeShutdownHook(stop);
            } catch (IllegalStateException shutdownInProgress) {
                // A Ctrl+C shutdown can run the registered hook concurrently.
                shuttingDown = true;
            }
        }
        if (status != 0 && !shuttingDown) throw new IOException("The store exited with status " + status);
    }

    private Path buildWebSnapshot() throws Exception {
        env.put("JAVA_HOME", System.getProperty("java.home"));
        String wrapper = root.resolve(WINDOWS ? "backend/mvnw.cmd" : "backend/mvnw").toString();
        Path output = root.resolve("target");
        Files.createDirectories(output);
        Path snapshot = Files.createTempFile("fashion-store-web-", ".jar");
        snapshot.toFile().deleteOnExit();
        try (var channel = FileChannel.open(output.resolve("web-launcher.lock"),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE); var _ = channel.lock()) {
            run(process(wrapper, "-ntp", "-pl", "frontend", "-am", "-DskipTests", "package"));
            Files.copy(root.resolve("frontend/target/fashion-store-web.jar"), snapshot,
                    StandardCopyOption.REPLACE_EXISTING);
        }
        return snapshot;
    }

    private static void waitForCatalog(Process server, URI origin) throws Exception {
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build()) {
            URI catalog = origin.resolve("/api/v1/catalog/articles?limit=1");
            var request = HttpRequest.newBuilder(catalog).timeout(Duration.ofSeconds(5)).GET().build();
            long deadline = System.nanoTime() + Duration.ofSeconds(90).toNanos();
            while (System.nanoTime() < deadline) {
                if (!server.isAlive()) throw new IOException("The store exited during startup.");
                try {
                    var response = client.send(request, HttpResponse.BodyHandlers.ofString());
                    if (response.statusCode() == 200 && response.body().contains("\"article_id\"")) return;
                } catch (IOException starting) {
                    // The HTTP server is still starting.
                }
                Thread.sleep(400);
            }
        }
        throw new IOException("The sample catalog did not become ready.");
    }
}
