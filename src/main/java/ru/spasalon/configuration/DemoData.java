package ru.spasalon.configuration;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.transaction.support.TransactionTemplate;
import ru.spasalon.dto.Api.*;
import ru.spasalon.model.Role;
import ru.spasalon.repository.*;
import ru.spasalon.service.SalonService;
import java.math.BigDecimal;

@Configuration
public class DemoData {
    @Bean
    @ConditionalOnProperty(name = "spa.demo", havingValue = "true")
    ApplicationRunner demo(SalonService salon, AccountRepository accounts,
                           ProcedureRepository procedures, TransactionTemplate transaction) {
        return args -> transaction.executeWithoutResult(status -> {
            if (accounts.count() != 0 || procedures.count() != 0) {
                return;
            }
            salon.createAccount(new Registration("manager@spa.test", "SpaDemo2026!", "Анна Орлова", "+7 900 000-01-01"),
                    Role.MANAGER, null, null);
            salon.createAccount(new Registration("master@spa.test", "SpaDemo2026!", "Елена Соколова", "+7 900 000-01-02"),
                    Role.MASTER, "Массаж и уход за телом", 2);
            salon.createAccount(new Registration("client@spa.test", "SpaDemo2026!", "Мария Волкова", "+7 900 000-01-03"),
                    Role.CLIENT, null, null);
            salon.saveProcedure(null, new ProcedureForm("Расслабляющий массаж", "Массаж",
                    "Мягкий массаж спины и плеч.", new BigDecimal("3200"), 60));
            salon.saveProcedure(null, new ProcedureForm("Уход за лицом", "Уход",
                    "Очищение и увлажняющая маска.", new BigDecimal("2400"), 45));
            salon.saveProcedure(null, new ProcedureForm("SPA-уход для рук", "Уход",
                    "Пилинг, маска и массаж кистей.", new BigDecimal("1500"), 30));
        });
    }
}
