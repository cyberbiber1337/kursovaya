package ru.spasalon.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.spasalon.model.Procedure;

public interface ProcedureRepository extends JpaRepository<Procedure, Long> {}
