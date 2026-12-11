package ru.spasalon.model;

import jakarta.persistence.Embeddable;
import java.math.BigDecimal;

@Embeddable
public class OrderItem {
    public String name;
    public String category;
    public BigDecimal price;
    public int durationMinutes;

    protected OrderItem() {}

    public OrderItem(Procedure procedure) {
        name = procedure.name;
        category = procedure.category;
        price = procedure.price;
        durationMinutes = procedure.durationMinutes;
    }
}
