package com.sualanchonete.api.controller;

import com.sualanchonete.api.domain.Note;
import com.sualanchonete.api.dto.NoteRequest;
import com.sualanchonete.api.repository.NoteRepository;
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

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Sort;

@RestController
@RequestMapping("/api/v1/notes")
public class NoteController {
    private final NoteRepository repository;

    public NoteController(NoteRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    List<Note> list() {
        return repository.findAll(Sort.by(Sort.Direction.DESC, "updatedAt"));
    }

    @PostMapping
    Note create(@Valid @RequestBody NoteRequest request) {
        Note note = new Note();
        apply(note, request);
        return repository.save(note);
    }

    @PutMapping("/{id}")
    Note update(@PathVariable Long id, @Valid @RequestBody NoteRequest request) {
        Note note = find(id);
        apply(note, request);
        return repository.save(note);
    }

    @DeleteMapping("/{id}")
    void delete(@PathVariable Long id) {
        repository.delete(find(id));
    }

    private Note find(Long id) {
        return repository.findById(id).orElseThrow(() -> new EntityNotFoundException("Anotacao nao encontrada"));
    }

    private void apply(Note note, NoteRequest request) {
        note.setTitle(request.title().trim());
        note.setContent(request.content() == null ? "" : request.content());
        note.setUpdatedAt(LocalDateTime.now());
    }
}
