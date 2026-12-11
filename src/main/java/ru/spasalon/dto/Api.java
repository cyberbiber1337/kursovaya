package ru.spasalon.dto;

import jakarta.validation.constraints.*;
import ru.spasalon.model.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class Api {
    private Api() {}

    public record Registration(@NotBlank @Email @Size(max = 254) String email,
                               @NotBlank @Size(min = 8, max = 72) String password,
                               @NotBlank @Size(max = 120) String fullName,
                               @NotBlank @Size(max = 30) String phone) {}

    public record ProcedureForm(@NotBlank @Size(max = 120) String name,
                                @NotBlank @Size(max = 80) String category,
                                @NotBlank @Size(max = 1000) String description,
                                @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal price,
                                @NotNull @Min(5) @Max(720) Integer durationMinutes) {}

    public record OrderForm(@NotEmpty @Size(max = 20) List<@NotNull @Positive Long> procedureIds,
                            @Size(max = 1000) String comment) {}

    public record Decision(@NotNull OrderStatus status, @Positive Long masterId,
                           @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal price,
                           @Min(5) @Max(14400) Integer durationMinutes, Instant scheduledAt) {}

    public record AccountForm(@NotBlank @Size(max = 120) String fullName,
                              @NotBlank @Size(max = 30) String phone,
                              @Size(max = 120) String specialty, @Min(1) @Max(100) Integer capacity) {}

    public record StaffForm(@NotNull @jakarta.validation.Valid Registration credentials,
                            @NotNull Role role, @Size(max = 120) String specialty,
                            @Min(1) @Max(100) Integer capacity) {}

    public record AccountView(Long id, String email, String fullName, String phone, Role role,
                              boolean active, String specialty, int capacity, long assigned, long available) {}

    public record OrderView(Long id, Long clientId, String clientName, String clientPhone,
                            Long masterId, String masterName, String comment, BigDecimal price,
                            int durationMinutes, Instant createdAt, Instant confirmedAt, Instant scheduledAt,
                            OrderStatus status, List<OrderItem> items) {}

    public record Stats(long users, long totalOrders, Long averageConfirmationMinutes) {}
}
