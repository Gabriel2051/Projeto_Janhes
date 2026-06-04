package com.sualanchonete.api.controller;

import com.sualanchonete.api.domain.Reminder;
import com.sualanchonete.api.dto.ReminderRequest;
import com.sualanchonete.api.repository.ReminderRepository;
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
@RequestMapping("/api/v1/reminders")
public class ReminderController {
    private final ReminderRepository repository;

    public ReminderController(ReminderRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    List<Reminder> list() {
        return repository.findAll(Sort.by(Sort.Direction.ASC, "dueAt"));
    }

    @PostMapping
    Reminder create(@Valid @RequestBody ReminderRequest request) {
        Reminder reminder = new Reminder();
        apply(reminder, request);
        return repository.save(reminder);
    }

    @PutMapping("/{id}")
    Reminder update(@PathVariable Long id, @Valid @RequestBody ReminderRequest request) {
        Reminder reminder = find(id);
        apply(reminder, request);
        return repository.save(reminder);
    }

    @DeleteMapping("/{id}")
    void delete(@PathVariable Long id) {
        repository.delete(find(id));
    }

    private Reminder find(Long id) {
        return repository.findById(id).orElseThrow(() -> new EntityNotFoundException("Lembrete nao encontrado"));
    }

    private void apply(Reminder reminder, ReminderRequest request) {
        reminder.setDescription(request.description().trim());
        reminder.setDueAt(request.dueAt());
        reminder.setStatus(request.status());
    }
}
