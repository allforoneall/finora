package com.mark1.tax.admin;

import com.mark1.tax.account.TokenService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "mark1.admin.issue-token", havingValue = "true")
public class AdminTokenIssuer implements ApplicationRunner {

    private final TokenService tokens;
    private final ConfigurableApplicationContext context;

    public AdminTokenIssuer(TokenService tokens, ConfigurableApplicationContext context) {
        this.tokens = tokens;
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments args) {
        TokenService.IssuedToken issued = tokens.issueAdmin();
        System.out.println();
        System.out.println("ADMIN TOKEN (expires " + issued.expiresAt() + "):");
        System.out.println(issued.token());
        System.out.println();
        System.exit(SpringApplication.exit(context, () -> 0));
    }
}
