package dz.pointage.user;

import dz.pointage.common.PageResponse;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@PreAuthorize("hasRole('IT_ADMIN')")
public class UserController {
    private final UserService users;

    public UserController(UserService users) {
        this.users = users;
    }

    @GetMapping("/users")
    public PageResponse<UserService.UserView> search(@RequestParam(required = false) String q,
                                                     @RequestParam(required = false) String role,
                                                     @RequestParam(required = false) Boolean active,
                                                     @RequestParam(required = false) Integer page,
                                                     @RequestParam(required = false) Integer size) {
        return users.search(q, role, active, PageResponse.clampPage(page), PageResponse.clampSize(size));
    }

    @GetMapping("/users/{id}")
    public UserService.UserView get(@PathVariable long id) {
        return users.get(id);
    }

    @PostMapping("/users")
    public UserService.CreatedUser create(@RequestBody UserService.UserInput in) {
        return users.create(in);
    }

    @PutMapping("/users/{id}")
    public UserService.UserView update(@PathVariable long id, @RequestBody UserService.UserInput in) {
        return users.update(id, in);
    }

    @PostMapping("/users/{id}/deactivate")
    public UserService.UserView deactivate(@PathVariable long id) {
        return users.setActive(id, false);
    }

    @PostMapping("/users/{id}/activate")
    public UserService.UserView activate(@PathVariable long id) {
        return users.setActive(id, true);
    }

    @PostMapping("/users/{id}/unlock")
    public UserService.UserView unlock(@PathVariable long id) {
        return users.unlock(id);
    }

    @PostMapping("/users/{id}/reset-password")
    public UserService.CreatedUser resetPassword(@PathVariable long id) {
        return users.resetPassword(id);
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAnyRole('IT_ADMIN','HR_MANAGER')")
    public List<UserService.RoleView> roles() {
        return users.roles();
    }

    @GetMapping("/system/activity")
    public Map<String, Object> activity() {
        return users.activity();
    }
}
