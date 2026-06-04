package com.sualanchonete.api.repository;

import com.sualanchonete.api.domain.Note;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NoteRepository extends JpaRepository<Note, Long> {
}
