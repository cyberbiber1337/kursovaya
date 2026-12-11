package ru.spasalon.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import ru.spasalon.dto.Api.*;
import ru.spasalon.model.*;
import ru.spasalon.service.SalonService;
import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api")
public class SalonController {
    private final SalonService salon;

    public SalonController(SalonService salon) {
        this.salon = salon;
    }

    @GetMapping("/csrf")
    CsrfToken csrf(CsrfToken token) {
        return token;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    AccountView register(@Valid @RequestBody Registration form) {
        return salon.createAccount(form, Role.CLIENT, null, null);
    }

    @GetMapping("/me")
    AccountView me(Principal principal) {
        return salon.profile(salon.current(principal.getName()));
    }

    @GetMapping("/procedures")
    List<Procedure> catalog(Principal principal) {
        salon.current(principal.getName());
        return salon.catalog();
    }

    @PostMapping("/procedures")
    @PreAuthorize("hasRole('MANAGER')")
    @ResponseStatus(HttpStatus.CREATED)
    Procedure addProcedure(@Valid @RequestBody ProcedureForm form) {
        return salon.saveProcedure(null, form);
    }

    @PutMapping("/procedures/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    Procedure editProcedure(@PathVariable Long id, @Valid @RequestBody ProcedureForm form) {
        return salon.saveProcedure(id, form);
    }

    @DeleteMapping("/procedures/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteProcedure(@PathVariable Long id) {
        salon.deleteProcedure(id);
    }

    @GetMapping("/orders")
    List<OrderView> orders(Principal principal) {
        return salon.orders(salon.current(principal.getName()));
    }

    @PostMapping("/orders")
    @PreAuthorize("hasRole('CLIENT')")
    @ResponseStatus(HttpStatus.CREATED)
    OrderView order(Principal principal, @Valid @RequestBody OrderForm form) {
        return salon.placeOrder(salon.current(principal.getName()), form);
    }

    @PatchMapping("/orders/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    OrderView decide(@PathVariable Long id, @Valid @RequestBody Decision form) {
        return salon.decide(id, form);
    }

    @GetMapping("/accounts")
    @PreAuthorize("hasRole('MANAGER')")
    List<AccountView> accounts() {
        return salon.accounts();
    }

    @PostMapping("/accounts")
    @PreAuthorize("hasRole('MANAGER')")
    @ResponseStatus(HttpStatus.CREATED)
    AccountView createStaff(@Valid @RequestBody StaffForm form) {
        if (form.role() == Role.CLIENT) {
            throw ru.spasalon.exception.ApiErrors.errors().invalid("Клиенты регистрируются самостоятельно.");
        }
        return salon.createAccount(form.credentials(), form.role(), form.specialty(), form.capacity());
    }

    @PutMapping("/accounts/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    AccountView editAccount(@PathVariable Long id, @Valid @RequestBody AccountForm form) {
        return salon.editAccount(id, form);
    }

    @DeleteMapping("/accounts/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeMaster(@PathVariable Long id) {
        salon.removeMaster(id);
    }

    @GetMapping("/stats")
    @PreAuthorize("hasRole('MANAGER')")
    Stats stats() {
        return salon.stats();
    }
}
