package ru.itmo.student.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import ru.itmo.student.dto.DirectoryRecord;

@Entity
@Immutable
@Table(name = "student", schema = "student")
public class StudentEntry {
    @Id
    private int id;

    @Column(name = "group_id")
    private int groupId;

    @Column(name = "display_name")
    private String displayName;

    private String status;

    protected StudentEntry() {}

    public DirectoryRecord details() {
        return new DirectoryRecord(id, groupId, displayName, status);
    }
}
