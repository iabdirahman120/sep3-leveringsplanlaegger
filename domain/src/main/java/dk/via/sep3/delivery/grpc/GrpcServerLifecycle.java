package dk.via.sep3.delivery.grpc;

import io.grpc.BindableService;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Starter gRPC-serveren sammen med Spring og stopper den igen ved nedlukning.
 * Slås fra i testene med grpc.enabled=false, så de ikke optager port 9090.
 */
@Component
@ConditionalOnProperty(name = "grpc.enabled", havingValue = "true", matchIfMissing = true)
public class GrpcServerLifecycle implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(GrpcServerLifecycle.class);

    private final List<BindableService> services;
    private final AuthInterceptor authInterceptor;
    private final int port;
    private Server server;

    public GrpcServerLifecycle(List<BindableService> services, AuthInterceptor authInterceptor,
                               @Value("${grpc.port:9090}") int port) {
        this.services = services;
        this.authInterceptor = authInterceptor;
        this.port = port;
    }

    @Override
    public void start() {
        ServerBuilder<?> builder = ServerBuilder.forPort(port);
        services.forEach(builder::addService);
        // Sessionstjekket kører før hvert kald på alle services.
        builder.intercept(authInterceptor);
        try {
            server = builder.build().start();
        } catch (IOException e) {
            throw new IllegalStateException("Kunne ikke starte gRPC på port " + port, e);
        }
        log.info("gRPC-server lytter på port {}", port);

        // Uden web-server har JVM'en ingen tråd der holder den i live.
        // Denne tråd venter, til gRPC-serveren lukkes.
        Thread awaiter = new Thread(() -> {
            try {
                server.awaitTermination();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "grpc-awaiter");
        awaiter.setDaemon(false);
        awaiter.start();
    }

    @Override
    public void stop() {
        if (server != null) {
            server.shutdown();
            try {
                server.awaitTermination(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public boolean isRunning() {
        return server != null && !server.isShutdown();
    }
}
