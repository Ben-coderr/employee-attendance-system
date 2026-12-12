package dz.pointage.notification;

import dz.pointage.common.PageResponse;
import dz.pointage.security.CurrentUser;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api")
public class NotificationController {
    private final NotificationService notifications;
    private final SseHub sse;

    public NotificationController(NotificationService notifications, SseHub sse) {
        this.notifications = notifications;
        this.sse = sse;
    }

    @GetMapping("/notifications")
    public PageResponse<NotificationService.Notification> list(@RequestParam(defaultValue = "false") boolean unreadOnly,
                                                               @RequestParam(required = false) Integer page,
                                                               @RequestParam(required = false) Integer size) {
        return notifications.list(CurrentUser.get().userId(), unreadOnly, PageResponse.clampPage(page),
                PageResponse.clampSize(size));
    }

    @GetMapping("/notifications/unread-count")
    public Map<String, Long> unread() {
        return Map.of("count", notifications.unreadCount(CurrentUser.get().userId()));
    }

    @PostMapping("/notifications/{id}/read")
    public Map<String, String> read(@PathVariable long id) {
        notifications.markRead(CurrentUser.get().userId(), id);
        return Map.of("message", "Marked as read");
    }

    @PostMapping("/notifications/read-all")
    public Map<String, Object> readAll() {
        return notifications.markAllRead(CurrentUser.get().userId());
    }

    /** Live stream: events "notification" (for me) and "activity" (attendance feed for my scope). */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream() {
        return sse.register(CurrentUser.get());
    }
}
