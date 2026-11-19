package com.lab.assignment.repository;

import com.lab.assignment.domain.SubmissionEntity;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Collection;

public interface SubmissionRepository extends ReactiveCrudRepository<SubmissionEntity, Long> {
    Mono<SubmissionEntity> findByAssignmentIdAndStudentId(Long assignmentId, Long studentId);
    Mono<Boolean> existsByAssignmentIdAndStudentId(Long assignmentId, Long studentId);
    Flux<SubmissionEntity> findByAssignmentIdOrderByIdAsc(Long assignmentId);
    Flux<SubmissionEntity> findByAssignmentIdAndStudentIdInOrderByIdAsc(Long assignmentId, Collection<Long> studentIds);
    Mono<Void> deleteByAssignmentId(Long assignmentId);

    /** Синхронизация денормализованного ФИО ученика по событию из Kafka. */
    @Modifying
    @Query("UPDATE submissions SET student_name = :name WHERE student_user_id = :userId AND student_name <> :name")
    Mono<Integer> renameStudent(@Param("userId") Long userId, @Param("name") String name);
}
