package stu.edu.vn.englishbackend.admin;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import stu.edu.vn.englishbackend.settings.LearningSettings;
import stu.edu.vn.englishbackend.settings.LearningSettings.Revision;

@RestController
@RequestMapping("/api/v1/admin/learning-settings")
@SecurityRequirement(name = "bearerAuth")
public class AdminLearningSettingsController {
    private final LearningSettings settings;

    public AdminLearningSettingsController(LearningSettings settings) {
        this.settings = settings;
    }

    @GetMapping
    public Revision current() { return settings.current(); }

    @PutMapping
    public Revision save(@Valid @RequestBody Revision input) { return settings.save(input); }
}
