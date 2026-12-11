package ru.spasalon.model;

import jakarta.persistence.*;

@Entity
@Table(name = "accounts")
public class Account {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    public String email;
    public String passwordHash;
    public String fullName;
    public String phone;
    @Enumerated(EnumType.STRING)
    public Role role;
    public boolean active = true;
    public String specialty;
    public int capacity;
}
