package stu.edu.vn.englishbackend.bootstrap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
@Profile("bootstrap")
public class AdminBootstrapRunner implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);
    private final AdminBootstrapService service;
    private final Environment environment;
    private final ConfigurableApplicationContext context;

    public AdminBootstrapRunner(AdminBootstrapService service, Environment environment,
                                ConfigurableApplicationContext context) {
        this.service = service;
        this.environment = environment;
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments args) {
        boolean created = service.create(environment.getProperty("bootstrap.admin.email"),
                environment.getProperty("bootstrap.admin.password"));
        log.info(created ? "Đã tạo Admin; không ghi thông tin đăng nhập vào log."
                : "Admin đã tồn tại; giữ nguyên mật khẩu và dữ liệu.");
        SpringApplication.exit(context, () -> 0);
    }
}
