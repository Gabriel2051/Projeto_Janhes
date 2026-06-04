package com.sualanchonete.api.controller;

import com.sualanchonete.api.domain.Expense;
import com.sualanchonete.api.dto.ExpenseRequest;
import com.sualanchonete.api.repository.ExpenseRepository;
import jakarta.persistence.EntityNotFoundException;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import org.springframework.data.domain.Sort;

@RestController
@RequestMapping("/api/v1/expenses")
public class ExpenseController {
    private final ExpenseRepository repository;

    public ExpenseController(ExpenseRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    List<Expense> list() {
        return repository.findAll(Sort.by(Sort.Direction.DESC, "expenseDate"));
    }

    @PostMapping
    Expense create(@Valid @RequestBody ExpenseRequest request) {
        Expense expense = new Expense();
        apply(expense, request);
        return repository.save(expense);
    }

    @PutMapping("/{id}")
    Expense update(@PathVariable Long id, @Valid @RequestBody ExpenseRequest request) {
        Expense expense = find(id);
        apply(expense, request);
        return repository.save(expense);
    }

    @DeleteMapping("/{id}")
    void delete(@PathVariable Long id) {
        repository.delete(find(id));
    }

    private Expense find(Long id) {
        return repository.findById(id).orElseThrow(() -> new EntityNotFoundException("Gasto nao encontrado"));
    }

    private void apply(Expense expense, ExpenseRequest request) {
        expense.setDescription(request.description().trim());
        expense.setAmount(request.amount());
        expense.setExpenseDate(request.expenseDate());
    }
}
