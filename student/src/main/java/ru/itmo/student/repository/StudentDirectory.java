package ru.itmo.student.repository;

import java.util.List;
import org.springframework.data.repository.Repository;
import ru.itmo.student.entity.StudentEntry;

public interface StudentDirectory extends Repository<StudentEntry, Integer> {
    List<StudentEntry> findAllByOrderByIdAsc();
    java.util.Optional<StudentEntry> findById(int id);
}


