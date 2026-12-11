package ru.spasalon.service;

import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.spasalon.dto.Api.*;
import ru.spasalon.exception.ApiErrors;
import ru.spasalon.model.*;
import ru.spasalon.repository.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
@Transactional
public class SalonService {
    private static final Set<OrderStatus> ACTIVE_ORDERS = EnumSet.of(OrderStatus.CONFIRMED, OrderStatus.IN_PROGRESS);
    private static final ApiErrors.ResponseStatusExceptionFactory ERRORS = ApiErrors.errors();

    private final AccountRepository accounts;
    private final ProcedureRepository procedures;
    private final OrderRepository orders;
    private final PasswordEncoder passwords;

    public SalonService(AccountRepository accounts, ProcedureRepository procedures, OrderRepository orders,
                        PasswordEncoder passwords) {
        this.accounts = accounts;
        this.procedures = procedures;
        this.orders = orders;
        this.passwords = passwords;
    }

    public AccountView createAccount(Registration form, Role role, String specialty, Integer capacity) {
        String email = form.email().strip().toLowerCase(Locale.ROOT);
        if (accounts.findByEmail(email).isPresent()) {
            throw ERRORS.conflict("Эта почта уже зарегистрирована.");
        }
        if (form.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ERRORS.invalid("Пароль должен занимать не больше 72 байт.");
        }
        Account account = new Account();
        account.email = email;
        account.fullName = form.fullName().strip();
        account.phone = form.phone().strip();
        account.passwordHash = passwords.encode(form.password());
        account.role = role;
        applyMasterFields(account, specialty, capacity);
        return view(accounts.save(account));
    }

