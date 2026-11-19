package com.lab.assignment.api;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * teacherId: учителю указывать не нужно (берётся из JWT; если указан — должен совпадать с ним),
 * администратор обязан указать, от чьего имени создаётся ДЗ.
 */
public record AssignmentCreateRequest(
        @Positive Long teacherId,
        @NotNull @Positive Long classId,
        @NotNull @Positive Long subjectId,
        @NotBlank @Size(max = 200) String title,
        @Size(max = 5000) String description,
        @NotNull @FutureOrPresent LocalDate dueDate) {
}
