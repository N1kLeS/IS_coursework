package ru.itmo.bet.dto;

import java.time.Instant;

public record Edit(String description, Instant opensAt, Instant closesAt) {}
