package ru.spasalon.configuration;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import ru.spasalon.dto.Api.Registration;
import ru.spasalon.model.Role;
import ru.spasalon.repository.AccountRepository;
import ru.spasalon.service.SalonService;
import jakarta.validation.Validator;

@Configuration
public class InitialManager {
    @Bean
    @ConditionalOnProperty(name = "spa.demo", havingValue = "false", matchIfMissing = true)
    ApplicationRunner initialManager(Environment environment, AccountRepository accounts,
                                     SalonService salon, Validator validator) {
        return args -> {
            String email = environment.getProperty("SPA_MANAGER_EMAIL");
            if (email == null || accounts.count() != 0) {
                return;
            }
            Registration form = new Registration(email, environment.getProperty("SPA_MANAGER_PASSWORD"),
                    environment.getProperty("SPA_MANAGER_NAME", "Менеджер SPA Salon"),
                    environment.getProperty("SPA_MANAGER_PHONE", "Не указан"));
            if (!validator.validate(form).isEmpty()) {
                throw new IllegalStateException("Проверьте параметры первоначальной учётной записи менеджера.");
            }
            salon.createAccount(form, Role.MANAGER, null, null);
        };
    }
}
