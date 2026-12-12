package dz.pointage.settings;

import java.util.List;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settings")
public class SettingsController {
    private final SettingsService settings;

    public SettingsController(SettingsService settings) {
        this.settings = settings;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('IT_ADMIN','HR_MANAGER')")
    public List<SettingsService.Setting> all() {
        return settings.all();
    }

    @PutMapping("/{key}")
    @PreAuthorize("hasRole('IT_ADMIN')")
    public SettingsService.Setting update(@PathVariable String key, @RequestBody Map<String, String> body) {
        return settings.update(key, body.get("value"));
    }
}
