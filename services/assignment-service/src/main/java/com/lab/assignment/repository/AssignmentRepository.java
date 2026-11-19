package com.lab.assignment.repository;

import com.lab.assignment.domain.AssignmentEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Collection;

public interface AssignmentRepository extends ReactiveCrudRepository<AssignmentEntity, Long> {
    // SUPERVISOR — все ДЗ
    Flux<AssignmentEntity> findAllByOrderByIdDesc(Pageable pageable);
    Flux<AssignmentEntity> findByIdLessThanOrderByIdDesc(Long cursor, Pageable pageable);

    // TEACHER — только свои ДЗ
    Flux<AssignmentEntity> findByTeacherUserIdOrderByIdDesc(Long teacherUserId, Pageable pageable);
    Flux<AssignmentEntity> findByTeacherUserIdAndIdLessThanOrderByIdDesc(Long teacherUserId, Long cursor, Pageable pageable);
    Mono<Long> countByTeacherUserId(Long teacherUserId);

    // STUDENT / PARENT — ДЗ своих классов
    Flux<AssignmentEntity> findByClassIdInOrderByIdDesc(Collection<Long> classIds, Pageable pageable);
    Flux<AssignmentEntity> findByClassIdInAndIdLessThanOrderByIdDesc(Collection<Long> classIds, Long cursor, Pageable pageable);
    Mono<Long> countByClassIdIn(Collection<Long> classIds);

    /** Синхронизация денормализованного ФИО учителя по событию из Kafka. */
    @Modifying
    @Query("UPDATE assignments SET teacher_name = :name WHERE teacher_user_id = :userId AND teacher_name <> :name")
    Mono<Integer> renameTeacher(@Param("userId") Long userId, @Param("name") String name);
}
