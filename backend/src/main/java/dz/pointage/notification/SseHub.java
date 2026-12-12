package dz.pointage.notification;

import dz.pointage.security.AppUserDetails;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Server-Sent Events connections of signed-in browsers: real-time delivery of notifications and of
 * the live activity feed (no page reload).
 */
@Component
public class SseHub {
    private record Client(AppUserDetails user, SseEmitter emitter) {}

    private final Map<Long, List<Client>> clients = new ConcurrentHashMap<>();

    public SseEmitter register(AppUserDetails user) {
        SseEmitter emitter = new SseEmitter(30 * 60 * 1000L);
        Client c = new Client(user, emitter);
        clients.computeIfAbsent(user.userId(), k -> new CopyOnWriteArrayList<>()).add(c);
        Runnable remove = () -> {
            List<Client> l = clients.get(user.userId());
            if (l != null) l.remove(c);
        };
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(e -> remove.run());
        send(c, "connected", Map.of("userId", user.userId()));
        return emitter;
    }

    public void sendToUser(long userId, String eventName, Object data) {
        List<Client> l = clients.get(userId);
        if (l != null) l.forEach(c -> send(c, eventName, data));
    }

    public void broadcast(Predicate<AppUserDetails> who, String eventName, Object data) {
        clients.values().forEach(l -> l.forEach(c -> {
            if (who.test(c.user())) send(c, eventName, data);
        }));
    }

    public int connectionCount() {
        return clients.values().stream().mapToInt(List::size).sum();
    }

    /** Keeps connections open through proxies. */
    @Scheduled(fixedDelay = 25_000)
    public void heartbeat() {
        clients.values().forEach(l -> l.forEach(c -> send(c, "ping", Map.of())));
    }

    private void send(Client c, String name, Object data) {
        try {
            c.emitter().send(SseEmitter.event().name(name).data(data));
        } catch (IOException | IllegalStateException e) {
            List<Client> l = clients.get(c.user().userId());
            if (l != null) l.remove(c);
        }
    }
}
