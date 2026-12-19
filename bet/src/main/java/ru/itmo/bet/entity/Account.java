package ru.itmo.bet.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@org.hibernate.annotations.Immutable
@Table(name = "account", schema = "bet")
public class Account {
    @Id
    private Integer id;
    private String login;
    @Column(name = "password_hash")
    private String passwordHash;
    private String role;
    @Column(name = "student_ref")
    private Integer studentRef;
    private BigDecimal balance;

    protected Account() {}
    public Integer getId() { return id; }
    public String getLogin() { return login; }
    @com.fasterxml.jackson.annotation.JsonIgnore
    public String getPasswordHash() { return passwordHash; }
    public String getRole() { return role; }
    public Integer getStudentRef() { return studentRef; }
    public BigDecimal getBalance() { return balance; }
}