    @Transactional(readOnly = true)
    public Account current(String email) {
        return accounts.findByEmail(email).filter(account -> account.active)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.FORBIDDEN, "Учётная запись недоступна."));
    }

    @Transactional(readOnly = true)
    public AccountView profile(Account account) {
        return view(account);
    }

    @Transactional(readOnly = true)
    public List<AccountView> accounts() {
        return accounts.findAll(Sort.by("fullName")).stream().map(this::view).toList();
    }

    public AccountView editAccount(Long id, AccountForm form) {
        Account account = lockAccount(id);
        if (!account.active) {
            throw ERRORS.conflict("Учётная запись отключена.");
        }
        if (account.role == Role.MASTER && form.capacity() != null && assigned(account) > form.capacity()) {
            throw ERRORS.conflict("Лимит меньше числа уже назначенных активных заказов.");
        }
        account.fullName = form.fullName().strip();
        account.phone = form.phone().strip();
        applyMasterFields(account, form.specialty(), form.capacity());
        return view(account);
    }

    public void removeMaster(Long id) {
        Account account = lockAccount(id);
        if (account.role != Role.MASTER) {
            throw ERRORS.invalid("Удаление доступно для учётной записи мастера.");
        }
        if (assigned(account) > 0) {
            throw ERRORS.conflict("Сначала завершите заказы мастера или переназначьте их.");
        }
        account.active = false;
    }

    private void applyMasterFields(Account account, String specialty, Integer capacity) {
        if (account.role == Role.MASTER) {
            if (specialty == null || specialty.isBlank() || capacity == null) {
                throw ERRORS.invalid("Для мастера укажите специализацию и лимит заказов.");
            }
            account.specialty = specialty.strip();
            account.capacity = capacity;
        }
    }

    private Account lockAccount(Long id) {
        return accounts.lockById(id).orElseThrow(() -> ERRORS.missing("Учётная запись не найдена."));
    }

    private long assigned(Account account) {
        return account.id == null || account.role != Role.MASTER ? 0
                : orders.countByMasterIdAndStatusIn(account.id, ACTIVE_ORDERS);
    }

    private AccountView view(Account account) {
        long assigned = assigned(account);
        return new AccountView(account.id, account.email, account.fullName, account.phone, account.role,
                account.active, account.specialty, account.capacity, assigned, account.active ? account.capacity - assigned : 0);
    }

    @Transactional(readOnly = true)
    public List<Procedure> catalog() {
        return procedures.findAll(Sort.by("name"));
    }

    public Procedure saveProcedure(Long id, ProcedureForm form) {
        Procedure procedure = id == null ? new Procedure() : findProcedure(id);
        procedure.name = form.name().strip();
        procedure.category = form.category().strip();
        procedure.description = form.description().strip();
        procedure.price = form.price();
        procedure.durationMinutes = form.durationMinutes();
        return procedures.save(procedure);
    }

    public void deleteProcedure(Long id) {
        procedures.delete(findProcedure(id));
    }

    private Procedure findProcedure(Long id) {
        return procedures.findById(id).orElseThrow(() -> ERRORS.missing("Услуга не найдена."));
    }

    public OrderView placeOrder(Account client, OrderForm form) {
        Set<Long> uniqueIds = new LinkedHashSet<>(form.procedureIds());
        List<OrderItem> items = uniqueIds.stream().map(this::findProcedure).map(OrderItem::new).toList();
        SpaOrder order = new SpaOrder();
        order.client = client;
        order.items.addAll(items);
        order.comment = form.comment() == null ? "" : form.comment().strip();
        order.price = items.stream().map(item -> item.price).reduce(BigDecimal.ZERO, BigDecimal::add);
        order.durationMinutes = items.stream().mapToInt(item -> item.durationMinutes).sum();
        order.createdAt = Instant.now();
        return view(orders.save(order));
    }

    @Transactional(readOnly = true)
    public List<OrderView> orders(Account user) {
        List<SpaOrder> visible = switch (user.role) {
            case CLIENT -> orders.findByClientId(user.id);
            case MASTER -> orders.findByMasterId(user.id);
            case MANAGER -> orders.findAll();
        };
        return visible.stream().sorted(Comparator.comparing((SpaOrder order) -> order.createdAt).reversed())
                .map(this::view).toList();
    }

    public OrderView decide(Long id, Decision form) {
        SpaOrder order = orders.lockById(id).orElseThrow(() -> ERRORS.missing("Заказ не найден."));
        boolean allowed = switch (order.status) {
            case NEW -> form.status() == OrderStatus.CONFIRMED || form.status() == OrderStatus.CANCELLED;
            case CONFIRMED -> form.status() == OrderStatus.CONFIRMED || form.status() == OrderStatus.IN_PROGRESS
                    || form.status() == OrderStatus.CANCELLED;
            case IN_PROGRESS -> form.status() == OrderStatus.COMPLETED || form.status() == OrderStatus.CANCELLED;
            case COMPLETED, CANCELLED -> false;
        };
        if (!allowed) {
            throw ERRORS.conflict("Нельзя изменить заказ на выбранный статус.");
        }
        if (form.status() == OrderStatus.CONFIRMED) {
            confirm(order, form);
        }
        order.status = form.status();
        return view(order);
    }

    private void confirm(SpaOrder order, Decision form) {
        if (form.masterId() == null || form.price() == null || form.scheduledAt() == null
                || form.durationMinutes() == null || !form.scheduledAt().isAfter(Instant.now())) {
            throw ERRORS.invalid("Укажите мастера, цену, длительность и время в будущем.");
        }
        Account master = lockAccount(form.masterId());
        if (!master.active || master.role != Role.MASTER) {
            throw ERRORS.invalid("Выберите действующего мастера.");
        }
        boolean sameMaster = order.master != null && order.master.id.equals(master.id);
        if (!sameMaster && assigned(master) >= master.capacity) {
            throw ERRORS.conflict("У мастера достигнут лимит активных заказов.");
        }
        Instant end = form.scheduledAt().plusSeconds(form.durationMinutes() * 60L);
        boolean overlaps = orders.findByMasterId(master.id).stream()
                .filter(other -> !other.id.equals(order.id) && ACTIVE_ORDERS.contains(other.status))
                .anyMatch(other -> other.scheduledAt.isBefore(end)
                        && other.scheduledAt.plusSeconds(other.durationMinutes * 60L).isAfter(form.scheduledAt()));
        if (overlaps) {
            throw ERRORS.conflict("В это время мастер уже занят.");
        }
        order.master = master;
        order.price = form.price();
        order.durationMinutes = form.durationMinutes();
        order.scheduledAt = form.scheduledAt();
        if (order.confirmedAt == null) {
            order.confirmedAt = Instant.now();
        }
    }

    @Transactional(readOnly = true)
    public Stats stats() {
        List<SpaOrder> all = orders.findAll();
        OptionalDouble averageSeconds = all.stream().filter(order -> order.confirmedAt != null)
                .mapToLong(order -> Duration.between(order.createdAt, order.confirmedAt).toSeconds()).average();
        Long averageMinutes = averageSeconds.isPresent() ? Math.round(averageSeconds.getAsDouble() / 60) : null;
        return new Stats(accounts.findAll().stream().filter(account -> account.active).count(), all.size(), averageMinutes);
    }

    private OrderView view(SpaOrder order) {
        return new OrderView(order.id, order.client.id, order.client.fullName, order.client.phone,
                order.master == null ? null : order.master.id, order.master == null ? null : order.master.fullName,
                order.comment, order.price, order.durationMinutes, order.createdAt, order.confirmedAt,
                order.scheduledAt, order.status, List.copyOf(order.items));
    }
}
