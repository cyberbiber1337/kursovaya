package ru.spasalon.model;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "procedures")
public class Procedure {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    public String name;
    public String category;
    public String description;
    public BigDecimal price;
    public int durationMinutes;
}
