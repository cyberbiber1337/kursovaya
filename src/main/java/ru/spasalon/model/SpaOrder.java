package ru.spasalon.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "spa_orders")
public class SpaOrder {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "client_id")
    public Account client;

    @ManyToOne
    @JoinColumn(name = "master_id")
    public Account master;

    public String comment;
    public BigDecimal price;
    public int durationMinutes;
    public Instant createdAt;
    public Instant confirmedAt;
    public Instant scheduledAt;

    @Enumerated(EnumType.STRING)
    public OrderStatus status = OrderStatus.NEW;

    @ElementCollection
    @CollectionTable(name = "order_items", joinColumns = @JoinColumn(name = "order_id"))
    @OrderColumn(name = "position")
    public List<OrderItem> items = new ArrayList<>();
}
